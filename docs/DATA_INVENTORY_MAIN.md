# Data Inventory & Deletion Map — Main App (`com.vivek.schoolreportcard`)

> यह दस्तावेज़ वास्तविक कोड (`OrgCloudRepository.kt`, `OrgLifecycleAndTeardownRepository.kt`, `PrivacyDpdpRepository.kt`, `CloudModels.kt`, `CrashReporter.kt`, `firestore.rules`) पर आधारित है।
> **जहाँ कानूनी/नीतिगत पुष्टि ज़रूरी है, वहाँ `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]` चिह्नित किया गया है।**

## 1. सारांश और नाबालिग़ों (Minors) के डेटा पर स्थिति
- **ऐप का उपयोगकर्ता:** केवल स्कूल स्वामी, प्रिंसिपल, कार्यालय स्टाफ़ और शिक्षक (`18+`) — **छात्र स्वयं इस ऐप में लॉगिन या खाता नहीं बनाते।**
- **कोड में सत्यापित तथ्य:**
  - केवल Google Sign-In / Email Auth के माध्यम से स्टाफ़ लॉगिन है; छात्र लॉगिन का कोई कोड पथ नहीं है।
  - `AdMob` में `child-directed` व्यवहार **नहीं** है और ऐप स्कूल स्टाफ़ (कार्यस्थल) टूल है (`docs/PLAY_STORE_LISTING.md` के अनुसार target audience `18 and over`)।
  - नाबालिग़ छात्रों का डेटा (नाम, कक्षा, पिता/माता का नाम, उपस्थिति, अंक, फीस आदि) **स्कूल द्वारा** दर्ज व नियंत्रित किया जाता है (स्कूल डेटा फ़िड्यूशरी/नियंत्रक, ऐप प्रोसेसर/टूल)।
- **कानूनी पुष्टि बाकी:** DPDP Act 2023 के तहत माता-पिता/अभिभावक की सत्यापित सहमति, गोपनीयता सूचना की भाषा और Play Families / Target Audience घोषणा `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`।

## 2. प्रमुख Firestore Collections (Main ऐप पढ़ता / लिखता है)

*(सभी विद्यालय-डेटा `organisations/{orgId}/...` के भीतर tenant-isolated हैं।)*

