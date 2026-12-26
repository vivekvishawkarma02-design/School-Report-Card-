# M-FINAL — Main App Launch Audit Report (`com.vivek.schoolreportcard`)

> **शाखा:** `docs/m-final-audit` (केवल दस्तावेज़ व छोटे सुरक्षा फ़िक्स; `firestore.rules`, `.github/workflows/*`, और `main` पर कोई सीधा बदलाव नहीं)।  
> **पर्यावरण सीमा:** स्थानीय Termux में JDK/Android SDK व Firestore Emulator JAR न होने के कारण `:app:compileReleaseKotlin`, Gradle unit/Robolectric tests, Lint और `strippedAst` बाइट-गणना **यहाँ सत्यापित नहीं हो सके** (CI/Dev पर आवश्यक)।

---

## 1. संख्यात्मक जांच (Preamble F)

| जांच | सत्यापित परिणाम | स्रोत |
|---|---|---|
| Kotlin Import Resolver (`check-kotlin-imports.mjs`) | **`files=643 symbols=16900 importsChecked=10080 broken=0`** | स्थानीय Node जांच |
| `AndroidManifest.xml` `<uses-permission>` | **ठीक `3`** (`INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID`) | [AndroidManifest.xml](app/src/main/AndroidManifest.xml) |
| Room DB Version | **`version = 7`** (कोई v8 migration/table नहीं) | [AppDatabase.kt](app/src/main/java/com/example/data/AppDatabase.kt) |
| `strings.xml` Parity (`values/` बनाम `values-en/`) | **`293` बनाम `293`**, `0` duplicate keys | XML पार्सर जांच |
| Diff कोड स्वच्छता (`origin/main...HEAD`) | `AlertDialog(` = **`0`**, `!!` = **`0`**, `Color(0x` = **`0`**, `RoundedCornerShape(N.dp)` = **`0`**, `*Phase*.kt` = **`0`** | Diff स्कैन |
| `.kt` फ़ाइल आकार नियम | कोई पुरानी `>1,500`L फ़ाइल बड़ी नहीं हुई (`ParentLinkDiagnosticsAndErrors.kt`: `1,383`L; `SchoolViewModelObservers.kt`: `1,569`L घटी) | लाइन गिनती |

---

## 2. `firestore.rules` स्थिति व अंतर (Console बनाम Repo)

- **Functions जाँच (`check-firestore-rules-functions.mjs`):** **`totalFunctions=351`**, **`databaseScope=89`**, **`maxScopeCount=95 <= 100`** (`organisations/{O}`) — पास।
- **`strippedAst` जाँच (`check-firestore-rules-size.mjs`):** **सत्यापित नहीं** (`cloud-firestore-emulator-*.jar` स्थानीय रूप से अनुपस्थित — CI `verify-tests.yml` में आवश्यक)।
- **Repo बनाम लाइव Console अंतर (OWNER को पूछने की सूची):**
  1. क्या repo के वर्तमान `firestore.rules` (जिसमें `D6-1c` / `ORG-CODE-2` या `CS-BUDGET-1` आदि शामिल/लंबित हैं) **Firebase Console पर लाइव deployed** हैं? *(इस काम में `firestore.rules` को छुआ नहीं गया।)*
  2. `D7B-2 Part B` (`childDetails` subcollection नियम) अभी लागू नहीं है क्योंकि मालिक के प्रश्न **Q2–Q6** अनुत्तरित हैं।
  3. `D4B-1` / `D4B-2` (पैसे/रसीद सर्वर-साइड लॉक) केवल प्रस्तावित हैं और नियमों की पुष्टि बिना नहीं बनाए गए।

---

## 3. Remote Config Flags की पूर्ण तालिका (`20` कुंजियाँ — सभी `false`)

*(पूर्ण तालिका व सुरक्षित Rollout क्रम [docs/REMOTE_CONFIG_FLAGS.md](docs/REMOTE_CONFIG_FLAGS.md) और [RemoteConfigFlagsRegistryTest.kt](app/src/test/java/com/example/RemoteConfigFlagsRegistryTest.kt) द्वारा सत्यापित — **0 flag default `true` नहीं है**।)*

