# Play Store Listing & Console Pack — School Report Card (Main App)

> **स्थिति:** अंतिम पूर्व-लॉन्च पैक (`docs/m-final-audit`)। केवल **डिफ़ॉल्ट रूप से चालू (shipped & non-flagged)** सुविधाएँ मुख्य विवरण में हैं।  
> सभी **`20` Remote Config फ़्लैग डिफ़ॉल्ट `false`** हैं और उन्हें नीचे अलग "जल्द आ रहा / Flagged" अनुभाग में रखा गया है।  
> जहाँ कानूनी, कर, या Play Console नीतिगत पुष्टि आवश्यक है, वहाँ **`[OWNER TO CONFIRM - CA/वकील]`** चिह्नित है।

---

## 1. ऐप पहचान (Store Listing Metadata)

| फ़ील्ड | मान |
|---|---|
| **App Name (<= 30 अक्षर)** | `School Report Card` |
| **Package / Application ID** | `com.vivek.schoolreportcard` |
| **Category** | Education |
| **Target Audience** | **`18+` (स्कूल स्वामी, प्रिंसिपल, कार्यालय स्टाफ़, शिक्षक)** — बच्चों के लिए लक्षित नहीं `[OWNER TO CONFIRM - CA/वकील]` |
| **Contains Ads** | **हाँ** — केवल `FREE` प्लान वाले संगठनों पर (इंस्टॉल के 24 घंटे बाद)। Paid / Trial / Grace संगठनों पर 0 विज्ञापन। |
| **In-App Purchases** | **हाँ** — वैकल्पिक Google Play Billing स्कूल प्लान। (`[OWNER TO CONFIRM - CA/वकील]` ट्रांसपोर्ट वाहन स्लॉट व GST/रद्द नीति शर्तें) |

---

## 2. संक्षिप्त विवरण (Short Description <= 80 अक्षर)

- **English (78 chars):**
  `Manage school attendance, marks, fees & printable A4 report cards — offline.`
- **हिन्दी (77 अक्षर):**
  `स्कूल हाज़िरी, अंक, फीस और प्रिंट रिपोर्ट कार्ड बनाएं — बिना इंटरनेट भी चले।`

---

## 3. मुख्य विवरण (Full Description — केवल Shipped & Default-ON फ़ीचर)

### English
**School Report Card** is a universal, offline-capable school operations workspace built for principals, school owners, office administrators, and teachers:

- **Multi-School & Role-Based Access:** Manage multiple schools under one organisation with `OWNER`, `OFFICE_OPERATOR`, `TEACHER`, and custom saved roles, per-school access, invite codes, and approval queues.
- **Marks Entry, Exam Register & A4 Report Cards:** Fast Class Grid & One-Student offline marks entry, co-scholastic grades, serial-numbered official Marksheet Register, Result Analysis, and high-DPI A4 Report Cards / Unit Test slips in English and Hindi.
- **Student Roster, Attendance & Timetables:** CSV/XLSX bulk import, daily student & staff attendance registers, monthly register PDFs, teacher leave & daily substitution slips, and Master/Teacher/Class timetable PDFs.
- **Fees, Receipts, Cash Book & Staff Salary:** Class-wise fee structures, sequential offline fee receipts, concession/dues ledger, daily Cash Book, staff salary & advance tracking, and reconciliation reports.
- **Daily School Tools:** Enquiries, Transfer/Bonafide Certificates, Exam Seating/Duties, Stock, Library books & loans, Curriculum pace tracker, Class Diary, Gate Pass & Visitor register, and digital signatures.
- **Privacy & Control:** In-app Privacy & DPDP Hub, optional biometric/screen lock, screenshot protection toggle, ZIP/CSV/JSON manual backups, and full in-app account/organisation deletion.

### हिन्दी
**School Report Card** स्कूल प्रिंसिपल, संचालक, कार्यालय स्टाफ़ और शिक्षकों के लिए बना सार्वभौमिक व ऑफ़लाइन-सक्षम स्कूल प्रबंधन ऐप है:

