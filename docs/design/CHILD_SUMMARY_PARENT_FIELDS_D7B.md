# D7b Design Doc: `childSummaries` Parent-Facing Fields Expansion

> **स्थिति:** केवल डिज़ाइन दस्तावेज़ (design only)। इस चरण में `firestore.rules`, `ChildSummaryEngine.kt`, किसी भी अन्य `.kt` फ़ाइल, या `tests/rules-decisions.snapshot.json` में **कोई बदलाव नहीं** किया गया है।
> **आधार snapshot:** `firestore.rules` = `135,151 B`, `totalFunctions = 350`, `organisations/{O} = 95/100`, `childSummaries/{I} = 12/100` (अलग match scope)।
> **नियम:** इस दस्तावेज़ में कोई runnable Firestore rules code block नहीं है — सभी rules प्रस्ताव केवल सादी भाषा (plain prose) में हैं।

---

## (a) प्रस्तावित फ़ील्ड विनिर्देश (Field Specifications)

सभी प्रस्तावित फ़ील्ड केवल **linked guardian** (`request.auth.uid in guardianUids`) और अधिकृत school staff के लिए पठनीय (readable) होंगे। कोई भी फ़ील्ड सार्वजनिक (public) नहीं होगा।

| # | प्रस्तावित फ़ील्ड / ब्लॉक | प्रस्तावित स्थान | Type | Max Size / Cap | स्रोत डेटा (Main App) | Reading Role |
|---|---|---|---|---|---|---|
| 1 | `admNo` | Top-level (या `childDetails`) | `String` | `≤ 32 chars` | `StudentEntity.admNo` (पहले से DB में मौजूद; अभी `ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS` में नहीं है) | Linked guardian + staff |
| 2 | `results[]` विस्तार: `coScholastic[]`, `remarks`, `promotedTo` | `results[]` (max 5 exams) के अंदर | `coScholastic`: list of `{area: String ≤ 32, grade: String ≤ 8}` (max 10); `remarks`: `String ≤ 200`; `promotedTo`: `String ≤ 40` | प्रति exam `~700 B`; कुल 5 exams `≤ 3,500 B` | Marksheet / Term result & remarks records | Linked guardian + staff |
| 3 | `fees.lastReceipts[].items[]` + `fees.upiId` | `fees` ब्लॉक के अंदर | `items[]`: list of `{head: String ≤ 32, amount: Number}` (max 8 प्रति receipt); `upiId`: `String ≤ 80` (optional) | `lastReceipts` (10 × `~450 B` = `~4,500 B`); `upiId` `≤ 100 B` | Fee receipt line-items + school payment settings (`upiId`) | Linked guardian + staff |
| 4 | `termAttendance` | नया top-level map (या `childDetails`) | `{sessionLabel: String ≤ 16, totalWorkingDays: Int, present: Int, absent: Int, leave: Int, percent: Int (0..100), terms: list ≤ 3}` | `~500 B` | Term-wise aggregated attendance records | Linked guardian + staff |
| 5 | `upcomingExams[]` | नया top-level list (या `childDetails`) | list of `{examName: String ≤ 60, subject: String ≤ 40, dateIso: String (10), startTime: String ≤ 5, durationMin: Int}` | max 20 entries (`~2,600 B`) | `ExamScheduleRecord.entries` (कोई room/seating/invigilator नहीं) | Linked guardian + staff |
| 6 | `recentGatePasses[]` | नया top-level list (या `childDetails`) | list of `{dateIso: String (10), timeHHmm: String (5), direction: "OUT"\|"IN", reasonCode: String ≤ 24, releasedToRelation: String ≤ 24}` | max 10 entries (`~1,400 B`) | Student gate-pass log (कोई staff phone, ID number या अन्य बच्चे का नाम नहीं) | Linked guardian + staff |
| 7 | `positiveRemarks[]` (`shareWithParent` opt-in) | नया top-level list (या `childDetails`) | list of `{dateIso: String (10), category: String ≤ 24, text: String ≤ 160}` | max 10 entries (`~2,200 B`) | Teacher remark/diary records जहाँ **`shareWithParent == true`** हो (default `false`) | Linked guardian + staff |

---

## (b) गोपनीयता समीक्षा (Privacy Review) और `OWNER TO CONFIRM` बिंदु

हर फ़ील्ड के लिए cross-child / cross-guardian leak जोखिम और शमन (mitigation):