- `promotion_continuity_v2_enabled`, `promotion_carry_parent_links_enabled`, `promotion_carry_aux_enabled`, `promotion_invite_slips_enabled`, `app_check_enabled`, `org_alias_code_enabled`, `parent_adoption_hub_enabled`, `upi_slip_qr_enabled`, `live_class_links_enabled`, `houses_clubs_enabled`, `firestore_bounded_v2_enabled`, `academic_grading_v2_enabled`, `exam_publish_lock_enabled`, `result_fee_withhold_enabled`, `marksheet_stale_badge_enabled`, `attendance_absentee_alerts_enabled`, `master_timetable_clash_enabled`, `regional_languages_enabled`, `beginner_guide_v2_enabled`, `android_suite_hardening_v1_enabled`।
- Legal-doc-only (Main स्रोत में अनुपस्थित, `RemoteConfigFlagsRegistryTest` से लॉक्ड): `plan_gating_enabled`, `bus_live_enabled_parent`, `bus_contract_v11_enabled*`।

---

## 4. `AndroidManifest.xml` घटकों व अनुमतियों की समीक्षा

- **Permissions:** ठीक `3` (`INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID`)।
- **Exported Components:**
  - `.MainActivity` — `android:exported="true"` (आवश्यक: `android.intent.action.MAIN` + `LAUNCHER`)।
  - `androidx.core.content.FileProvider` — `android:exported="false"`, `grantUriPermissions="true"`।
- **निष्कर्ष:** कोई अतिरिक्त या असुरक्षित `exported="true"` Service, BroadcastReceiver, ContentProvider या Deep Link मौजूद नहीं है।

---

## 5. डेटा-सुरक्षा व Sign-Out / Local-Mode Wipe मैप

| स्थान | क्या सहेजा जाता है | साफ़ कब होता है |
|---|---|---|
| **Firestore (`organisations/{O}/...`)** | 94 स्कूल/अकादमिक/फ़ीस/वेतन/DPDP उप-संग्रह + `users/{uid}` | Owner द्वारा `deleteOrganisation` या यूज़र द्वारा `deleteOwnAccount` (`OrgLifecycleAndTeardownRepository.kt`) |
| **Room (`AppDatabase` v7)** | स्थानीय छात्र/स्कूल/अंक कैश | Sign-out पर `AuthManager.signOutAndClearLocalCache` → `AppDatabase.clearAllTablesIfPresent` |
| **`OfflinePrefsStore`** | org cache, pending edits, UPI config, grouping, D5-B grading & locks | `clearAll()` (`AuthManager:576`) भाषा/इंस्टॉल-ग्रेस छोड़कर सब साफ़ करता है |
| **`AcademicDepthPrefsStore`** | Fee withhold policy, marksheet rule digests, room assignments, regional language | *(इसी ऑडिट में फ़िक्स)* `clearAll()` जोड़ा गया और `AuthManager.signOutAndClearLocalCache` में वायर किया गया |
| **`MaskedErrorLog` / Crashlytics** | 20 masked त्रुटियाँ / Crashlytics (8 गैर-PII कुंजियाँ) | `MaskedErrorLog.clear()` sign-out पर |

- **Local-Mode Wipe चेतावनी (फ़िक्स जोड़ा गया):** `CloudMigrationAndOrgDialogs.kt:589` अपलोड के समय डेटा सुरक्षित रखता है, लेकिन Settings में Sign Out पर `AppDatabase` साफ़ हो जाता है। ऑडिट फ़िक्स के तहत अब `localMigrationSummary.hasDataToUpload == true` होने पर Sign Out पर `SettingsDataAndAccountGroups.kt` में स्पष्ट चेतावनी `GlassDialog` दिखती है।

---

## 6. सुरक्षा, Secrets, Debug कोड व लॉगिंग स्कैन