- **बहु-स्कूल और भूमिका-आधारित पहुँच:** एक संगठन के भीतर अनेक स्कूल, `OWNER`, `OFFICE_OPERATOR`, `TEACHER` तथा कस्टम भूमिकाएँ, स्कूल-वार अनुमतियाँ व आमंत्रण कोड।
- **अंक प्रविष्टि, मार्कशीट रजिस्टर व A4 रिपोर्ट कार्ड:** कक्षा-ग्रिड व एक-छात्र मोड, सह-शैक्षिक ग्रेड, क्रमिक सीरियल वाला मार्कशीट रजिस्टर, परिणाम विश्लेषण, और हिंदी-अंग्रेज़ी में स्पष्ट A4 रिपोर्ट कार्ड PDF।
- **छात्र सूची, उपस्थिति व समय-सारिणी:** बल्क CSV/XLSX आयात, दैनिक छात्र व शिक्षक उपस्थिति, मासिक रजिस्टर PDF, छुट्टी व प्रतिस्थापन पर्ची, और समय-सारिणी PDF।
- **फ़ीस, रोकड़ बही व वेतन:** कक्षावार शुल्क नियम, रसीदें, छूट व बकाया खाता, दैनिक रोकड़ बही, स्टाफ़ वेतन व एडवांस, तथा D4-A मिलान रिपोर्ट।
- **अन्य दैनिक मॉड्यूल व डेटा नियंत्रण:** पूछताछ, प्रमाण-पत्र, परीक्षा ड्यूटी/सीटिंग, स्टॉक, पुस्तकालय, पाठ्यक्रम, कक्षा डायरी, गेट पास, आगंतुक रजिस्टर, बायोमेट्रिक ऐप लॉक, ZIP/CSV बैकअप और इन-ऐप खाता/संगठन विलोपन।

---

## 4. "जल्द आ रहा / Default OFF" (Remote Config Flagged फ़ीचर — Play दावों में अभी न लिखें)

| समूह | Remote Config Flags (सभी Default `false`) | सलाह |
|---|---|---|
| **D6 Promotion Continuity & Alias** | `promotion_continuity_v2_enabled`, `promotion_carry_parent_links_enabled`, `promotion_carry_aux_enabled`, `promotion_invite_slips_enabled`, `org_alias_code_enabled`, `parent_adoption_hub_enabled` | Rules (`D6-1c`, `ORG-CODE-2`) deploy व pilot जांच तक Store दावों में **न लिखें** |
| **M30 Launch Extensions** | `upi_slip_qr_enabled` (केवल info QR), `live_class_links_enabled` (`https://`), `houses_clubs_enabled` | Flag ON कर वास्तविक फ़ोन QA के बाद जोड़ें |
| **D3-B Scale Bounds** | `firestore_bounded_v2_enabled` | आंतरिक प्रदर्शन स्विच — User-facing दावा नहीं |
| **D5-B Academic Depth** | `academic_grading_v2_enabled`, `exam_publish_lock_enabled`, `result_fee_withhold_enabled` (`[OWNER TO CONFIRM]`), `marksheet_stale_badge_enabled`, `attendance_absentee_alerts_enabled`, `master_timetable_clash_enabled` | Owner पुष्टि व QA के बाद चालू करें |
| **Vision UX Extensions** | `regional_languages_enabled` (13 भारतीय भाषाएँ, `en` डिफ़ॉल्ट), `beginner_guide_v2_enabled` | Settings भाषा QA के बाद चालू करें |
| **Hardening Suite** | `android_suite_hardening_v1_enabled` | WebP/search-debounce/timeout/p95 आंतरिक स्विच — User-facing दावा नहीं |
| **App Check** | `app_check_enabled` | तीनों ऐप्स Play Integrity रजिस्टर्ड होने के बाद monitor-only से शुरू |

---

## 5. Manifest Permissions व औचित्य (`app/src/main/AndroidManifest.xml` — ठीक `3`)

1. `android.permission.INTERNET` — Firebase Auth, Firestore क्लाउड सिंक और FREE संगठनों पर AdMob विज्ञापन लोड करने हेतु।
2. `android.permission.ACCESS_NETWORK_STATE` — नेटवर्क स्थिति जांचकर ऑफ़लाइन-मोड व ऑनलाइन होते ही सुरक्षित सिंक हेतु।
3. `com.google.android.gms.permission.AD_ID` — केवल `FREE` संगठनों (24 घंटे के बाद) पर Google Mobile Ads विज्ञापन प्रदर्शन हेतु।
- **कोई Camera, Location, Microphone, Contacts, SMS या Storage permission नहीं है** (फ़ोटो Android Photo Picker व PDF/CSV `FileProvider` से साझा होते हैं)।

