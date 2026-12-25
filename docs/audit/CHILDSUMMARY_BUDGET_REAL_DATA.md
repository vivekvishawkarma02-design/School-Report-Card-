# Audit Report: Real-Engine `childSummaries` Payload vs Firestore 1,000-Expression Ceiling

## 1. Verdict (निष्कर्ष)

**असली ऐप-डेटा पर आज का `firestore.rules` कुछ मामलों में सीमा के भीतर नहीं है।**
जब किसी **प्रमोटेड छात्र** (जिसके पुराने या नए `childSummaries` दस्तावेज़ पर पहले से `studentRootId`, `promotedFromChildKey` और `promotedToChildKey` मौजूद हैं) पर स्कूल के M9/M17 फ़ीचर (`transport`, `curriculum`, `library`, `timetable`, `calendar`) सक्रिय होते हैं, तो **असली `ChildSummaryEngine` + `mergeFields` content republish** (यहाँ तक कि केवल 12.5 KB के `medium` छात्र पर भी!) Firestore की 1,000-expression-प्रति-अनुरोध सीमा के पार चला जाता है। `ACAD_MGR` (`OFFICE_OPERATOR`) और `TEACHER` दोनों के लिए `medium` और `max` दोनों `EXPR_LIMIT_1000` से फेल होते हैं, और `max` पर **`OWNER` भी फेल होता है**।

> **आधार:** अपरिवर्तित `firestore.rules` (`135,151 B`, SHA-256 `a17643f7e82b993988cdd6fa7bef9baf2f6bf7df9540133c437c43c19911dfa8`), Firestore Emulator `v1.22.0` (`127.0.0.1:8085`), और वास्तविक `ChildSummaryEngine.buildSummary(...)` व `PromotionContinuityPlanner.buildCarryPlan(...)` से बनाए गए 4 JSON fixtures। सभी नाम और डेटा काल्पनिक (Hindi + English) हैं।

---

## 2. Real-Engine JSON Fixtures (`ChildSummaryRealFixtureExporterTest`)

| Fixture | Pretty JSON | Compact JSON | `engineEstBytes` | Top-level Keys | Truncated | `localValid` | Main Counts |
| --- | ---: | ---: | ---: | ---: | --- | --- | --- |
| `childsummary-real-small.json` | 1,689 B | 1,244 B | 1,707 B | 21 | `false` | `true` | attDays=5, receipts=1, pendingMonths=1, notices=1 |
| `childsummary-real-medium.json` | 18,644 B | 12,515 B | 14,901 B | 28 | `false` | `true` | attDays=18, receipts=4, pendingMonths=3, results=3, notices=4, diary=10, curriculum=4, openLoans=1, ttDays=6, calendar=3 |
| `childsummary-real-max-engine.json` | 92,806 B | 76,454 B | 89,611 B | 28 | `true` (diary 60→49) | `true` | attDays=31, receipts=10, pendingMonths=18, installments=12, results=5, notices=10, diary=49, curriculum=12, openLoans=5, ttDays=7, calendar=20 |
| `childsummary-real-promo-carry.json` | 1,185 B | 1,004 B | 1,427 B | 24 | `false` | **`false`** (`promotedFromChildKey`, `studentRootId`) | सभी भारी ब्लॉक खाली (0) |

### Key Mismatches (Engine vs Rules vs Local Validator)

- `ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS` = **32 keys** (rules `x8` से 1-to-1 मेल खाता है)।
- `ChildSummaryEngine.buildSummary(...)` अधिकतम **28 keys** लिखता है — यह कभी भी `lastLinkCode`, `studentRootId`, `promotedFromChildKey`, या `promotedToChildKey` नहीं लिखता।
- `ChildSummaryLocalSchemaValidator.OPTIONAL_TOP_LEVEL_KEYS` में केवल **9 keys** हैं — D6-1 की 3 promotion keys (`studentRootId`, `promotedFromChildKey`, `promotedToChildKey`) वहाँ छूटी हुई हैं, इसलिए वास्तविक `childsummary-real-promo-carry.json` पर स्थानीय validator `false` लौटाता है।
- `transport` के अंदर engine में **10 keys** हैं जबकि rules (`N6`) में 10 + 4 legacy keys (`route`, `stop`, `mode`, `timing`) = **14 keys** स्वीकृत हैं।
- Note: `childsummary-real-max-engine.json` का `engineEstBytes` (`89,611 B`) `90,000 B` सीमा के भीतर है; engine ने स्वयं `diary` को 60 से घटाकर 49 किया।