1. **Secrets / Personal Email:** कोई API कुंजी, निजी कुंजी या UPI VPA हार्डकोड नहीं मिला। केवल `app/src/main/java/com/example/domain/LegalConfig.kt:11` पर `CONTACT_EMAIL_PLACEHOLDER = "vivekvishawkarma10@gmail.com"` पहले से मौजूद है — लॉन्च से पहले आधिकारिक support email से बदलें `[OWNER TO CONFIRM - CA/वकील]`।
2. **Debug-only कोड:** सभी परीक्षण क्रैश, sample data, और ad simulation कार्ड `BuildConfig.DEBUG` से रक्षित हैं (`AdTriggers.kt:368`, `CrashReporter.kt:411`, `AdSettingsAndSubscriptionCards.kt:443`)।
3. **Log / PII:**
   - **फ़िक्स:** `RegionalLanguageFlags.kt:72` में raw `${t.message}` की जगह `${t::class.java.simpleName}` किया गया।
   - `PromotionParentRepairRepository.kt`, `PromotionAuxCarryRepository.kt` और D5-B फ़ाइलें सुरक्षित `simpleName` व summary लॉग उपयोग करती हैं; `AdMobController.kt` व `StudentLeavingRepository.kt` के `Log.w` `if (BuildConfig.DEBUG)` में हैं।

---

## 7. बिल्ड, ProGuard/R8 व `.github/workflows/release-aab.yml` (केवल पठन)

- **ProGuard / R8 ([app/proguard-rules.pro](app/proguard-rules.pro)):** `com.example.domain.**`, `@Keep`, Firestore `@PropertyName`, Room entities, Coroutines `MainDispatcherFactory`, Credentials/GoogleId, AdMob + UMP, और Play Billing की सुरक्षा पंक्तियाँ सही ढंग से मौजूद हैं; release `isMinifyEnabled = true` ([app/build.gradle.kts](app/build.gradle.kts#L68))।
- **`:app:compileReleaseKotlin` व `lint`:** स्थानीय Termux में JDK/Android SDK अनुपस्थित होने से **सत्यापित नहीं** — CI/Dev पर चलाना अनिवार्य है।
- **`.github/workflows/release-aab.yml` (294 पंक्तियाँ — केवल पठन समीक्षा):**
  - Triggers: केवल `workflow_dispatch` और `push.tags: ['v*']` (PR leak जोखिम नहीं), `concurrency` समूह व न्यूनतम `contents: read` सेट हैं।
  - चारों secrets (`UPLOAD_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_SERVICES_JSON`), `com.vivek.schoolreportcard` पैकेज चेक, semver/int validation, `jarsigner -verify`, R8 mapping साइज चेक व secret cleanup (`if: always()`) पहले से मजबूत हैं।
  - **छोटी सावधानी:** `release-aab.yml` AAB बनाने से पहले सीधे `:app:testDebugUnitTest` नहीं चलाता (मानता है `verify-tests.yml` पहले पास हो चुका है); साथ ही GitHub Settings में `v*` tag protection चालू रखें और Play Console App Signing SHA-1/SHA-256 को Firebase में जोड़ें।

---

## 8. लॉन्च-रोधी (Blockers) व GO / NO-GO सिफ़ारिश

### क्रमबद्ध Blockers (गंभीर पहले)
1. **सत्यापन अपूर्ण (CI/Dev अनिवार्य):** स्थानीय माहौल में JDK/SDK व Emulator न होने से `:app:testDebugUnitTest`, `:app:compileReleaseKotlin`, `lint`, और `firestore.rules` `strippedAst` / security tests अभी तक run नहीं हुए।
2. **Hosted Legal URLs व Support Email:** `LegalConfig.kt` में `LEGAL_PRIVACY_POLICY_URL`, `LEGAL_DELETE_ACCOUNT_URL`, `LEGAL_SUPPORT_URL` खाली/build-injected हैं और line `11` पर व्यक्तिगत email placeholder है `[OWNER TO CONFIRM - CA/वकील]`।
3. **Play Signing SHA-256 + Firebase Rules Sync:** लाइव Firebase Console rules की पुष्टि और Closed Testing में Play App Signing SHA-256 को Firebase Android client में जोड़ना बाकी है।
4. **Closed Testing (12 testers × 14 दिन):** व्यक्तिगत Play खाता नियम।

### स्पष्ट सिफ़ारिश
- **अभी तुरंत Production Push के लिए तैयार: नहीं (NO-GO until Blockers 1–4 cleared)।**
- **Closed Testing (Internal Track) के लिए आगे बढ़ने की स्थिति: हाँ (GO once Blockers #1–#2 clear),** क्योंकि सभी `20` जोखिम-पूर्ण/नए Remote Config फ़्लैग सुरक्षित रूप से डिफ़ॉल्ट **`false`** पर लॉक्ड हैं।