1. **`admNo`:**
   - जोखिम: अन्य स्कूल/बच्चे के साथ मिलान या पहचान (identifier exposure)।
   - शमन: केवल linked guardian के child document में; लिंक-पर्चियों (`ParentInviteSlipItem`) और अनलिंक्ड views में कभी नहीं।
   - **`OWNER TO CONFIRM`:** क्या अभिभावक कार्ड पर `admNo` दिखाना ज़रूरी है या केवल receipt/marksheet view में?
2. **`results[]` (`coScholastic`, `remarks`, `promotedTo`):**
   - जोखिम: फ्री-टेक्स्ट `remarks` में किसी अन्य छात्र की तुलना, बीमारी या अनुशासनात्मक संवेदनशील जानकारी आ सकती है।
   - शमन: `ChildSummarySanitizer` द्वारा phone/email/length sanitization; `promotedTo` में केवल class/section label (कोई अगला `childKey` नहीं)।
   - **`OWNER TO CONFIRM`:** क्या `remarks` सीधे शिक्षक से दिखेगा या केवल Principal/Admin के publish करने के बाद?
3. **`fees.lastReceipts[].items[]` + `fees.upiId`:**
   - जोखिम: `upiId` और receipt breakdown वित्तीय जानकारी हैं; यदि `orgCodes` या सार्वजनिक डॉक्यूमेंट में गया तो fraud/phishing जोखिम।
   - शमन: `upiId` **कभी सार्वजनिक या `orgCodes`/`busSummaries` में नहीं** जाएगा; केवल linked guardian को दिखेगा। कोई बैंक खाता नंबर, IFSC, या पेमेंट गेटवे secret नहीं।
   - **`OWNER TO CONFIRM`:** क्या `upiId` पर भुगतान करने के बाद Parent ऐप में manual receipt entry चाहिए या केवल "जानकारी के लिए दिखाएँ" (read-only display)? क्या प्रत्येक स्कूल को `upiId` साझा करने की अनुमति **opt-in toggle** से बंद करने की सुविधा चाहिए?
4. **`termAttendance`:**
   - जोखिम: कम। केवल उसी बच्चे की संख्याएँ; कक्षा औसत या अन्य बच्चों की तुलना नहीं।
5. **`upcomingExams[]`:**
   - जोखिम: कम, बशर्ते केवल `examName`, `subject`, `dateIso`, `startTime`, `durationMin` आएँ।
   - शमन: **कोई room number, seating plan, paper setter, या invigilator का नाम/फ़ोन कभी नहीं** जाएगा (मौजूदा M17 `calendar` नीति के अनुरूप)।
6. **`recentGatePasses[]`:**
   - जोखिम: मध्यम-उच्च। यदि `releasedTo` में किसी रिश्तेदार का पूरा नाम/मोबाइल नंबर/आधार/ID लिख दिया गया तो व्यक्तिगत डेटा लीक होगा।
   - शमन: केवल relation code/label (जैसे `FATHER`, `MOTHER`, `GUARDIAN`), तारीख, समय, दिशा (`OUT`/`IN`), और छोटा reason code (`MEDICAL`, `FAMILY`, `EARLY_LEAVE`, `OTHER`) रखें — **कोई फोन नंबर, ID कार्ड या पूरा नाम नहीं**।
   - **`OWNER TO CONFIRM`:** क्या अभिभावक को gate pass पर pickup करने वाले व्यक्ति का नाम दिखना चाहिए या केवल संबंध (`FATHER`/`MOTHER`/`AUTHORIZED`)?
7. **`positiveRemarks[]` (`shareWithParent` opt-in):**
   - जोखिम: उच्च। डिफ़ॉल्ट रूप से किसी आंतरिक शिक्षक टिप्पणी को साझा करना DPDP/गोपनीयता के विरुद्ध है।
   - शमन: **सख्त opt-in (`shareWithParent == true` अनिवार्य)**, default `false`। केवल सकारात्मक/रचनात्मक श्रेणी; कोई आंतरिक शिकायत/स्टाफ नोट कभी नहीं।
   - **`OWNER TO CONFIRM`:** क्या शिक्षक बिना समीक्षा के `shareWithParent` चालू कर सकते हैं, और क्या negative/disciplinary नोट्स हमेशा Main-only रहेंगे?

---

## (c) Rules Expression Budget माप (Firestore Emulator — वास्तविक आँकड़े)

यह माप **अपरिवर्तित `firestore.rules` (`135,151 B`)** की अस्थायी `/tmp` कॉपी पर असली `cloud-firestore-emulator-v1.22.0.jar` में binary-search probe चलाकर ली गई है (`x8(...)` में संतुलित `a.rollNo != -k` clauses जोड़कर)।

