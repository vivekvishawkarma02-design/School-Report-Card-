# UI String Cleanup & Single-Language Inventory (TASK UI-M6)

Tracks the repo-wide cleanup removing mixed bilingual labels (`"Hindi (English)"`, `"English / हिंदी"`, `"Phase <n>"`, and raw `"YYYY-MM-DD"` input instructions) across `app/src/main/java/com/example/ui/` and `app/src/main/res/values*/strings.xml`, ensuring **only the selected language** (chosen exclusively in Settings) renders on every screen.

---

## 1. Summary Metrics (Post-UI-M6)

| Check | Result | Enforcement |
|---|---|---|
| Disallowed `"Hindi (English)"` / `"English / हिंदी"` in `ui/` & `strings.xml` | `0` | `UiPolishSweepM6Test.staticGuard_zeroDisallowedBilingualPairsInUiAndStringResources` |
| Raw `AlertDialog(` across `app/src/main/java/com/example/` | `0` | `UiPolishSweepM6Test.staticGuards_zeroRawAlertDialogs_zeroPhaseNames_zeroYyyyMmDdInUi_fileSizeCap` |
| Non-Settings language toggles | `0` | `UiFoundationM1Test` |
| Raw `"YYYY-MM-DD"` strings in `ui/` | `0` | `UiPolishSweepM6Test` |
| `SimpleDateFormat(` in `ui/` outside `AppDatePickerField.kt` | `0` | `UiPolishSweepM6Test` |
| User-facing `"Phase <n>"` labels in `ui/` | `0` | `UiPolishSweepM6Test` |
| Screens with duplicate TopBar school-name header | `0` | Checked across all 53 screens (`AppTopBar` / `GlassTopBar`) |

---

## 2. Cleaned String Patterns & Locations

### A) Removed Mixed Hindi + English Labels
- **`SessionPromotionScreen.kt`, `SessionPromotionDialogsAndSummary.kt`, `SessionPromotionImportBackupViewModelExtensions.kt`:** Removed `"स्वामी (Owner)"` → `"संस्था स्वामी"`, `"(Alumni)"` glosses, and hardcoded `"Promoted"`, `"Grace"`, `"Detained"`, `"Passed Out"`, `"Left"`, `"Adm"`, `"Restricted"` English labels when Hindi is active.
- **`LibraryHubAndCatalogScreen.kt`, `LibraryCirculationAndReportsScreen.kt`, `LibraryDialogs.kt`:** Localized `"Returned"`, `"Issued to ... (Due ...)"`, `"Est. Fine:"`, `"d late"`, `"issues"`, `"copies"`, `"Issued"`, `"Due"`, and switched status pills to `l.status.labelHi`.
- **`SalaryProfilesAndRulesTab.kt`:** Replaced `"(केवल Owner)"` with `"(केवल संस्था स्वामी)"`.
- **`RemarksPtmGateViewModelExtensions.kt`, `SchoolViewModelAttendanceAndWorkload.kt`:** Cleaned `"(Left / TC)"` / `"(Closed)"` suffixes from Hindi error copy.
- **`StudentLeavingDialogs.kt`:** Replaced `'Cleared'` inside Hindi dues copy with `'बकाया रहित'`.
- **`ParentBridgeViewModelExtensions.kt`, `ParentLinkSelfTestScreen.kt`:** Replaced mixed `'Owner / Admin'`, `'Parent App'`, `'Settings'` tokens inside Hindi copy with Hindi equivalents (`संस्था स्वामी या एडमिन`, `अभिभावक ऐप`, `सेटिंग्स`).
- **`CurriculumTrackerScreen.kt`:** Replaced `"(Top N)"` gloss inside Hindi copy with `"सबसे पीछे चल रहे शीर्ष N विषय"`.
- **`StudentProfileFeesAndGateTabs.kt`:** Localized linked enquiry status (`"पूछताछ ..."` and `enq.status.hindiLabel`).
- **`AdSettingsAndSubscriptionCards.kt`:** Cleaned `"सहमति विकल्प बदलें (UMP)"` → `"सहमति विकल्प बदलें"`.
- **`DriverLinkHealthCard.kt`:** Cleaned `"लाइव दर्शक (UIDs)"` → `"लाइव दर्शक"`.
- **`res/values/strings.xml`:** Cleaned `marksheet_register_owner_only_msg` removing `" (Owner)"` from the Hindi string.

