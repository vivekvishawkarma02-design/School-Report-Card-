# Firestore Cost & Scale Hardening — Task D3-B

> **Database Edition:** **Firestore Enterprise Edition** (`firestore.indexes.json` अपरिवर्तित, कोई composite index नहीं)।
> **Kill-Switch Flag:** `firestore_bounded_v2_enabled` (Remote Config डिफ़ॉल्ट **`false`**, `FirestoreScaleFlags.kt` में)।
> **नोट (अनुमान बनाम वास्तविक बिल):** इस दस्तावेज़ में सभी "पहले बनाम बाद" आँकड़े क्वेरी डिज़ाइन (`limit(N)` / तिथि-सीमा / सत्र फ़िल्टर) के आधार पर **डिज़ाइन-स्तरीय अधिकतम दस्तावेज़ सीमाएँ** हैं — बिना लाइव प्रोडक्शन ट्रैफ़िक और Cloud Monitoring कंसोल के **वास्तविक Firestore बिल ($) स्थानीय रूप से मापा नहीं जा सकता**।

---

## 1. D3-B परिवर्तित Listeners, Pagination व संपीड़न तालिका

| Collection / मॉड्यूल | फ़ाइल | पहले (Flag OFF / Legacy) | बाद (जब `firestore_bounded_v2_enabled = true`) | एकल-फ़ील्ड शर्त / सूचकांक | On-Demand पुराने डेटा लोड | जोखिम और सुरक्षा | Flag |
|---|---|---|---|---|---|---|---|
| `schools/{S}/students` | `StudentsAndMarksCloudRepository.kt`, `SchoolsCloudRepository.kt`, `SchoolViewModelObservers.kt` | सभी वर्षों के सभी छात्र एक साथ (`observeSchoolCollection`, `queryKey="ALL"`) | सक्रिय सत्र तक सीमित (`whereEqualTo("session", activeSession)`, `queryKey="session_<S>"`); सत्र बदलते ही `flatMapLatest` व `SharedCollectionListeners` पुराना listener हटा देते हैं | `session == activeSession` (single-field, 0 composite index) | `fetchStudentsForSession(...)` एवं Promotion/Backup ZIP सीधे `.get()` उपयोग करते हैं | बहुत कम: सक्रिय UI केवल वर्तमान सत्र के छात्र दिखाता है; Backup/Promotion पूर्ण डेटा पढ़ते हैं | `firestore_bounded_v2_enabled` |
| `classDiaryEntries` | `DiaryAndBirthdaysRepository.kt`, `SharedCollectionListeners.kt` | संपूर्ण बहु-वर्षीय संग्रह (`snapshots()`) | रोलिंग **60 दिन** (`dateIso >= rollingDaysAgoIso(60)`, `queryKey="since_60d_<cutoff>"`) | `dateIso >= cutoff` (single-field, 0 composite index) | `fetchOlderDiaryEntriesBefore(beforeDateIso, limit=50)` एकल `.get()` पृष्ठ | कम: दैनिक/साप्ताहिक डायरी वर्तमान माह-सप्ताह पर केंद्रित रहती है; इतिहास पृष्ठांकन से उपलब्ध | `firestore_bounded_v2_enabled` |
| `admissionEnquiries` | `CertificatesCashBookEnquiryRepository.kt` | संपूर्ण org पूछताछ सूची (`snapshots()`) | नवीनतम **`250`** प्रविष्टियाँ (`orderBy("enquiryDateIso", DESC).limit(250)`) | `enquiryDateIso DESC` + `limit(250)` (single-field) | `fetchNextAdmissionEnquiriesPage(limit=100)` (`startAfter` cursor) | कम: बड़ी संस्थाओं में पुरानी बंद पूछताछ पृष्ठांकित होकर आती है | `firestore_bounded_v2_enabled` |
| `teacherLeaves` *(shared)* | `LeavesAndSubstitutionsRepository.kt`, `ExamsStockTransportRepository.kt`, `SalaryRepository.kt` | 3 अलग/पूर्ण संग्रह listeners (`ALL`) | साझा **`400 दिन`** विंडो (`startDate >= rollingDaysAgoIso(400)`, `queryKey="since_400d_<cutoff>"`) | `startDate >= cutoff` (single-field) | 400 दिन पूर्ण वर्तमान व गत सत्र के अवकाश/वेतन कोटा आवृत करता है | कम: 1 shared listener तीनों रिपॉजिटरी को समान डेटा देता है | `firestore_bounded_v2_enabled` |
| `substitutions` | `LeavesAndSubstitutionsRepository.kt` | संपूर्ण org प्रतिस्थापन इतिहास (`ALL`) | रोलिंग **90 दिन** (`date >= rollingDaysAgoIso(90)`, `queryKey="since_90d_<cutoff>"`) | `date >= cutoff` (single-field) | दैनिक प्रतिस्थापन और हालिया सारांश 90 दिन के भीतर पूरे रहते हैं | कम: साप्ताहिक `timetableCells` अप्रभावित | `firestore_bounded_v2_enabled` |
| `salaryMonthlyRecords` *(org admin view)* | `SalaryRepository.kt` | सभी वर्षों की मासिक पर्चियाँ (`snapshots()`) | रोलिंग **18 माह** (`yearMonth >= rollingMonthsAgoYearMonth(18)`, `queryKey="since_18m_<ym>"`) | `yearMonth >= cutoffYm` (single-field) | `fetchOlderSalaryRecordsBefore(beforeYearMonth)` एकल `.get()` पृष्ठ | कम: चालू व पिछला वित्तीय वर्ष पूरा लाइव रहता है; `ownSlipsFlow` स्व-फ़िल्टर अपरिवर्तित | `firestore_bounded_v2_enabled` |
| `libraryBooks`, `libraryLoans` | `LibraryRepository.kt` | केवल on-demand `.get()` (`fetchBooksForSchool` / `fetchLoansForSchool`) | 0 स्थायी listeners कायम; नई bounded पृष्ठांकन विधियाँ `fetchBooksPageForSchool(limit=100)` व `fetchLoansPageForSchool(limit=100)` जोड़ी गईं | `schoolId` / `issueDateIso DESC` + cursor | पूर्ण `fetchBooksForSchool` / `fetchLoansForSchool` Backup ZIP हेतु अपरिवर्तित | न्यूनतम: शून्य पृष्ठभूमि लागत | ऑन-डिमांड API (flag-सुरक्षित) |
| छात्र व स्टाफ़ प्रोफ़ाइल फ़ोटो (`photoBase64`) | `ImageUtils.kt`, `StudentAddEditFormDialog.kt`, `TeacherDetailEditDialog.kt`, `TeacherProfileOnboardingScreen.kt` | अधिकतम **145 KB** (`MAX_CLOUD_IMAGE_BYTES`), 512px | नए अपलोड **<= 40 KB** (`40,960 B`, 256px max आयाम, क्रमिक JPEG गुणवत्ता संपीड़न) | — (क्लाइंट संपीड़न) | पुराने संग्रहीत फ़ोटो व स्कूल लोगो (145 KB) **नहीं बदले गए** | कम: केवल नए/संपादित छात्र-शिक्षक फ़ोटो का दस्तावेज़ आकार 3.6× तक घटता है | `firestore_bounded_v2_enabled` |

