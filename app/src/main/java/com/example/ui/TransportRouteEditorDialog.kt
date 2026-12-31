package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.StopLocationParseResult
import com.example.domain.StopLocationParser
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.VehicleOwnershipType
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import java.util.UUID
import com.example.domain.i18n.suiteUiStr

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportRouteEditorDialog(
    existing: TransportRouteRecord?,
    isHindi: Boolean,
    isOwner: Boolean = false,
    currentClassPaidSlotsFor: (com.example.domain.TransportVehicleClass) -> Int = { 0 },
    otherPinnedCountFor: (com.example.domain.TransportVehicleClass) -> Int = { 0 },
    planPinned: Boolean = existing?.planPinned ?: false,
    onPlanPinnedChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        routeName: String,
        vehicleNumber: String,
        vehicleType: String,
        seatCapacity: Int,
        driverName: String,
        driverPhone: String,
        monthlyFeeRs: Int,
        stops: List<TransportStop>,
        pickupOnlyFeeRs: Int,
        dropOnlyFeeRs: Int,
        vehicleOwnership: VehicleOwnershipType,
        ownerContractorName: String,
        ownerContractorPhone: String,
        monthlyRentRs: Int,
        driverLicenceNo: String,
        driverLicenceExpiryIso: String,
        conductorName: String,
        conductorPhone: String,
        setError: (String) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var routeName by remember { mutableStateOf(existing?.routeName.orEmpty()) }
    var vehicleType by remember { mutableStateOf(existing?.vehicleType ?: "Bus") }
    var vehicleNumber by remember { mutableStateOf(existing?.vehicleNumber.orEmpty()) }
    var seatCapacity by remember { mutableStateOf((existing?.seatCapacity ?: 30).toString()) }

    var vehicleOwnership by remember { mutableStateOf(existing?.vehicleOwnership ?: VehicleOwnershipType.OWN) }
    var contractorName by remember { mutableStateOf(existing?.ownerContractorName.orEmpty()) }
    var contractorPhone by remember { mutableStateOf(existing?.ownerContractorPhone.orEmpty()) }
    var monthlyRentText by remember {
        mutableStateOf(if ((existing?.monthlyRentRs ?: 0) > 0) existing?.monthlyRentRs.toString() else "")
    }

    var driverName by remember { mutableStateOf(existing?.driverName.orEmpty()) }
    var driverPhone by remember { mutableStateOf(existing?.driverPhone.orEmpty()) }
    var driverLicenceNo by remember { mutableStateOf(existing?.driverLicenceNo.orEmpty()) }
    var driverLicenceExpiry by remember { mutableStateOf(existing?.driverLicenceExpiryIso.orEmpty()) }

    var conductorName by remember { mutableStateOf(existing?.conductorName.orEmpty()) }
    var conductorPhone by remember { mutableStateOf(existing?.conductorPhone.orEmpty()) }

    var monthlyFee by remember { mutableStateOf((existing?.monthlyFeeRs ?: 600).toString()) }
    var pickupFee by remember {
        mutableStateOf(if ((existing?.pickupOnlyFeeRs ?: 0) > 0) existing?.pickupOnlyFeeRs.toString() else "")
    }
    var dropFee by remember {
        mutableStateOf(if ((existing?.dropOnlyFeeRs ?: 0) > 0) existing?.dropOnlyFeeRs.toString() else "")
    }

    val stops = remember {
        mutableStateListOf<TransportStop>().apply {
            if (existing != null) addAll(existing.stops)
        }
    }
    var editingLocationStopIdx by remember { mutableStateOf<Int?>(null) }
    var editingStopLocationDraft by remember { mutableStateOf("") }
    var newStopName by remember { mutableStateOf("") }
    var newStopTime by remember { mutableStateOf("") }
    var newStopBothFee by remember { mutableStateOf("") }
    var newStopPickupFee by remember { mutableStateOf("") }
    var newStopDropFee by remember { mutableStateOf("") }
    var newStopLocation by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) {
            p10Label(isHindi, "नया रूट / वाहन जोड़ें", "Add Route / Vehicle")
        } else {
            p10Label(isHindi, "रूट व वाहन संपादित करें", "Edit Route / Vehicle")
        },
        icon = Icons.Default.DirectionsBus,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            onSave(
                routeName,
                vehicleNumber,
                vehicleType,
                seatCapacity.toIntOrNull() ?: 30,
                driverName,
                driverPhone,
                monthlyFee.toIntOrNull() ?: 0,
                stops.toList(),
                pickupFee.toIntOrNull() ?: 0,
                dropFee.toIntOrNull() ?: 0,
                vehicleOwnership,
                contractorName,
                contractorPhone,
                monthlyRentText.toIntOrNull() ?: 0,
                driverLicenceNo,
                driverLicenceExpiry,
                conductorName,
                conductorPhone
            ) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        confirmTestTag = "route_dialog_save_button"
    ) {
        errorText?.let { err ->
            Text(
                text = err,
                color = colors.negativeAmount,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        GlassTextField(
            value = routeName,
            onValueChange = { routeName = it; errorText = null },
            label = p10Label(isHindi, "रूट का नाम *", "Route Name *"),
            singleLine = true,
            modifier = Modifier.testTag("route_dialog_name_input")
        )

        GlassTextField(
            value = monthlyFee,
            onValueChange = { monthlyFee = it.filter(Char::isDigit) },
            label = p10Label(isHindi, "आना-जाना शुल्क ₹ *", "Both Ways Fee ₹ *"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.testTag("route_dialog_both_fee_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = pickupFee,
                    onValueChange = { pickupFee = it.filter(Char::isDigit) },
                    label = p10Label(isHindi, "पिकअप ₹", "Pickup ₹"),
                    placeholder = monthlyFee.ifBlank { "Same" },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("route_dialog_pickup_fee_input")
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = dropFee,
                    onValueChange = { dropFee = it.filter(Char::isDigit) },
                    label = p10Label(isHindi, "ड्रॉप ₹", "Drop ₹"),
                    placeholder = monthlyFee.ifBlank { "Same" },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("route_dialog_drop_fee_input")
                )
            }
        }

        CollapsibleGlassSection(
            title = p10Label(isHindi, "वाहन विवरण व स्वामित्व", "Vehicle & Ownership"),
            initiallyExpanded = existing != null
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                listOf("Bus", "Van", "Auto").forEach { vType ->
                    GlassChip(
                        label = vType,
                        selected = vehicleType.equals(vType, ignoreCase = true),
                        onClick = { vehicleType = vType }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1.2f)) {
                    GlassTextField(
                        value = vehicleNumber,
                        onValueChange = { vehicleNumber = it.uppercase() },
                        label = p10Label(isHindi, "गाड़ी नंबर", "Vehicle No"),
                        singleLine = true
                    )
                }
                Box(modifier = Modifier.weight(0.8f)) {
                    GlassTextField(
                        value = seatCapacity,
                        onValueChange = { seatCapacity = it.filter(Char::isDigit) },
                        label = p10Label(isHindi, "सीटें", "Seats"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            }
            if (isOwner) {
                val detectedClass = com.example.domain.TransportPlanEngine.classifyVehicleClass(vehicleType)
                VehiclePlanPinSwitchSection(
                    planPinned = planPinned,
                    onPinnedChange = onPlanPinnedChange,
                    currentClassPaidSlots = currentClassPaidSlotsFor(detectedClass),
                    otherPinnedInClassCount = otherPinnedCountFor(detectedClass),
                    vehicleClass = detectedClass,
                    isHindi = isHindi
                )
            }
            Text(
                text = p10Label(isHindi, "वाहन स्वामित्व", "Vehicle Ownership"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                VehicleOwnershipType.entries.forEach { own ->
                    GlassChip(
                        label = own.label(isHindi),
                        selected = vehicleOwnership == own,
                        onClick = { vehicleOwnership = own }
                    )
                }
            }
            if (vehicleOwnership == VehicleOwnershipType.RENTED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = contractorName,
                            onValueChange = { contractorName = it },
                            label = p10Label(isHindi, "मालिक / ठेकेदार", "Owner / Contractor"),
                            singleLine = true
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = contractorPhone,
                            onValueChange = { contractorPhone = it },
                            label = p10Label(isHindi, "फोन", "Phone"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true
                        )
                    }
                }
                GlassTextField(
                    value = monthlyRentText,
                    onValueChange = { monthlyRentText = it.filter(Char::isDigit) },
                    label = p10Label(isHindi, "मासिक किराया ₹", "Monthly Rent ₹"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        }

        CollapsibleGlassSection(
            title = p10Label(isHindi, "ड्राइवर और कंडक्टर", "Driver & Conductor"),
            initiallyExpanded = existing?.driverName?.isNotBlank() == true
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = driverName,
                        onValueChange = { driverName = it },
                        label = p10Label(isHindi, "ड्राइवर नाम", "Driver Name"),
                        singleLine = true
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = driverPhone,
                        onValueChange = { driverPhone = it },
                        label = p10Label(isHindi, "ड्राइवर फोन", "Phone"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = driverLicenceNo,
                        onValueChange = { driverLicenceNo = it.uppercase() },
                        label = p10Label(isHindi, "लाइसेंस नं.", "Licence No"),
                        singleLine = true
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = driverLicenceExpiry,
                        onValueChange = { driverLicenceExpiry = it },
                        label = p10Label(isHindi, "लाइसेंस समाप्ति", "Lic. Expiry"),
                        placeholder = p10Label(isHindi, "उदा. 2028-05-15", "e.g. 2028-05-15"),
                        singleLine = true
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = conductorName,
                        onValueChange = { conductorName = it },
                        label = p10Label(isHindi, "कंडक्टर (वैकल्पिक)", "Conductor (opt)"),
                        singleLine = true
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = conductorPhone,
                        onValueChange = { conductorPhone = it },
                        label = p10Label(isHindi, "कंडक्टर फोन", "Phone"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true
                    )
                }
            }
        }

        CollapsibleGlassSection(
            title = p10Label(isHindi, "स्टॉप तालिका", "Stops Table"),
            badgeText = "${stops.size}",
            initiallyExpanded = stops.isNotEmpty()
        ) {
            stops.forEachIndexed { idx, st ->
                val isEditingLocation = editingLocationStopIdx == idx
                val editLocParse = remember(editingStopLocationDraft, isEditingLocation) {
                    if (isEditingLocation) StopLocationParser.parse(editingStopLocationDraft) else StopLocationParseResult.Empty
                }
                GlassSurface(
                    shape = RoundedCornerShape(radii.sm),
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route_stop_item_$idx")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${st.stopName}" +
                                        if (st.pickupTime.isNotBlank()) " (${st.pickupTime})" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                val feeSummary = buildString {
                                    append(if (st.monthlyFeeRs > 0) "Both ${formatIndianRupees(st.monthlyFeeRs)}" else "Route fee")
                                    if (st.pickupOnlyFeeRs > 0) append(" • Pick ${formatIndianRupees(st.pickupOnlyFeeRs)}")
                                    if (st.dropOnlyFeeRs > 0) append(" • Drop ${formatIndianRupees(st.dropOnlyFeeRs)}")
                                }
                                Text(
                                    text = feeSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                if (st.hasValidCoordinates) {
                                    Text(
                                        text = StopLocationParser.formatPreview(st.lat, st.lng),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.positiveAmount,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.testTag("stop_coords_preview_$idx")
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (isEditingLocation) {
                                        editingLocationStopIdx = null
                                    } else {
                                        editingLocationStopIdx = idx
                                        editingStopLocationDraft = StopLocationParser.formatInput(st.lat, st.lng)
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stop_edit_location_btn_$idx")
                            ) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = p10Label(isHindi, "स्टॉप स्थान बदलें", "Edit stop location"),
                                    tint = if (st.hasValidCoordinates) colors.positiveAmount else colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (idx > 0) {
                                IconButton(
                                    onClick = {
                                        val item = stops.removeAt(idx)
                                        stops.add(idx - 1, item)
                                        if (editingLocationStopIdx == idx) editingLocationStopIdx = idx - 1
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = p10Label(isHindi, "ऊपर ले जाएँ", "Move up"), modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < stops.lastIndex) {
                                IconButton(
                                    onClick = {
                                        val item = stops.removeAt(idx)
                                        stops.add(idx + 1, item)
                                        if (editingLocationStopIdx == idx) editingLocationStopIdx = idx + 1
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = p10Label(isHindi, "नीचे ले जाएँ", "Move down"), modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = {
                                    stops.removeAt(idx)
                                    if (editingLocationStopIdx == idx) editingLocationStopIdx = null
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = p10Label(isHindi, "स्टॉप हटाएँ", "Remove stop"), tint = colors.negativeAmount, modifier = Modifier.size(18.dp))
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = when {
                                    isEditingLocation -> p10Label(isHindi, "लोकेशन संपादन बंद करें", "Done Location")
                                    st.hasValidCoordinates -> p10Label(isHindi, "लोकेशन बदलें", "Edit Location")
                                    else -> p10Label(isHindi, "लोकेशन जोड़ें", "Add Location")
                                },
                                onClick = {
                                    if (isEditingLocation) {
                                        editingLocationStopIdx = null
                                    } else {
                                        editingLocationStopIdx = idx
                                        editingStopLocationDraft = StopLocationParser.formatInput(st.lat, st.lng)
                                    }
                                },
                                variant = GlassButtonVariant.Text,
                                leadingIcon = Icons.Default.LocationOn,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("stop_action_location_btn_$idx")
                            )
                            if (st.hasValidCoordinates) {
                                GlassButton(
                                    text = p10Label(isHindi, "लोकेशन हटाएँ", "Clear Location"),
                                    onClick = {
                                        stops[idx] = st.copy(lat = null, lng = null)
                                        if (isEditingLocation) {
                                            editingStopLocationDraft = ""
                                        }
                                    },
                                    variant = GlassButtonVariant.Text,
                                    isDestructive = true,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stop_clear_location_btn_$idx")
                                )
                            }
                            if (!isEditingLocation && st.hasValidCoordinates) {
                                GlassButton(
                                    text = p10Label(isHindi, "मैप में खोलें", "Open in Maps"),
                                    onClick = {
                                        val lat = st.lat ?: return@GlassButton
                                        val lng = st.lng ?: return@GlassButton
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse(StopLocationParser.formatGeoUri(lat, lng, st.stopName))
                                                )
                                            )
                                        }
                                    },
                                    variant = GlassButtonVariant.Text,
                                    leadingIcon = Icons.Default.OpenInNew,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stop_open_maps_btn_$idx")
                                )
                            }
                        }

                        if (isEditingLocation) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "Google Maps में स्टॉप पिन दबाकर निर्देशांक (26.8467, 80.9462) या पूरा लिंक कॉपी करें। किसी लोकेशन अनुमति की आवश्यकता नहीं है।",
                                    "Copy coordinates (26.8467, 80.9462) or full URL from Google Maps. No device location permission needed."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            GlassTextField(
                                value = editingStopLocationDraft,
                                onValueChange = { raw ->
                                    editingStopLocationDraft = raw
                                    when (val parsed = StopLocationParser.parse(raw)) {
                                        is StopLocationParseResult.Empty -> {
                                            stops[idx] = st.copy(lat = null, lng = null)
                                        }
                                        is StopLocationParseResult.Valid -> {
                                            stops[idx] = st.copy(lat = parsed.lat, lng = parsed.lng)
                                        }
                                        is StopLocationParseResult.Invalid -> Unit
                                    }
                                },
                                label = p10Label(
                                    isHindi,
                                    "स्टॉप स्थान (वैकल्पिक: lat, lng या Maps लिंक)",
                                    "Stop location (opt: lat, lng or Maps link)"
                                ),
                                placeholder = "26.8467, 80.9462",
                                singleLine = true,
                                modifier = Modifier.testTag("stop_edit_location_input_$idx")
                            )
                            when (editLocParse) {
                                is StopLocationParseResult.Valid -> {
                                    Text(
                                        text = StopLocationParser.formatPreview(editLocParse.lat, editLocParse.lng),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.positiveAmount,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("stop_edit_location_preview_$idx")
                                    )
                                    GlassButton(
                                        text = p10Label(isHindi, "मैप में खोलें", "Open in Maps"),
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Intent.ACTION_VIEW,
                                                        Uri.parse(
                                                            StopLocationParser.formatGeoUri(
                                                                editLocParse.lat,
                                                                editLocParse.lng,
                                                                st.stopName
                                                            )
                                                        )
                                                    )
                                                )
                                            }
                                        },
                                        variant = GlassButtonVariant.Secondary,
                                        leadingIcon = Icons.Default.OpenInNew,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("stop_edit_open_maps_btn_$idx")
                                    )
                                }
                                is StopLocationParseResult.Invalid -> {
                                    Text(
                                        text = suiteUiStr(isHindi, editLocParse.reasonHi, editLocParse.reasonEn),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.negativeAmount,
                                        modifier = Modifier.testTag("stop_edit_location_error_$idx")
                                    )
                                }
                                is StopLocationParseResult.Empty -> Unit
                            }
                        }
                    }
                }
            }

            val newStopParse = remember(newStopLocation) { StopLocationParser.parse(newStopLocation) }

            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Subtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Box(modifier = Modifier.weight(1.2f)) {
                            GlassTextField(
                                value = newStopName,
                                onValueChange = { newStopName = it },
                                label = p10Label(isHindi, "स्टॉप नाम", "Stop Name"),
                                singleLine = true,
                                modifier = Modifier.testTag("add_stop_name_input")
                            )
                        }
                        Box(modifier = Modifier.weight(0.8f)) {
                            GlassTextField(
                                value = newStopTime,
                                onValueChange = { newStopTime = it },
                                label = p10Label(isHindi, "समय", "Time"),
                                placeholder = "07:30",
                                singleLine = true
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = newStopBothFee,
                                onValueChange = { newStopBothFee = it.filter(Char::isDigit) },
                                label = "Both ₹",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = newStopPickupFee,
                                onValueChange = { newStopPickupFee = it.filter(Char::isDigit) },
                                label = "Pick ₹",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = newStopDropFee,
                                onValueChange = { newStopDropFee = it.filter(Char::isDigit) },
                                label = "Drop ₹",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                    }
                    GlassTextField(
                        value = newStopLocation,
                        onValueChange = { newStopLocation = it; errorText = null },
                        label = p10Label(
                            isHindi,
                            "स्टॉप स्थान (वैकल्पिक: lat, lng या Maps लिंक)",
                            "Stop location (opt: lat, lng or Maps link)"
                        ),
                        placeholder = "26.8467, 80.9462",
                        singleLine = true,
                        modifier = Modifier.testTag("add_stop_location_input")
                    )
                    when (newStopParse) {
                        is StopLocationParseResult.Valid -> {
                            Text(
                                text = StopLocationParser.formatPreview(newStopParse.lat, newStopParse.lng),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.positiveAmount,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("add_stop_location_preview")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "मैप में खोलें", "Open in Maps"),
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse(
                                                    StopLocationParser.formatGeoUri(
                                                        newStopParse.lat,
                                                        newStopParse.lng,
                                                        newStopName.ifBlank { "Bus Stop" }
                                                    )
                                                )
                                            )
                                        )
                                    }
                                },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.OpenInNew,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("add_stop_open_maps_btn")
                            )
                        }
                        is StopLocationParseResult.Invalid -> {
                            Text(
                                text = suiteUiStr(isHindi, newStopParse.reasonHi, newStopParse.reasonEn),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.negativeAmount,
                                modifier = Modifier.testTag("add_stop_location_error")
                            )
                        }
                        is StopLocationParseResult.Empty -> Unit
                    }
                    GlassButton(
                        text = p10Label(isHindi, "स्टॉप जोड़ें", "Add Stop to Table"),
                        onClick = {
                            val cleanName = newStopName.trim()
                            if (cleanName.isNotEmpty()) {
                                val (lat, lng) = when (val parsed = StopLocationParser.parse(newStopLocation)) {
                                    is StopLocationParseResult.Valid -> parsed.lat to parsed.lng
                                    is StopLocationParseResult.Empty -> null to null
                                    is StopLocationParseResult.Invalid -> {
                                        errorText = suiteUiStr(isHindi, parsed.reasonHi, parsed.reasonEn)
                                        return@GlassButton
                                    }
                                }
                                stops.add(
                                    TransportStop(
                                        stopId = "stop_${UUID.randomUUID().toString().replace("-", "").take(6)}",
                                        stopName = cleanName,
                                        pickupTime = newStopTime.trim(),
                                        monthlyFeeRs = newStopBothFee.toIntOrNull() ?: 0,
                                        pickupOnlyFeeRs = newStopPickupFee.toIntOrNull() ?: 0,
                                        dropOnlyFeeRs = newStopDropFee.toIntOrNull() ?: 0,
                                        lat = lat,
                                        lng = lng
                                    )
                                )
                                newStopName = ""
                                newStopTime = ""
                                newStopBothFee = ""
                                newStopPickupFee = ""
                                newStopDropFee = ""
                                newStopLocation = ""
                            }
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Add,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("add_stop_submit_button")
                    )
                }
            }
        }
    }
}
