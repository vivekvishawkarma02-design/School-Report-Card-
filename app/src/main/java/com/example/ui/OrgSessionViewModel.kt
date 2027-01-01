package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ReportCardRepository
import com.example.data.cloud.CloudOrgCodeLookup
import com.example.data.cloud.CloudUserAccount
import com.example.data.cloud.LocalMigrationSummary
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.MarkComponent
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgCodeGenerator
import com.example.domain.OrgCodeReservationResult
import com.example.domain.OrgCodeValidation
import com.example.domain.OrgRole
import com.example.util.OperationType
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.BuildConfig
import com.example.ads.AdMobRequestFactory
import com.example.ads.AdMobController
import com.example.domain.DebugSubscriptionSimulation
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.AdsPolicyEngine
import com.example.domain.RemoteAdsConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface OrgCodeCheckState {
    data object Idle : OrgCodeCheckState
    data class Checking(val normalized: String) : OrgCodeCheckState
    data class Available(val normalized: String) : OrgCodeCheckState
    data class Taken(val normalized: String) : OrgCodeCheckState
    data class Invalid(val reason: String) : OrgCodeCheckState
    data class Error(val message: String) : OrgCodeCheckState
}

sealed interface JoinOrgLookupState {
    data object Idle : JoinOrgLookupState
    data class Searching(val code: String) : JoinOrgLookupState
    data class Found(val org: CloudOrgCodeLookup) : JoinOrgLookupState
    data class NotFound(val code: String) : JoinOrgLookupState
    data class Invalid(val reason: String) : JoinOrgLookupState
    data class Error(val message: String) : JoinOrgLookupState
}