### B) Date & Time Formatting Upgrades (`Asia/Kolkata` IST)
- Added `formatIstDateLocalized`, `formatIstMonthYear`, `formatIstTimeHhMm12h`, and `formatIstDateTime` to `app/src/main/java/com/example/ui/design/AppProgressAndFormatters.kt` alongside `formatIstDateDdMmmYyyy` and `formatIndianRupees`.
- Replaced raw `SimpleDateFormat` calls in `SessionPromotionScreen.kt`, `StudentRemarksTab.kt`, and `RemarksPtmGateViewModelExtensions.kt` with IST helpers and `AppDatePickerField`.
- Replaced raw `"YYYY-MM-DD"` instruction in `SchoolViewModelTimetableAndLeaves.kt` with localized Hindi/English validation copy.

### C) Duplicate Header Removal (Item E)
Removed redundant `activeSchool.name` / school-title subtitles in `AppTopBar` / `GlassTopBar` across 23 screens so module context appears cleanly without repeating the school header:
`BackupExportScreen`, `BirthdaysScreen`, `BulkStudentImportScreen`, `CashBookScreen`, `CertificatesScreen`, `ClassDiaryScreen`, `EnquiryScreen`, `ExamsScreen`, `FeeManagementScreen`, `FeeRegisterScreen`, `LibraryHubAndCatalogScreen`, `MarksEntryScreen`, `MarksheetRegisterScreen`, `PrivacyAndDataHubScreen`, `RemarksAndPtmScreen`, `ReportsScreen`, `ResultAnalysisScreen`, `SessionPromotionScreen`, `StockScreen`, `StudentAttendanceScreen`, `TeachersAndAssignmentsScreen`, `UdiseExportScreen`, `WorkloadAndTeacherAttendanceScreens`.

---

## 3. Intentional Allow-List (Domain Technical Acronyms, Paper Sizes & Statutory Terms)

The static single-language guard explicitly permits the following universal technical, statutory, format, and domain tokens when embedded in Hindi sentences (and skips the Settings-only language toggle `"हिं / EN"` / `"EN / हिं"` in `BilingualUiLabels.kt`):

- **Document / Export Formats & IDs:** `PDF`, `CSV`, `XLSX`, `ZIP`, `JSON`, `UTF-8`, `A4`, `A5`, `CR80`, `QR`, `ID`, `v` (version badge prefix e.g. `(v2)`)
- **Indian School / Statutory / Banking Acronyms:** `UDISE`, `UDISE+`, `DPDP`, `PII`, `DPO`, `CA` (Chartered Accountant / legal review banner), `RTE`, `EWS`, `GST`, `IFSC`, `UPI`, `PIN`, `OTP`, `SMS`, `TC`, `PEN`, `CWSN`, `Aadhaar`, `ISO`, `SC`, `ST`, `OBC`, `PTM`
- **Academic Exam & Class Codes:** `UT1`, `UT2`, `UT-I`, `UT-II`, `LKG`, `UKG`
- **Platform / Hardware / Schema Terms:** `WhatsApp`, `Google Play`, `Play`, `AdMob`, `GPS`, `CCTV`, `AI`, `childBusStatus` (Firestore collection name inside DPDP Driver Retention documentation)
- **Unit Note (Domain Enums):** Untouched `domain/` display enums (e.g., `StockModelsAndEngine.kt`, `TransportModelsAndEngine.kt`, `StudentLeavingEngine.kt`, `SignatureModelsAndEngine.kt`, `StockCatalogEngine.kt`, `SessionPromotionImportBackupEngine.kt`) retain existing bilingual enum properties per the UI-M6 "do not touch domain models" guardrail; new UI code selects `.labelHi` / `.labelEn` based on `isHindi`.

---

## 4. PDF Typography, IST Dates & Indian Money Helper (TASK D2-A & TASK D2-B)

- **PDF typography/money helper — D2-B done, all 20 generators migrated.**
- All 6 money-heavy PDF generators (D2-A) and all 14 remaining PDF generators (D2-B) now share `util/PdfTypographyAndMoneyHelper.kt` (`warmUp`, `regular`, `bold`, `paint`, `money`, `moneyPlain`, `istDate`, `istDateTime`, `istDateFromIso`, `istFileStamp`, `wrap`, `fitText`) backed by `res/font/noto_sans_devanagari.ttf` with safe `Typeface.SANS_SERIF` fallback.
- **Formatting / intentional notes:**
  - `LibraryPdfExporter.kt` and `StockAndDocumentPdfGenerator.kt` store values in paise and delegate whole-rupee Indian 2-2-3 grouping to `PdfTypographyAndMoneyHelper.money(wholeRs)`, appending `.pp` fractional paise only when `paise % 100 != 0`.
  - No Firestore rules, Firestore schemas, ViewModel business math, or page dimensions were altered.