---

## 2. जो जानबूझकर अनबाउंड (Unbounded) / अपरिवर्तित छोड़े गए — और क्यों

1. **`schools/{S}/marks`:**
   - **`firestore.rules` (line 908 `A7`)** `marks` दस्तावेज़ में केवल 9–11 निर्धारित फ़ील्ड (`studentId`, `schoolId`, `className`, `subjectName`, `componentKey`, `rawValue`, `updatedByUid`, `updatedByName`, `clientEditedAtMs`, `createdAt`, `updatedAt`) की अनुमति देती है — **`session` फ़ील्ड मौजूद नहीं है**।
   - बिना अलग rules अपडेट और पुराने `marks` बैकफ़िल माइग्रेशन के `.whereEqualTo("session", ...)` लगाने पर **सभी अंक शून्य (empty) लौटते**। इसलिए बिना rules बदले इसे अनबाउंड छोड़ा गया है (`markEditLogs` D3-A में पहले से `limit(50)` है)।
2. **`feeReceipts`:**
   - विद्यार्थी के **कुल बकाया (`buildDuesList`), बकायादार रिपोर्ट, रसीद इतिहास, व दैनिक रोकड़ बही संग्रह** संपूर्ण रसीद सेट पर निर्भर करते हैं। बिना सर्वर-साइड रनिंग एग्रीगेट के live listener पर `limit(N)` या अवधि कटौती लगाने से बकाया व आय के **योग ग़लत हो जाएँगे**।
3. **`cashBookEntries`:**
   - `CashBookEngine.resolveOpeningCashBalance` उन सभी पूर्व तिथियों से प्रारंभिक रोकड़ शेष जोड़ता है जहाँ दैनिक closing सेव नहीं हुआ। कटौती करने पर रोकड़ बही शेष टूट सकता है; अतः अपरिवर्तित।
4. **D3-A द्वारा पहले से संरक्षित संग्रह (अपवाद अपरिवर्तित):**
   - `deletedUsers` (DPDP मास्किंग संपूर्ण UID सेट)
   - `cashBookAuditLogs` Transport-only शाखा (Composite index न बनाने हेतु single-field `sourceModule == "TRANSPORT"`)
   - `stockTransactions` (वर्तमान स्टॉक बैलेंस गणना हेतु पूर्ण आवश्यक)
   - `visitorEntries` व `gatePasses` (दैनिक खुले चेकआउट व लंबित गेट पास सुरक्षा)
   - `birthdayWishes` (वार्षिक एकल शुभकामना अद्वितीयता जाँच)
5. **Room ऑफ़लाइन-फ़र्स्ट (v7), Sign-Out Wipe व Org Switch साफ़-सफ़ाई:**
   - पूर्णतः अपरिवर्तित (`AppDatabase` v7 व `OfflinePrefsStore` सुरक्षित)।