---

## 6. Google Play Data Safety उत्तर (कोड से सत्यापित: `DATA_INVENTORY_MAIN.md`)

| डेटा प्रकार | संग्रह? | साझा? | कारण / कोड आधार |
|---|---|---|---|
| **Location** | नहीं | नहीं | Manifest में कोई location permission नहीं |
| **Personal info (नाम, ईमेल, फ़ोन, छात्र/स्टाफ़ विवरण)** | हाँ | नहीं | Staff Firebase Auth लॉगिन; छात्र/अभिभावक रिकॉर्ड स्कूल प्रशासन द्वारा दर्ज (`[OWNER TO CONFIRM - CA/वकील]` DPDP छात्र डेटा भूमिका) |
| **Financial info (फीस, रसीदें, कैश बुक, वेतन, Play सब्सक्रिप्शन)** | हाँ | नहीं | स्कूल फीस/कैशबुक/वेतन कार्यस्थान; कार्ड/UPI पिन/बैंक लॉगिन ऐप में स्टोर नहीं (Play Billing Google द्वारा संसाधित) |
| **Photos & videos** | हाँ (वैकल्पिक) | नहीं | Photo Picker द्वारा छात्र/स्टाफ़ छोटा थंबनेल (`teacherPhotoBase64` / student photo) |
| **Files & docs** | हाँ (वैकल्पिक) | नहीं | यूज़र-निर्मित PDF/CSV/JSON निर्यात व दस्तावेज़ चेकलिस्ट |
| **App activity & Crash diagnostics** | हाँ | नहीं | Audit logs, Firebase Crashlytics (Settings में बंद करने का टॉगल; `CrashLogScrubber` + 8 गैर-PII कुंजियाँ), zero Firebase Analytics |
| **Device / Advertising ID (`AD_ID`)** | हाँ (`FREE` orgs) | नहीं | AdMob & UMP consent (`FREE` प्लान पर 24h बाद; paid पर बंद) `[OWNER TO CONFIRM - CA/वकील]` |
| **Encryption in transit** | हाँ | — | HTTPS/TLS, `android:usesCleartextTraffic="false"` |
| **Data / Account deletion** | हाँ | — | इन-ऐप `Settings -> Delete Account` (`deleteOwnAccount`) + hosted Web deletion URL (`[OWNER TO CONFIRM - CA/वकील]`) |

---

## 7. Content Rating व AdMob / UMP घोषणाएँ

- **Content Rating प्रश्नावली:** Category: Reference / Educational / Productivity utility (नॉट-ए-गेम); Violence / Sexual / Gambling / Substance / Profanity: **No**; User-to-user public chat / UGC feed: **No** (अध्यापक-प्रशासन टूल, कोई खुला सोशल फ़ीड नहीं); Digital purchases: **Yes** (Play Billing); Shares location: **No**। `[OWNER TO CONFIRM - CA/वकील]`
- **AdMob / UMP:** `DELAY_APP_MEASUREMENT_INIT = true`; UMP consent फ़ॉर्म + Settings → Privacy Choices; child-directed targeting **false**, Max Ad Content Rating = General। Paid / Trial / Grace संगठनों को कोई विज्ञापन नहीं।

---

## 8. Closed Testing (12 Testers × 14 दिन, व्यक्तिगत Play खाता) व Hosted URLs

- [ ] कम-से-कम **12–20 opt-in परीक्षक** लगातार **14 दिनों** तक Closed Testing ट्रैक पर सक्रिय रखें (व्यक्तिगत Play Console आवश्यकता)। `[OWNER TO CONFIRM - CA/वकील]`
- [ ] डेमो स्कूल/लॉगिन क्रेडेंशियल केवल Play Console **App Access** अनुभाग में भरें (Git में कोई असली स्कूल कोड या पासवर्ड न डालें)।
- [ ] **Hosted HTTPS URLs (`LegalConfig.kt` + Play Console दोनों में भरें — `[OWNER TO CONFIRM - CA/वकील]`):**
  - Privacy Policy URL: ``
  - Account Deletion URL: ``
  - Support URL: ``
  - Official Support / Grievance Email: `` *(वर्तमान कोड में `LegalConfig.kt:11` पर `vivekvishawkarma10@gmail.com` placeholder है)*।