---

## 3. Emulator Measurement Table (Unmodified `firestore.rules`)

> **हेडरूम पद्धति (अनुमानित, सटीक counter नहीं):** `firestore.rules` की अस्थायी `/tmp` कॉपी में balanced-AND `request.resource.data.rollNo != -k` clauses जोड़कर binary search किया गया। कैलिब्रेशन गुणांक D7b के समान `~7.04 expr/clause` है। इसलिए `estExpr` एक **अनुमानित (estimated)** सीमा है, exact VM counter नहीं।

| Fixture | Write Path | Role | Result | `maxPass` Clauses | Est. Remaining Headroom |
| --- | --- | --- | --- | ---: | ---: |
| `small` | `create` | `OWNER` | ALLOW | 51 | ~359 expr |
| `small` | `full_update` | `OWNER` | ALLOW | 50 | ~352 expr |
| `small` | `merge_no_promo` | `OWNER` | ALLOW | 50 | ~352 expr |
| `small` | `merge_with_promo` (25 keys post-merge) | `OWNER` | ALLOW | 40 | ~282 expr |
| `small` | `create` | `ACAD_MGR` | ALLOW | 46 | ~324 expr |
| `small` | `full_update` / `merge_no_promo` / `merge_with_promo` | `ACAD_MGR` | ALLOW | — (baseline pass) | — |
| `small` | `create` / `full_update` / `merge_no_promo` / `merge_with_promo` | `TEACHER` | ALLOW | — (baseline pass) | — |
| `medium` | `create` | `OWNER` | ALLOW | 10 | ~70 expr |
| `medium` | `full_update` | `OWNER` | ALLOW | 10 | ~70 expr |
| `medium` | `merge_no_promo` | `OWNER` | ALLOW | 10 | ~70 expr |
| `medium` | `merge_with_link` (`lastLinkCode` only) | `OWNER` | ALLOW | 10 | ~70 expr |
| `medium` | `merge_only_root_id` (`studentRootId` only) | `OWNER` / `ACAD_MGR` / `TEACHER` | ALLOW | — (baseline pass) | — |
| `medium` | `merge_promo_no_link` (3 promo keys, no link code) | `OWNER` | ALLOW | — (baseline pass) | — |
| `medium` | `merge_promo_no_link` (3 promo keys, no link code) | `ACAD_MGR` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `medium` | `merge_promo_no_link` (3 promo keys, no link code) | `TEACHER` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `medium` | `merge_with_promo` (32 keys post-merge) | `OWNER` | ALLOW (ख़तरे की कगार) | **0** | **~0 expr** |
| `medium` | `merge_with_promo` (32 keys post-merge) | `ACAD_MGR` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `medium` | `merge_with_promo` (32 keys post-merge) | `TEACHER` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `medium` | `create` | `ACAD_MGR` | ALLOW | 5 | ~35 expr |
| `medium` | `full_update` | `ACAD_MGR` | ALLOW | 4 | ~28 expr |
| `medium` | `merge_no_promo` / `merge_with_link` | `ACAD_MGR` | ALLOW | — (baseline pass) | — |
| `medium` | `create` | `TEACHER` | ALLOW | 6 | ~42 expr |
| `medium` | `full_update` / `merge_no_promo` / `merge_with_link` | `TEACHER` | ALLOW | — (baseline pass) | — |
| `max` | `create` | `OWNER` | ALLOW | 6 | ~42 expr |
| `max` | `full_update` | `OWNER` | ALLOW | 5 | ~35 expr |
| `max` | `merge_no_promo` | `OWNER` | ALLOW | 5 | ~35 expr |
| `max` | `merge_with_link` (`lastLinkCode` only) | `OWNER` | ALLOW | 5 | ~35 expr |
| `max` | `merge_only_root_id` (`studentRootId` only) | `OWNER` | ALLOW | — (baseline pass) | — |
| `max` | `merge_only_root_id` (`studentRootId` only) | `ACAD_MGR` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `max` | `merge_promo_no_link` (3 promo keys, no link code) | `OWNER` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `max` | `merge_with_promo` (32 keys post-merge) | `OWNER` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `max` | `merge_with_promo` (32 keys post-merge) | `ACAD_MGR` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `max` | `merge_with_promo` (32 keys post-merge) | `TEACHER` | **DENY (`EXPR_LIMIT_1000`)** | 0 | **< 0 (सीमा पार)** |
| `max` | `create` | `ACAD_MGR` | ALLOW (ख़तरे की कगार) | **1** | **~7 expr** |
| `max` | `full_update` | `ACAD_MGR` | ALLOW (ख़तरे की कगार) | **0** | **~0 expr** |
| `max` | `merge_no_promo` / `merge_with_link` | `ACAD_MGR` | ALLOW | — (baseline pass) | — |
| `max` | `create` | `TEACHER` | ALLOW | 2 | ~14 expr |
| `max` | `full_update` / `merge_no_promo` / `merge_with_link` | `TEACHER` | ALLOW | — (baseline pass) | — |
| `max` | `minimal_left_update` (LEFT transition) | `OWNER` | ALLOW | 40 | ~282 expr |
| `max` | `minimal_left_update` (LEFT transition) | `ACAD_MGR` | ALLOW | 34 | ~239 expr |
| `max` | `minimal_left_update` (LEFT transition) | `TEACHER` | ALLOW | — (baseline pass) | — |
| `promo` | `promo_carry_create_P0` (real empty carry doc) | `OWNER` | ALLOW | 30 | ~211 expr |
| `promo` | `promo_carry_create_P0` (real empty carry doc) | `ACAD_MGR` | ALLOW | 26 | ~183 expr |
| `promo` | `promo_carry_create_P0` | `TEACHER` | DENY (`PERMISSION_DENIED`) | — | अपेक्षित (अनुमति नहीं) |
| `max` | `promo_detach_P1` | `OWNER` | ALLOW | 31 | ~218 expr |
| `max` | `promo_detach_P1` | `ACAD_MGR` | ALLOW | 23 | ~162 expr |
| `max` | `promo_detach_P1` | `TEACHER` | DENY (`EXPR_LIMIT_1000`) | — | टीचर को `sessionPromotion` अनुमति नहीं है; fallback शाखा में 1000 सीमा पार |
| `max_SYNTH` *(not real)* | `create` with synthetic `lastLinkCode` + 3 promo keys | `OWNER` / `ACAD_MGR` | **DENY (`EXPR_LIMIT_1000`)** | 0 | केवल तुलना के लिए (ऐप ऐसा create नहीं करता) |