data class OrgSessionUiState(
    val isLoadingAccount: Boolean = true,
    val isSyncingMemberships: Boolean = false,
    val userAccount: CloudUserAccount? = null,
    val isOnline: Boolean = true,
    val selectedOrgId: String? = null,
    val promptLocalMigrationForOrgId: String? = null,
    val localMigrationSummary: LocalMigrationSummary = LocalMigrationSummary(),
    val codeCheckState: OrgCodeCheckState = OrgCodeCheckState.Idle,
    val joinLookupState: JoinOrgLookupState = JoinOrgLookupState.Idle,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

class OrgSessionViewModel(
    private val currentUserId: String,
    private val orgRepo: OrgCloudRepository,
    private val localRepo: ReportCardRepository,
    private val connectivityMonitor: NetworkConnectivityMonitor,
    private val offlinePrefs: OfflinePrefsStore
) : ViewModel() {

    private val _state = MutableStateFlow(
        OrgSessionUiState(
            isOnline = connectivityMonitor.isCurrentlyOnline(),
            selectedOrgId = offlinePrefs.getLastSelectedOrgId(currentUserId)
        )
    )
    val state: StateFlow<OrgSessionUiState> = _state.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private var codeCheckJob: Job? = null
    private var wasOffline = !connectivityMonitor.isCurrentlyOnline()

    // Phase 16A: Org-Chooser ads state (zero ads if any cached membership is active/grace)
    private val _remoteAdsConfig = MutableStateFlow(RemoteAdsConfig())
    private val _serverOffsetMs = MutableStateFlow(offlinePrefs.getLastKnownServerOffsetMs())
    private val _adsClockTick = MutableStateFlow(System.currentTimeMillis())

    val adsUiState: StateFlow<AdsUiState> = combine(
        _state,
        _remoteAdsConfig,
        _serverOffsetMs,
        _adsClockTick,
        AdMobController.canRequestAds
    ) { ui, remoteCfg, offsetMs, phoneNowMs, canReqAds ->
        val unitIds = AdMobRequestFactory.currentBuildUnitIds()
        val serverNow = offlinePrefs.resolveTrustedServerNowMs(phoneNowMs, offsetMs)
        val firstInstallMs = offlinePrefs.getOrInitFirstInstallMs(serverNow)
        val membershipOrgIds = ui.userAccount?.memberships?.map { it.orgId }.orEmpty()
        val cachedPaid = offlinePrefs.hasAnyCachedAdFreeSubscription(membershipOrgIds)
        val baseSub = if (cachedPaid) {
            OrgSubscription(status = OrgSubscriptionStatus.ACTIVE)
        } else {
            OrgSubscription.DEFAULT_FREE
        }
        val debugSim = if (BuildConfig.DEBUG) offlinePrefs.getDebugSubscriptionSimulation() else DebugSubscriptionSimulation.FOLLOW_SERVER
        val debugBypass = if (BuildConfig.DEBUG) offlinePrefs.getDebugBypassInstallGrace() else false
        val effectiveSub = AdsPolicyEngine.resolveEffectiveSubscription(
            orgSubscription = baseSub,
            isDebugBuild = BuildConfig.DEBUG,
            debugSimulation = debugSim
        )
        AdsUiState(
            orgSubscription = baseSub,
            effectiveSubscription = effectiveSub,
            rewardedState = offlinePrefs.loadLatestRewardedAdFreeStateForUser(currentUserId),
            remoteConfig = remoteCfg,
            unitIds = unitIds,
            interstitialFrequency = offlinePrefs.loadInterstitialFrequencyState(),
            isOnline = ui.isOnline,
            firstInstallServerMs = firstInstallMs,
            serverNowMs = serverNow,
            canRequestAdsFromConsent = canReqAds,
            isPrivacyOptionsRequired = AdMobController.isPrivacyOptionsRequired.value,
            isRewardedLoading = AdMobController.isRewardedLoading.value,
            debugSimulation = debugSim,
            debugBypassInstallGrace = debugBypass
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AdsUiState(isOnline = connectivityMonitor.isCurrentlyOnline())
    )

    init {
        observeConnectivity()
        observeUserAccount()
        bootstrapAndSyncAccount()
        inspectLocalPhoneData()
        observeAdsSupport()
    }

    private fun observeAdsSupport() {
        viewModelScope.launch {
            orgRepo.observeRemoteAdsConfig().collect { cfg ->
                _remoteAdsConfig.value = cfg
            }
        }
        viewModelScope.launch {
            syncServerClockOffsetBestEffort()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                _adsClockTick.value = System.currentTimeMillis()
            }
        }
    }

    private suspend fun syncServerClockOffsetBestEffort() {
        val offset = orgRepo.syncServerClockOffset(currentUserId)
        if (offset != null) {
            offlinePrefs.setLastKnownServerOffsetMs(offset)
            _serverOffsetMs.value = offset
            _adsClockTick.value = System.currentTimeMillis()
        }
    }

    private fun observeConnectivity() {
        viewModelScope.launch {
            connectivityMonitor.isOnline.collect { online ->
                _state.update { it.copy(isOnline = online) }
                if (online && wasOffline) {
                    wasOffline = false
                    refreshMemberships(silent = true)
                    syncServerClockOffsetBestEffort()
                } else if (!online) {
                    wasOffline = true
                }
            }
        }
    }

    private fun observeUserAccount() {
        viewModelScope.launch {
            orgRepo.observeUserAccount(currentUserId)
                .catch { e ->
                    val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                    if (cause != null) {
                        handleFirestoreError(cause, OperationType.GET, "users/$currentUserId")
                        _state.update {
                            it.copy(
                                isLoadingAccount = false,
                                errorMessage = if (it.isOnline) {
                                    friendlyFirestoreErrorMessage(cause, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "खाता लोड नहीं हो सका।", "Could not load account."))
                                } else null
                            )
                        }
                        return@catch
                    }
                    if (e is CancellationException) throw e
                    _state.update {
                        it.copy(
                            isLoadingAccount = false,
                            errorMessage = if (it.isOnline) e.localizedMessage ?: "Could not load account." else null
                        )
                    }
                }
                .collect { account ->
                    _state.update { prev ->
                        val currentSelected = prev.selectedOrgId
                        val hasMemberships = account.memberships.isNotEmpty()
                        val stillMember = currentSelected != null && (
                            account.memberships.any { it.orgId == currentSelected } ||
                                (!prev.isOnline && !hasMemberships)
                            )
                        val nextSelected = if (stillMember) currentSelected else null
                        if (currentSelected != null && nextSelected == null && prev.isOnline && hasMemberships) {
                            offlinePrefs.setLastSelectedOrgId(currentUserId, null)
                        }
                        prev.copy(
                            isLoadingAccount = false,
                            userAccount = account,
                            selectedOrgId = nextSelected
                        )
                    }
                }
        }
    }

    private fun bootstrapAndSyncAccount() {
        viewModelScope.launch {
            if (!connectivityMonitor.isCurrentlyOnline()) {
                // Offline launch: rely cleanly on Firestore local cache + saved lastSelectedOrgId
                val cached = orgRepo.ensureUserDocumentExists().getOrNull()
                _state.update { prev ->
                    prev.copy(
                        isLoadingAccount = false,
                        isSyncingMemberships = false,
                        userAccount = cached ?: prev.userAccount
                    )
                }
                return@launch
            }
            _state.update { it.copy(isSyncingMemberships = true) }
            val result = orgRepo.syncUserMembershipsAndPendingStatus()
            result.onSuccess { synced ->
                _state.update {
                    it.copy(
                        isLoadingAccount = false,
                        isSyncingMemberships = false,
                        userAccount = synced
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoadingAccount = false,
                        isSyncingMemberships = false,
                        errorMessage = if (it.isOnline) friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "संगठन सिंक नहीं हो सके।", "Unable to sync organisations.")) else null
                    )
                }
            }
        }
    }

    fun refreshMemberships(silent: Boolean = false) {
        if (!connectivityMonitor.isCurrentlyOnline()) {
            if (!silent) {
                _snackbar.tryEmit("Offline — showing organisations saved on this phone")
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSyncingMemberships = true, errorMessage = null) }
            val result = orgRepo.syncUserMembershipsAndPendingStatus()
            result.onSuccess { synced ->
                _state.update { it.copy(isSyncingMemberships = false, userAccount = synced) }
                if (!silent) _snackbar.tryEmit(
                    com.example.domain.i18n.suiteUiStr(
                        offlinePrefs.getHindiLabelsEnabled(),
                        "संगठन की स्थिति रीफ़्रेश हो गई",
                        "Refreshed organisation status"
                    )
                )
            }.onFailure { err ->
                _state.update { it.copy(isSyncingMemberships = false) }
                if (!silent) _snackbar.tryEmit(friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "ताज़ा करना विफल", "Refresh failed")))
            }
        }
    }

    private fun inspectLocalPhoneData() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!localRepo.hasLocalDatabaseFile()) return@launch
                val snapshot = localRepo.getFullBackupSnapshot()
                val validMarks = snapshot.marks.count {
                    it.componentKey in MarkComponent.validKeys && it.rawValue.isNotBlank()
                }
                val hasData = snapshot.schools.isNotEmpty() || snapshot.students.isNotEmpty()
                _state.update {
                    it.copy(
                        localMigrationSummary = LocalMigrationSummary(
                            schoolCount = snapshot.schools.size,
                            studentCount = snapshot.students.size,
                            markCount = validMarks,
                            hasDataToUpload = hasData
                        )
                    )
                }
            } catch (_: Exception) {
                // Local Room DB empty or unavailable; no migration needed
            }
        }
    }

    fun selectOrganisation(orgId: String) {
        val prevOrgId = _state.value.selectedOrgId
        if (!prevOrgId.isNullOrBlank() && prevOrgId != orgId) {
            com.example.data.cloud.SharedCollectionListeners.clearOrg(prevOrgId)
            com.example.data.cloud.ChildSummaryPublisher.clearSessionCaches()
            offlinePrefs.clearOrgTransientCaches(prevOrgId)
        }
        offlinePrefs.setLastSelectedOrgId(currentUserId, orgId)
        _state.update { it.copy(selectedOrgId = orgId, errorMessage = null) }
    }

    fun exitOrganisationToPicker(notice: String? = null) {
        val prevOrgId = _state.value.selectedOrgId
        if (!prevOrgId.isNullOrBlank()) {
            com.example.data.cloud.SharedCollectionListeners.clearOrg(prevOrgId)
            offlinePrefs.clearOrgTransientCaches(prevOrgId)
        }
        com.example.data.cloud.ChildSummaryPublisher.clearSessionCaches()
        offlinePrefs.setLastSelectedOrgId(currentUserId, null)
        _state.update { it.copy(selectedOrgId = null) }
        if (!notice.isNullOrBlank()) {
            _snackbar.tryEmit(notice)
        }
        refreshMemberships(silent = true)
    }

    fun dismissLocalMigrationPrompt() {
        _state.update { it.copy(promptLocalMigrationForOrgId = null) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun checkOrgCodeAvailability(rawCode: String) {
        codeCheckJob?.cancel()
        if (rawCode.isBlank()) {
            _state.update { it.copy(codeCheckState = OrgCodeCheckState.Idle) }
            return
        }
        val validation = OrgAccessEvaluator.validateOrgCode(rawCode)
        if (validation is OrgCodeValidation.Invalid) {
            _state.update { it.copy(codeCheckState = OrgCodeCheckState.Invalid(validation.reason)) }
            return
        }
        val normalized = (validation as OrgCodeValidation.Valid).normalized
        _state.update { it.copy(codeCheckState = OrgCodeCheckState.Checking(normalized)) }
        codeCheckJob = viewModelScope.launch {
            delay(350)
            val res = orgRepo.lookupOrgCode(normalized)
            res.onSuccess { existing ->
                _state.update {
                    it.copy(
                        codeCheckState = if (existing == null) {
                            OrgCodeCheckState.Available(normalized)
                        } else {
                            OrgCodeCheckState.Taken(normalized)
                        }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        codeCheckState = OrgCodeCheckState.Error(
                            friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "कोड की उपलब्धता सत्यापित नहीं हो सकी।", "Could not verify code availability."))
                        )
                    )
                }
            }
        }
    }

    fun generateAndCheckOrgCode() {
        codeCheckJob?.cancel()
        codeCheckJob = viewModelScope.launch {
            val result = OrgCodeGenerator.generateAvailableCode(
                maxAttempts = OrgCodeGenerator.DEFAULT_MAX_RESERVATION_ATTEMPTS,
                isAvailable = { storageId ->
                    _state.update { it.copy(codeCheckState = OrgCodeCheckState.Checking(storageId), errorMessage = null) }
                    orgRepo.lookupOrgCode(storageId).map { existing -> existing == null }
                }
            )
            when (result) {
                is OrgCodeReservationResult.Available -> {
                    _state.update { it.copy(codeCheckState = OrgCodeCheckState.Available(result.storageId)) }
                }
                OrgCodeReservationResult.Exhausted -> {
                    _state.update {
                        it.copy(
                            codeCheckState = OrgCodeCheckState.Error(
                                "Could not reserve a unique code. Please try again."
                            )
                        )
                    }
                }
                is OrgCodeReservationResult.Error -> {
                    _state.update {
                        it.copy(
                            codeCheckState = OrgCodeCheckState.Error(
                                friendlyFirestoreErrorMessage(result.cause, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "कोड की उपलब्धता सत्यापित नहीं हो सकी।", "Could not verify code availability."))
                            )
                        )
                    }
                }
            }
        }
    }

    fun resetOrgCodeCheck() {
        codeCheckJob?.cancel()
        _state.update { it.copy(codeCheckState = OrgCodeCheckState.Idle) }
    }

    fun createOrganisation(
        orgName: String,
        rawCode: String,
        contactMobile: String,
        contactEmail: String,
        firstSchoolName: String,
        firstSchoolAddress: String,
        firstSchoolMobile: String,
        firstSchoolEmail: String,
        firstSchoolLogoBase64: String,
        institutionEnvironment: com.example.domain.InstitutionEnvironment = com.example.domain.InstitutionEnvironment.SCHOOL,
        enabledModules: Set<com.example.domain.SuiteFeatureModule> = com.example.domain.SuiteFeatureModule.entries.toSet(),
        onCreated: () -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            val maxAttempts = OrgCodeGenerator.DEFAULT_MAX_RESERVATION_ATTEMPTS
            var attemptCode = OrgCodeGenerator.storageId(rawCode)
            var lastError: Throwable? = null
            var createdMembership: com.example.data.cloud.CloudMembershipEntry? = null
            var collidedCount = 0

            for (attempt in 1..maxAttempts) {
                val result = orgRepo.createOrganisation(
                    orgName = orgName,
                    rawCode = attemptCode,
                    contactMobile = contactMobile,
                    contactEmail = contactEmail,
                    firstSchoolName = firstSchoolName,
                    firstSchoolAddress = firstSchoolAddress,
                    firstSchoolMobile = firstSchoolMobile,
                    firstSchoolEmail = firstSchoolEmail,
                    firstSchoolLogoBase64 = firstSchoolLogoBase64,
                    firstTemplateSource = when (institutionEnvironment) {
                        com.example.domain.InstitutionEnvironment.COACHING ->
                            com.example.data.SchoolTemplateSource.CoachingTemplate
                        com.example.domain.InstitutionEnvironment.ACADEMY ->
                            com.example.data.SchoolTemplateSource.AcademyTemplate
                        com.example.domain.InstitutionEnvironment.SCHOOL ->
                            com.example.data.SchoolTemplateSource.DefaultTemplate
                    }
                )
                if (result.isSuccess) {
                    createdMembership = result.getOrNull()
                    break
                }
                val err = result.exceptionOrNull()
                lastError = err
                val isCodeTaken = err?.message?.contains("already taken", ignoreCase = true) == true
                if (!isCodeTaken) break
                collidedCount++
                if (attempt < maxAttempts) {
                    attemptCode = OrgCodeGenerator.storageId(OrgCodeGenerator.generateOrgCode())
                    _state.update { it.copy(codeCheckState = OrgCodeCheckState.Checking(attemptCode)) }
                }
            }

            if (createdMembership != null) {
                offlinePrefs.setLastSelectedOrgId(currentUserId, createdMembership.orgId)
                offlinePrefs.saveOrgEnvironmentPref(createdMembership.orgId, institutionEnvironment)
                offlinePrefs.saveOrgModuleToggles(createdMembership.orgId, enabledModules)
                val basePolicy = offlinePrefs.loadOwnerSuiteControlPolicy(createdMembership.orgId)
                offlinePrefs.saveOwnerSuiteControlPolicy(
                    createdMembership.orgId,
                    basePolicy.copy(
                        allowParentOnlineFeeGateway = com.example.domain.SuiteFeatureModule.FEES_UPI in enabledModules,
                        allowParentVideoPtm = com.example.domain.SuiteFeatureModule.CALLS_LIVE_CLASS in enabledModules,
                        allowParentCommunityAccess = com.example.domain.SuiteFeatureModule.MESSENGER_SOCIAL in enabledModules,
                        allowTransportCommunityChat = com.example.domain.SuiteFeatureModule.TRANSPORT_SHUTTLE in enabledModules,
                        studyToolsEnabled = com.example.domain.SuiteFeatureModule.HOMEWORK_DPP in enabledModules
                    )
                )
                val shouldPromptUpload = _state.value.localMigrationSummary.hasDataToUpload
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        selectedOrgId = createdMembership.orgId,
                        promptLocalMigrationForOrgId = if (shouldPromptUpload) createdMembership.orgId else null,
                        codeCheckState = OrgCodeCheckState.Idle
                    )
                }
                val display = OrgCodeGenerator.displayCode(createdMembership.orgCode)
                _snackbar.tryEmit("Created '${createdMembership.orgName}' ($display)")
                onCreated()
            } else {
                val exhaustedMsg = "Could not reserve a unique code. Please try again."
                val isPermissionDenied = lastError is com.google.firebase.firestore.FirebaseFirestoreException &&
                    lastError.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                val msg = when {
                    collidedCount >= maxAttempts -> exhaustedMsg
                    isPermissionDenied -> com.example.domain.i18n.suiteUiStr(
                        offlinePrefs.getHindiLabelsEnabled(),
                        "सर्वर नियमों ने नया संगठन बनाने का अनुरोध अस्वीकार कर दिया। कृपया ऐप अपडेट जाँचें या सहायता से संपर्क करें।",
                        "Server rules rejected creating the organisation. Please check for an app update or contact support."
                    )
                    else -> friendlyFirestoreErrorMessage(lastError ?: IllegalStateException(exhaustedMsg), p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "संगठन बनाया नहीं जा सका।", "Could not create organisation."))
                }
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = msg,
                        codeCheckState = if (collidedCount >= maxAttempts) {
                            OrgCodeCheckState.Error(exhaustedMsg)
                        } else {
                            it.codeCheckState
                        }
                    )
                }
            }
        }
    }

    fun lookupOrgCodeForJoin(rawCode: String) {
        val validation = OrgAccessEvaluator.validateOrgCode(rawCode)
        if (validation is OrgCodeValidation.Invalid) {
            _state.update { it.copy(joinLookupState = JoinOrgLookupState.Invalid(validation.reason)) }
            return
        }
        val code = (validation as OrgCodeValidation.Valid).normalized
        viewModelScope.launch {
            _state.update { it.copy(joinLookupState = JoinOrgLookupState.Searching(code), errorMessage = null) }
            val result = orgRepo.lookupOrgCode(code)
            result.onSuccess { found ->
                _state.update {
                    it.copy(
                        joinLookupState = if (found != null) {
                            JoinOrgLookupState.Found(found)
                        } else {
                            JoinOrgLookupState.NotFound(code)
                        }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        joinLookupState = JoinOrgLookupState.Error(
                            friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "संगठन कोड खोजा नहीं जा सका।", "Could not look up organisation code."))
                        )
                    )
                }
            }
        }
    }

    fun resetJoinLookup() {
        _state.update { it.copy(joinLookupState = JoinOrgLookupState.Idle, errorMessage = null) }
    }

    fun submitJoinRequest(
        orgLookup: CloudOrgCodeLookup,
        displayName: String,
        message: String,
        requestedRole: OrgRole = OrgRole.OTHER,
        phone: String = "",
        onSubmitted: () -> Unit
    ) {
        val validationError = com.example.domain.JoinRequestFormValidator.validate(displayName, phone, message)
        if (validationError != null) {
            _state.update { it.copy(errorMessage = validationError) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = orgRepo.submitJoinRequest(
                orgLookup = orgLookup,
                displayName = displayName,
                message = message,
                requestedRole = requestedRole,
                phone = phone
            )
            result.onSuccess {
                _state.update { it.copy(isSubmitting = false, joinLookupState = JoinOrgLookupState.Idle) }
                _snackbar.tryEmit("Join request sent to ${orgLookup.name}")
                onSubmitted()
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "जॉइन अनुरोध भेजा नहीं जा सका।", "Could not send join request."))
                    )
                }
            }
        }
    }

    fun cancelJoinRequest(orgId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = orgRepo.cancelJoinRequest(orgId)
            result.onSuccess {
                _state.update { it.copy(isSubmitting = false) }
                _snackbar.tryEmit("Join request cancelled")
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "अनुरोध रद्द नहीं हो सका।", "Could not cancel request."))
                    )
                }
            }
        }
    }

    fun redeemInviteCode(rawOrgCode: String, rawInviteCode: String, onJoined: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = orgRepo.redeemInviteCode(rawOrgCode, rawInviteCode)
            result.onSuccess { membership ->
                offlinePrefs.setLastSelectedOrgId(currentUserId, membership.orgId)
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        selectedOrgId = membership.orgId,
                        joinLookupState = JoinOrgLookupState.Idle
                    )
                }
                _snackbar.tryEmit("Joined '${membership.orgName}' as ${OrgRole.fromRaw(membership.role).label}")
                onJoined()
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "आमंत्रण कोड लागू नहीं हो सका।", "Could not redeem invite code."))
                    )
                }
            }
        }
    }

    fun deleteOwnAccount(
        reauthenticate: suspend () -> Result<Unit>,
        deleteOwnedOrgsConfirmed: Boolean = false,
        onResult: (ok: Boolean, error: String?) -> Unit
    ) {
        val account = _state.value.userAccount
        val memberships = account?.memberships.orEmpty()
        val pendingRequests = account?.pendingRequests.orEmpty()
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            // 1. Re-authenticate FIRST so we never delete Firestore docs if verification fails
            val reauthRes = reauthenticate()
            if (reauthRes.isFailure) {
                val msg = reauthRes.exceptionOrNull()?.localizedMessage
                    ?: "Re-authentication failed. Please try again."
                _state.update { it.copy(isSubmitting = false) }
                onResult(false, msg)
                return@launch
            }
            // 2. Delete owned orgs (if confirmed), memberships, deletedUsers tombstone, user profile, and Firebase Auth account
            val res = withContext(Dispatchers.IO) {
                orgRepo.deleteOwnAccount(
                    memberships = memberships,
                    pendingRequests = pendingRequests,
                    deleteOwnedOrgsConfirmed = deleteOwnedOrgsConfirmed
                )
            }
            res.onSuccess {
                withContext(Dispatchers.IO) {
                    localRepo.clearAllLocalTablesIfPresent()
                }
                offlinePrefs.clearAll()
                _state.update { it.copy(isSubmitting = false, selectedOrgId = null) }
                onResult(true, null)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "खाता हटाया नहीं जा सका।", "Could not delete account."))
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = msg
                    )
                }
                onResult(false, msg)
            }
        }
    }

    companion object {
        fun provideFactory(
            currentUserId: String,
            orgRepo: OrgCloudRepository,
            localRepo: ReportCardRepository,
            connectivityMonitor: NetworkConnectivityMonitor,
            offlinePrefs: OfflinePrefsStore
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                OrgSessionViewModel(
                    currentUserId = currentUserId,
                    orgRepo = orgRepo,
                    localRepo = localRepo,
                    connectivityMonitor = connectivityMonitor,
                    offlinePrefs = offlinePrefs
                )
            }
        }
    }
}