### Calibration (1 probe clause की लागत)
- `LOCAL_A_NEQ` (`a.rollNo != -k`, स्थानीय `a` parameter — `x8` के समान): `maxPass = 142`, `firstFail = 143` → **`~7.04 expressions / clause`**।
- `RRD_NEQ` (`request.resource.data.rollNo != -k`): `maxPass = 111`, `firstFail = 112` → **`~9.01 expressions / clause`**।

### वर्तमान `childSummaries/{I}` का वास्तविक headroom (सीमा = 1,000 expressions)

| Scenario | Payload आकार | `maxPass` clauses | `firstFail` clauses | अनुमानित बचे हुए Expressions | अनुमानित उपयोग / 1,000 |
|---|---:|---:|---:|---:|---:|
| `CREATE_OWNER_FIXTURE` (`v1-rich-m17.json`) | `15,390 B` | `11` | `12` | **`~77`** | `~923` |
| `UPDATE_ACAD_FIXTURE` (Academic Manager, `v1-rich-m17.json`) | `15,390 B` | `3` | `4` | **`~21`** | `~979` |
| `CREATE_OWNER_NO_PROMO` (Full worst-case M17, no promo keys) | `~44 KB` | `6` | `7` | **`~42`** | `~958` |
| `UPDATE_OWNER_WORST_NO_PROMO` (Full worst-case M17) | `~44 KB` | `4` | `5` | **`~28`** | `~972` |
| `CREATE_ACAD_WORST_NO_PROMO` (Academic Manager, full M17) | `~44 KB` | `BASELINE_FAIL` | `0` | **`0 (सीमा पार)`** | `≥ 1,000` |
| `UPDATE_ACAD_NO_PROMO` (Academic Manager, full M17) | `~44 KB` | `BASELINE_FAIL` | `0` | **`0 (सीमा पार)`** | `≥ 1,000` |
| `CREATE_OWNER_WITH_PROMO_KEYS` (`promotedFromChildKey` + full M17) | `44,391 B` | `BASELINE_FAIL` | `0` | **`0 (सीमा पार)`** | `≥ 1,000` |

> **निष्कर्ष (CRITICAL):** `firestore.rules` के `childSummaries/{I}` नियम **पहले से ही 92%–100% expression सीमा पर** हैं।
> जबकि `childSummaries/{I}` का local function count केवल `12/100` है (इसलिए वह `organisations/{O}` के `95/100` से नहीं टकराता), **per-request 1,000-expression runtime ceiling** के कारण `x8(...)` में सभी 7 D7b फ़ील्ड समूह एक साथ जोड़ना **असंभव** है।

### प्रति फ़ील्ड समूह अनुमानित अतिरिक्त expression लागत

| समूह | यदि `childSummaries.x8` में जोड़ें (अनुमान) | क्या वर्तमान headroom (`~21–77`) में फिट होगा? |
|---|---:|---|
| A. `admNo` (1 string field + size cap) | `~18–25` | सीमांत / केवल Owner fixture पर; `ACAD` update टूटने का जोखिम |
| B. `results[]` विस्तार (`coScholastic`, `remarks`, `promotedTo`) | `~0` (यदि बिना गहरे rule check के) या `~60–90` (यदि strict validate करें) | **बिना rule check के सुरक्षित नहीं** (privacy/size जोखिम); strict validation नहीं समाएगा |
| C. `fees.upiId` + `lastReceipts[].items[]` | `~35–70` | **नहीं** (`UPDATE_ACAD_FIXTURE` व worst-case टूट जाएँगे) |
| D. `termAttendance` | `~35–50` | **नहीं** |
| E. `upcomingExams[]` | `~55–85` | **नहीं** |
| F. `recentGatePasses[]` | `~50–75` | **नहीं** |
| G. `positiveRemarks[]` | `~45–70` | **नहीं** |

### अनुशंसित समाधान (Phased Split Architecture)
सभी नए विस्तारित फ़ील्ड को `childSummaries/{I}` में ठूँसने के बजाय **एक नया हल्का sibling sub-collection** (`organisations/{orgId}/childDetails/{childKey}`) प्रस्तावित है:
- **लाभ 1:** `childSummaries/{childKey}` के मौजूदा `1,000`-expression बजट और `organisations/{O}` के `95/100` फ़ंक्शन बजट पर **शून्य दबाव**।
- **लाभ 2:** `childDetails/{childKey}` का अपना स्वतंत्र `1,000`-expression मूल्यांकन बजट और अपना अलग `match` scope होगा।
- **लाभ 3:** Parent ऐप का home/dashboard कार्ड तेज़ व छोटा रहेगा; विस्तृत डेटा (line-items, exam schedule, gate passes, remarks) केवल तब पढ़ा जाएगा जब अभिभावक संबंधित tab खोले।