---

## 4. Prior D7b `BASELINE_FAIL` Fixtures — क्या ऐप इन्हें असल में लिख सकता है?

| Prior D7b Synthetic Case | क्या वास्तविक ऐप ऐसा लिख सकता है? | सबूत |
| --- | --- | --- |
| `CREATE_OWNER_WITH_PROMO_KEYS` | **नहीं (create पर असंभव)** | `ChildSummaryEngine.buildSummary` कभी promo या `lastLinkCode` keys नहीं लिखता। `PromotionContinuityPlanner.buildCarryPlan` (`P0`) खाली भारी ब्लॉक के साथ नया दस्तावेज़ बनाता है (`1,004 B` compact, `maxPass = 30` OWNER / `26` ACAD_MGR)। **लेकिन** `mergeFields` update के ज़रिये `max` + पहले से मौजूद promo keys पर यही 32-key स्थिति **असली ऐप में बनती है और OWNER तक के लिए फेल होती है**। |
| `CREATE_ACAD_WORST_NO_PROMO` | **अभी PASS (पर ~7 expr के किनारे)** | वास्तविक `max|create|ACAD_MGR` ALLOW है (`maxPass = 1`, `~7 expr` शेष)। एक छोटा नियम जुड़ते ही फेल हो जाएगा। |
| `UPDATE_ACAD_NO_PROMO` | **अभी PASS (पर ~0 expr के किनारे)** | वास्तविक `max|full_update|ACAD_MGR` ALLOW है (`maxPass = 0`, `~0 expr` शेष)। |

---

## 5. असली कारण (Root Cause) और प्रभाव (Impact)