| क्षेत्र | Collections (`firestore.rules` / `OrgCloudRepository.kt`) | मुख्य डेटा / PII प्रकार | कौन देख सकता है (rules के अनुसार) | कहाँ रखा/रिटेंशन |
|---|---|---|---|---|
| **उपयोगकर्ता व लॉगिन** | `users/{uid}`, `orgCodes/{code}` | नाम, ईमेल, सदस्यता संदर्भ (`memberships`, `pendingRequests`), org कोड मैपिंग | `users/{uid}`: केवल स्वयं यूज़र; `orgCodes/{code}`: `get` (signed-in + वैध कोड प्रारूप), `list: false` | खाता हटाने तक (`deleteOwnAccount`) |
| **संगठन व स्टाफ़** | `organisations/{O}`, `members`, `joinRequests`, `inviteCodes`, `savedRoles`, `deletedUsers`, `auditLog` | स्कूल नाम, संपर्क मोबाइल/ईमेल, स्टाफ़ नाम, ईमेल, मोबाइल, फ़ोटो (`teacherPhotoBase64`), भूमिका/अनुमतियाँ | केवल उसी org के सक्रिय सदस्य / `OWNER` (अतिरिक्त संवेदनशील कार्य केवल Owner) | org मिटाने या सदस्य हटाने तक |
| **स्कूल व छात्र अकादमिक** | `schools/{S}` तथा उप-संग्रह `students`, `marks`, `markEditLogs`, `coScholastic`, `termInfo`; एवं `studentInfo`, `studentDocuments`, `documentTypes`, `schoolClassOrders`, `sessionTransitions`, `promotionRecords`, `bulkImportLogs`, `backupExportLogs` | छात्र का नाम, पिता/माता का नाम, मोबाइल, पता, जन्मतिथि, प्रवेश संख्या, अंक, ग्रेड, सह-शैक्षिक टिप्पणी, दस्तावेज़ मेटाडेटा | सक्रिय org सदस्य, `allowedSchoolIds` और अनुमति (`students`, `marks`, `reports` आदि) के अनुसार | org मिटाने तक; वैकल्पिक `retentionSettings` केवल फ्लैग/चेतावनी आधारित (डिफ़ॉल्ट बंद) |
| **उपस्थिति व समय-सारिणी** | `studentAttendance`, `studentAttendanceEditLogs`, `teacherAttendance`, `teacherScopes`, `schoolCalendars`, `teachers`, `periodStructures`, `classAssignments`, `subjectRules`, `timetableCells`, `timetableLayouts`, `teacherLeaves`, `substitutions`, `timetableUndoSnapshots` | दैनिक छात्र/शिक्षक उपस्थिति, छुट्टी कारण, कक्षा/विषय कार्यभार | रोल व अनुमति के अनुसार (`attendance`, `teachers`, `timetable`) | org मिटाने तक |
| **फ़ीस, रोकड़ बही व वेतन (Financial)** | `feeStructures`, `feePolicy`, `studentFeeOverrides`, `feeReceipts`, `feeMessageSentLogs`, `schoolNotices`, `feeAuditLogs`, `schoolCertificates`, `cashBookSettings`, `cashBookEntries`, `cashBookDayClosings`, `cashBookAuditLogs`, `salaryRuleConfigs`, `staffSalaryProfiles`, `salaryMonthlyRecords`, `staffSalaryAdvances`, `salaryMonthLocks`, `salaryAuditLogs` | रसीद राशि, भुगतान माध्यम, बकाया/छूट, वेतन रिकॉर्ड (व्यक्तिगत स्टाफ़ वेतन, एडवांस), रोकड़ बही वाउचर | `fees`, `cashBook`, `salary` अनुमतियों व Owner नियंत्रण के अनुसार *(लेखा रिकॉर्ड पर वैधानिक प्रतिधारण नियम लागू हो सकते हैं — `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`)* | org मिटाने तक |
| **परीक्षा, स्टॉक, पुस्तकालय, पाठ्यक्रम, पूछताछ व गेट** | `enquirySettings`, `admissionEnquiries`, `examSchedules`, `examRooms`, `examSeatings`, `examInvigilatorDuties`, `stockTransactions`, `stockCategories`, `stockItems`, `stockSuppliers`, `stockSettings`, `stockTransfers`, `curriculumPlans`, `curriculumTemplates`, `curriculumSettings`, `libraryBooks`, `libraryLoans`, `librarySettings`, `classDiaryEntries`, `classDiaryHistory`, `schoolBirthdayConfigs`, `birthdayWishes`, `studentRemarks`, `studentRemarkCategories`, `parentMeetings`, `studentAuthorizedPickups`, `gatePasses`, `visitorEntries`, `schoolSignatures`, `schoolSignaturePrintConfigs`, `marksheetRegisters`, `marksheetCounters` | पूछताछ संपर्क, जन्मदिन, टिप्पणी, अधिकृत पिकअप व्यक्ति, गेट पास आगंतुक नाम/फ़ोन, हस्ताक्षर छवि (base64), लाइब्रेरी लोन | संबंधित मॉड्यूल अनुमति के अनुसार | org मिटाने तक |
| **गोपनीयता (DPDP Hub)** | `privacyProfile`, `retentionSettings`, `consentRecords`, `dataRequests`, `incidentLog` | गोपनीयता संपर्क, सहमति स्थिति, डेटा अनुरोध लॉग, घटना लॉग (`PrivacyDpdpRepository.kt`) | केवल Owner / अधिकृत स्टाफ़ | org मिटाने तक (`childSummaries` में कभी नहीं लिखा जाता) |
| **Parent व Transport साथी सारांश** | `childSummaries`, `parentLinkCodes`, `busSummaries`, `busViewers`, `busRoutes`, `busLive`, `childBusStatus`, `busTrips`, `driverLinkCodes`, `transportRoutes`, `transportVehicleDocuments`, `transportSettings`, `transportPlan`, `transportPlanRequests` | अभिभावक-लिंक सारांश, ड्राइवर लिंक कोड, वाहन/रूट जानकारी, बस लाइव स्थिति | `childSummaries`: केवल लिंक किया गया अभिभावक (`parentUid`); `busViewers`/`busLive`: केवल संबंधित यात्री/स्टाफ़/ड्राइवर | org मिटाने तक; `promotion_*` सफाई के दौरान पुराने viewer हटते हैं |
| **सदस्यता / प्लान** | `organisations/{O}/subscription/current` | प्लान नाम, समाप्ति समय, `purchaseTokenHash` (कच्चा टोकन नहीं) | Owner/सदस्य पढ़ें; लेखन केवल सर्वर/Cloud Function द्वारा | org मिटाने तक |