---

## (d) Document Size Budget

- **Firestore hard limit:** `1,048,576 B` (1 MiB)।
- **App cap (`ChildSummaryContract.MAX_DOCUMENT_BYTES`):** **`90,000 B`** (`ChildSummaryEngine.kt:54`)।
- **वर्तमान वास्तविक माप (JSON UTF-8 bytes):**
  - `tests/fixtures/parent-link/v1-rich-m17.json`: **`15,390 B`** (~15.0 KB)।
  - Full worst-case M17 payload (31 attendance days, 10 receipts, 18 pending months, 12 installments, 5×12 results, 10 max-length notices, 60 max-length diary entries, 12 curriculum subjects, 5 library loans, 7×10 timetable, 20 max-length calendar items, promo keys): **`44,391 B`** (~43.3 KB)।
- **Devanagari / Hindi सुरक्षा गुणक (UTF-8):** हिंदी का प्रत्येक अक्षर `3 bytes` लेता है। अधिकतम आकार पर हिंदी सामग्री वाला `childSummaries` दस्तावेज़ ASCII के मुकाबले **`~1.5×–2.0×`** बड़ा हो सकता है (लगभग **`66–88 KB`**)।
- **सभी प्रस्तावित D7b फ़ील्ड जोड़ने पर अतिरिक्त अनुमानित आकार:**
  - `admNo`: `~50 B`
  - `results[]` विस्तार: `~3,500 B` (हिंदी में `~6,000 B`)
  - `fees.lastReceipts[].items[]` + `fees.upiId`: `~4,600 B` (हिंदी में `~7,000 B`)
  - `termAttendance`: `~500 B`
  - `upcomingExams[]`: `~2,600 B` (हिंदी में `~4,200 B`)
  - `recentGatePasses[]`: `~1,400 B`
  - `positiveRemarks[]`: `~2,200 B` (हिंदी में `~5,000 B`)
  - **कुल अतिरिक्त आकार:** ASCII `~14.9 KB` | Hindi worst-case **`~25.6 KB`**।
  - **योग यदि एक ही `childSummaries` में रखें:** ASCII `~59.3 KB` (90 KB से सुरक्षित), पर Hindi worst-case **`~91–113 KB` → `MAX_DOCUMENT_BYTES = 90,000 B` को पार करेगा** और trimming शुरू हो जाएगी।
  - **निष्कर्ष:** दस्तावेज़ आकार के लिहाज़ से भी **`childDetails/{childKey}` में अलग रखना** सबसे सुरक्षित विकल्प है।

---

## (e) प्रस्तावित Rules शब्दावली (Plain Prose Only) व Rollout क्रम

> *नोट: नीचे केवल नीतिगत विवरण है — कोई runnable rules code नहीं।*

1. **पढ़ने की अनुमति (Read access):** किसी छात्र के `childDetails/{childKey}` दस्तावेज़ को केवल वे ही authenticated उपयोगकर्ता पढ़ (get) सकें जिनकी UID उसी छात्र के वर्तमान `childSummaries/{childKey}` दस्तावेज़ की `guardianUids` सूची में मौजूद हो, या जो उस संगठन/स्कूल के सक्रिय Owner/अधिकृत staff हों। Cross-organisation और cross-school access पूरी तरह बंद रहे। `list` की अनुमति केवल अधिकृत staff को हो, अभिभावकों को नहीं।
2. **लिखने की अनुमति (Write access):** केवल उस स्कूल के सक्रिय Owner या संबंधित module edit अनुमति वाले staff (जैसे `fees`, `exams`, `marks`, `attendance`, `students`, `classDiary`) ही बना या अपडेट कर सकें। `guardianUids` की प्रतिलिपि इस नए दस्तावेज़ में न रखी जाए (single source of truth = `childSummaries/{childKey}`), ताकि session promotion और unlink का तर्क विभाजित न हो।
3. **डेटा वैधता (Validation):** हर टॉप-लेवल फ़ील्ड और नेस्टेड सूची के लिए सख्त allowed-keys जांच, स्पष्ट max-length सीमाएँ, integer/range जांच (`percent` 0..100, `amount` >= 0), enum जांच (`direction` केवल `OUT` या `IN`), और `shareWithParent == true` केवल client + unit test से ही नहीं बल्कि केवल `positiveRemarks` allow-list के माध्यम से नियंत्रित हो।
4. **हटाने की अनुमति (Delete access):** छात्र के हटने/purge होने पर केवल Owner या अधिकृत cleanup flow ही हटा सके।
5. **Promotion व `LEFT` स्थिति:** `LEFT` छात्रों के लिए `readOnlyUntilMs` अवधि के दौरान केवल वित्तीय रसीद विवरण (`fees` / `lastReceipts[].items[]`) अपडेट व पठनीय रहे; अन्य ब्लॉक स्थिर या खाली कर दिए जाएँ।