- **मुख्य कारण #1 (बड़ा स्थिर आधार-ख़र्च):** `x8` दस्तावेज़ की सूची की लंबाई की बजाय वैकल्पिक ब्लॉक (`transport`, `curriculum`, `library`, `timetable`, `calendar`) और `diary[0]` की मौजूदगी व संरचना जाँचता है। इसी कारण 12.5 KB का सामान्य `medium` छात्र और 76.4 KB का `max` छात्र लगभग बराबर expressions ख़र्च करते हैं (`medium` OWNER `maxPass=10`, `max` OWNER `maxPass=6`)।
- **मुख्य कारण #2 (promo keys की भारी क़ीमत):** जब पहले से मौजूद दस्तावेज़ पर `studentRootId`, `promotedFromChildKey` और `promotedToChildKey` जुड़े होते हैं, तो `mergeFields` update के बाद `request.resource.data` में सभी 32 keys आ जाती हैं। इसकी जाँच अकेले **~10 clauses (~70 expressions)** खा जाती है (`small` OWNER: `50 → 40`; `medium` OWNER: `10 → 0`; `max` OWNER: `6/5 → EXPR_LIMIT_1000`)।
- **मुख्य कारण #3 (`OWNER` बनाम स्टाफ़ अंतर):** `ACAD_MGR` और `OTHER` स्टाफ़ के लिए `x6` 11-key permissions diff चलाता है (`~5 clauses` अतिरिक्त ख़र्च), और `TEACHER` 7-key diff चलाता है (`~4 clauses` अतिरिक्त ख़र्च)।
- **असली उपयोगकर्ता प्रभाव:** जिन स्कूलों ने D6-1 promotion continuity चालू की है और M9/M17 ब्लॉक (`transport`, `curriculum`, `library`, `timetable`, `calendar`) उपयोग करते हैं, वहाँ **प्रमोटेड छात्र का अगला attendance/marks/fee/diary sync `ACAD_MGR`/`TEACHER` के फ़ोन से चुपचाप `PERMISSION_DENIED` (1,000-expr limit) होकर रुक जाएगा**, और भारी डेटा वाले प्रमोटेड छात्र पर `OWNER` का sync भी रुक जाएगा।

---

## 6. सबसे छोटा संभव सुधार (Plain Prose Only — कोई Rules कोड नहीं)

1. **तत्काल सुरक्षा (rules हल्का करना):** `childSummaries` के write नियम में दो चीज़ें कम करनी होंगी — पहला, जिन promotion keys को नियमित content-merge (`MERGE_CONTENT_FIELD_NAMES`) नहीं बदलता, उनकी प्रकार व लंबाई की पूर्ण जाँच केवल तभी चलाई जाए जब वे वास्तव में बदली हों (`create` या `diff().affectedKeys()` में शामिल हों); दूसरा, `x8` के भीतर मौजूद दोहराए जाने वाले optional-field व map-size checks को सरल बनाया जाए (जैसे `N6` में बार-बार `get` + लंबा regex या `timetable`/`calendar` की गहरी nested जाँचों को हल्का करना)।
2. **स्थानीय validator सुधार (अलग ऐप PR में):** `ChildSummaryLocalSchemaValidator.OPTIONAL_TOP_LEVEL_KEYS` में D6-1 की 3 promotion keys (`studentRootId`, `promotedFromChildKey`, `promotedToChildKey`) जोड़ी जाएँ ताकि `childsummary-real-promo-carry.json` स्थानीय जाँच में सही पास हो।
3. **Deploy क्रम (Rollout Order):**
   - पहले अलग branch पर `firestore.rules` हल्का करें और differential snapshot + नया `tests/firestore.childsummary-realistic-budget.test.js` (`RUN_KNOWN_ISSUES=1` सहित) पास कराएँ।
   - फिर पहले rules deploy करें (ताकि पुराने ऐप भी तुरंत ठीक हो जाएँ)।
   - उसके बाद ही ऐप का local validator अपडेट और कोई नया D7b फ़ीचर भेजें।

---

## 7. Updated D7b Recommendation (`childSummaries` vs `childDetails`)

- **स्पष्ट सिफ़ारिश: `childSummaries` में कोई भी नया फ़ीचर या फ़ील्ड तब तक बिल्कुल न जोड़ें** जब तक ऊपर बताया गया rules-slimming सुधार deploy न हो जाए और `RUN_KNOWN_ISSUES=1` टेस्ट हरे रंग में न आए।
- **D7b के नए parent फ़ील्ड्स के लिए `childDetails` (अलग subcollection दस्तावेज़) ही सबसे सुरक्षित रास्ता है**, क्योंकि `childSummaries` के सामान्य `medium` (12.5 KB) दस्तावेज़ पर भी अभी केवल `0–10` clauses (अधिकतम ~70 expr) की जगह बची है, जबकि एक बार भी `studentRootId`/`promotedFromChildKey`/`promotedToChildKey` जुड़ते ही आज के नियम 1,000-expression की छत तोड़ देते हैं।