## 3. डिवाइस पर स्थानीय स्टोरेज (Local Only)
- **SharedPreferences (`OfflinePrefsStore`, `AppearancePrefsStore`):** थीम, भाषा (`hi`/`en`), ऐप लॉक चालू/बंद, क्रैश रिपोर्टिंग टॉगल, स्क्रीनशॉट सुरक्षा टॉगल, विज्ञापन ग्रेस/समुचित फ़्लैग। *(कोई छात्र सूची नहीं।)*
- **Room DB (`AppDatabase`):** ऑफ़लाइन स्कूल/रिपोर्ट कार्ड कैश (`SchoolEntity`, `StudentEntity`, `MarkEntity` आदि)।
- **App-private files:**
  - `last_crash_stacktrace.txt` (`StartupSafetyManager` — PII स्क्रब्ड)
  - `debug_last_crash.txt` (केवल debug बिल्ड में `DebugCrashStore` — PII/स्कूल कोड स्क्रब्ड; **release में मौजूद नहीं**)
- **पीडीएफ/CSV निर्यात:** केवल उपयोगकर्ता के हाथ से शेयर या प्रिंट करने पर Android `FileProvider` से बाहर जाता है।

## 4. तृतीय-पक्ष SDK डेटा संग्रह
| SDK | किस उद्देश्य से | मुख्य बिंदु |
|---|---|---|
| **Firebase Auth & Firestore** | लॉगिन व स्कूल क्लाउड डेटा सिंक | Google/Email UID, ईमेल, एप्लिकेशन डेटा |
| **Firebase Crashlytics** | क्रैश डायग्नोस्टिक्स | release में डिफ़ॉल्ट ON (Settings में टॉगल उपलब्ध), debug में OFF; `CrashLogScrubber` से ईमेल/फ़ोन/आधार/PAN/doc ID साफ़; केवल `AllowedCrashKey` (8 गैर-PII कुंजियाँ: `appVersion`, `buildType`, `screen`, `language`, `theme`, `planId`, `lockEnabled`, `role`) |
| **Google Mobile Ads (AdMob) & UMP** | केवल FREE संगठनों पर विज्ञापन | `AD_ID`, डिवाइस/विज्ञापन मेटाडेटा, UMP सहमति स्थिति *(Play Data Safety फॉर्म में अनिवार्य घोषणा `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`)* |
| **Google Play Billing** | वैकल्पिक सदस्यता खरीद | खरीद टोकन और प्लान स्थिति Play द्वारा संसाधित |

## 5. हटाने की प्रक्रिया (`deleteOrganisation` व `deleteOwnAccount`) और क्या बचता है

`OrgLifecycleAndTeardownRepository.kt` की वास्तविक जांच से:

1. **`deleteOrganisation` (Owner):**
   - चरण 1: `orgCodes/{code}`, यदि हो तो `orgCodes/{aliasCode}`, और `organisations/{orgId}` डॉक्यूमेंट एक ही batch में हटाता है।
   - चरण 2: सभी `schools/{schoolId}` के `5` उप-संग्रह (`students`, `marks`, `markEditLogs`, `coScholastic`, `termInfo`) और फिर स्कूल डॉक्यूमेंट।
   - चरण 3: `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS` में सूचीबद्ध सभी **`94`** उप-संग्रह (fees, cashBook, salary, attendance, timetable, privacyProfile, consentRecords, childSummaries, busSummaries, parentLinkCodes, driverLinkCodes, subscription आदि) 200-doc chunks में हटाता है।
   - चरण 4: अन्य सभी `members/{uid}` डॉक्यूमेंट हटाता है।
   - चरण 5: Owner का `members/{ownerUid}` हटाता है और Owner के `users/{ownerUid}.memberships` से org निकालता है।
   - **जो बचता है / सीमाएँ (अवगत रहें):**
     - अन्य स्टाफ़ सदस्यों के अपने `users/{staffUid}.memberships` में पुरानी org प्रविष्टि clients द्वारा नहीं मिटाई जा सकती (rules अनुमति नहीं देते; वे अगली `syncUserMembershipsAndPendingStatus` पर साफ़ होती हैं या दिखने पर stale हटती हैं)।
     - डिवाइस पर स्थानीय Room कैश या पहले से शेयर किए गए PDF/CSV उपयोगकर्ता को स्वयं हटाने होंगे।
     - यदि क्लाइंट बीच में ऑफ़लाइन हो जाए या ऐप बंद हो जाए, तो अधूरे subcollections सर्वर-साइड से अपने-आप नहीं मिटते (पुनः प्रयास या Admin SDK स्क्रिप्ट चाहिए)।
     - **Firebase backups / Crashlytics इतिहास** की सर्वर प्रतिधारण अवधि `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`।

2. **`deleteOwnAccount`:**
   - यदि यूज़र किसी org का Owner है और `deleteOwnedOrgsConfirmed = true` है, तो पहले ऊपर के `deleteOrganisation` से वे orgs मिटते हैं।
   - जिन orgs में यूज़र केवल सदस्य था: `deletedUsers/{uid}` मार्कर लिखता है, `auditLog` में नाम रहित `ACCOUNT_DELETED` (`DELETED_USER_LABEL`) लिखता है, और `members/{uid}` व `teacherScopes/{uid}` हटाता है।
   - `joinRequests/{uid}` हटाने की कोशिश करता है, `users/{uid}` हटाता है, और अंत में `user.delete()` से Firebase Auth खाता हटाता है।
   - **जो बचता है:** स्कूल के ऐतिहासिक रिकॉर्ड (जैसे यूज़र द्वारा बनाए गए अंक/रसीदें/audit logs) स्कूल के पास बने रहते हैं (नाम अनाम लेबल से बदला जा सकता है पर ऐतिहासिक लेखा प्रविष्टियों में पुराना `actorName` या `updatedByName` बना रह सकता है) `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`।

## 6. Play Console Data Safety चेकलिस्ट (मुख्य बिंदु)
- डेटा ट्रांसफ़र एन्क्रिप्टेड? **हाँ** (HTTPS/TLS, `usesCleartextTraffic="false"`)।
- उपयोगकर्ता खाता और डेटा डिलीशन विकल्प? **हाँ** (इन-ऐप `deleteOwnAccount` + वेब पेज `legal-site/account-deletion.html` — अंतिम लाइव HTTPS URL `LegalConfig.kt` में सत्यापित करें `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`)।
- विज्ञापनों के लिए `AD_ID` और डायग्नोस्टिक्स/क्रैश लॉग्स? **हाँ** — सटीक Play Data Safety उत्तर भरने से पहले अपने वकील/CA व Play Console गाइड से मिलाएँ `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]`।