### चरणबद्ध Rollout और Rules Deploy क्रम

1. **चरण D7b-0 (Rules Headroom Fix — अलग PR):**
   - पहले `childSummaries/{I}` में `BASELINE_FAIL` (Academic Manager worst-case + promo carry-forward) की वास्तविक जांच व सरलीकरण करें (या `childDetails/{childKey}` sub-collection का `match` ब्लॉक जोड़ें)।
   - **Rules Deploy #1:** सभी client Remote Config flags **`false`** रखते हुए emulator में सभी differential व equivalence टेस्ट पास करने के बाद rules deploy करें।
2. **चरण D7b-1 (कम जोखिम वाले अकादमिक व वित्तीय फ़ील्ड):**
   - `admNo`, `termAttendance`, `fees.upiId`, `fees.lastReceipts[].items[]` को एक नए flag (`child_details_v1_enabled = false`) के पीछे Main में लिखें।
   - फ़ोन पर 1 pilot स्कूल में हिंदी/अंग्रेज़ी डेटा, दस्तावेज़ आकार, और permission जांच करें।
3. **चरण D7b-2 (`results[]` विस्तार + `upcomingExams[]`):**
   - `coScholastic`, `remarks`, `promotedTo`, और `upcomingExams[]` जोड़ें। (यदि `childDetails` के बजाय `results[]` में रखा जाता है, तो पहले **Rules Deploy #2** आवश्यक।)
4. **चरण D7b-3 (`recentGatePasses[]` + `positiveRemarks[]` opt-in):**
   - Owner द्वारा section (b) के सभी `OWNER TO CONFIRM` निर्णयों की पुष्टि के बाद ही इन्हें लागू करें।
   - **Rules Deploy #3** (client flag `false` रखते हुए) → फिर pilot सत्यापन → तब flag `true`।

---

## (f) Parent App Display Changes (अलग Parent Repo Prompt के लिए सूची)

जब Main ऐप का D7b चरण तैयार व deploy हो जाए, तब Parent ऐप में ये बदलाव चाहिए होंगे:

1. **On-demand read helper:** Home dashboard के लिए पहले की तरह केवल `childSummaries/{childKey}` पढ़ा जाए; विस्तृत tab खुलने पर ही `childDetails/{childKey}` को `get()` किया जाए (और absent/permission-denied पर पुरानी UI बिना crash के दिखे)।
2. **Fees Tab:** स्कूल का `upiId` (copy बटन सहित, स्पष्ट "केवल संदर्भ हेतु / Verify before paying" चेतावनी के साथ) और प्रत्येक receipt के लिए expandable line-item breakdown (`items[]`)।
3. **Results Tab:** प्रत्येक परीक्षा कार्ड में `coScholastic` ग्रेड सूची, `remarks` (safe wrapped text, `fontScale = 2.0`), और वार्षिक परिणाम पर `promotedTo` बैज।
4. **Attendance Tab:** मासिक कैलेंडर के ऊपर छोटा `termAttendance` सारांश कार्ड (working days, present, absent, leave, %)।
5. **Exams Tab:** `upcomingExams[]` समय-सारिणी (तारीख, विषय, समय, अवधि)। कोई room/seating नहीं।
6. **Gate Pass / Safety Section:** हाल की `recentGatePasses[]` प्रविष्टियाँ (तारीख, समय, OUT/IN बैज, संबंध व कारण)।
7. **Remarks Section:** शिक्षक द्वारा साझा किए गए केवल `positiveRemarks[]` कार्ड; खाली होने पर स्पष्ट empty state।
8. **Profile Header:** वैकल्पिक `admNo` display (यदि Owner पुष्टि करे)।
9. **Backward compatibility:** सभी नए ब्लॉक optional रहें — पुराने स्कूल जिनके `childDetails` डॉक्यूमेंट नहीं बने हैं, वहाँ Parent ऐप बिना किसी त्रुटि के सामान्य रूप से चले।
