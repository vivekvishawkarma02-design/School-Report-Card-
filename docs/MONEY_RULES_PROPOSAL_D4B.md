# D4-B Money Rules & Schema Proposal (`firestore.rules`)

> **DESIGN ONLY — DO NOT EDIT `firestore.rules` IN D4-A.**
> This proposal belongs strictly to **TASK D4-B**, to be implemented and emulator-verified **after D6-1b/D6-1c** rules verification is merged.

## 1. Current `firestore.rules` Budget Snapshot (Verified on Disk)

| Metric | Current Value | Guard / Limit | Remaining Headroom |
|---|---:|---:|---:|
| `firestore.rules` file size on disk | `134,207 B` (2,572 lines) | — | — |
| `/organisations/{O}` scope functions | `99` | `100` (CI scope guard) | **`1` function slot** |
| Total functions (reported baseline) | `357` (`355` in D7a doc) | `360` soft budget | **`3` slots** |
| Stripped compiled AST (D6-1c note) | `206,487 B` (`199,229 B` in D7a doc) | `215,000 B` soft / `256,000 B` hard | **`8,513 B` soft / `49,513 B` hard** |

> **Critical Budget Rule for D4-B:** Because `/organisations/{O}` is at `99/100` functions, **all** new validation helpers must be declared **inside the local `match /{col}/{I}` block** (never in `/organisations/{O}` or `/databases/{database}/documents`). Before adding any new rule, re-run `scripts/check-firestore-rules-functions.mjs` and `scripts/check-firestore-rules-size.mjs` against the post-D6-1c `firestore.rules`.

---

## 2. Proposal Items & Exact Rule Locations

### 2.1 RC-1: Monthly Summary Salary Voucher (Bridge Salary ↔ Cash Book)
- **Problem:** Non-salary staff viewing Cash Book cannot reconcile monthly payroll outflows against `salaryMonthlyRecords` (which are gated by `salary:view`), and individual salary payouts are not auto-posted as Cash Book vouchers.
- **Current rules:**
  - `match /cashBookEntries/{I}` (`firestore.rules:1379–1435`), validator `C7` (`L1396–1403`), `entryType in ['EXPENSE', 'OTHER_INCOME']` (`L1399`).
  - `match /salaryMonthlyRecords/{I}` (`firestore.rules:1503–1533`), validator `D6` (`L1508–1522`).
- **Proposed change (D4-B):**
  - Allow optional `sourceModule == 'SALARY'` on a monthly aggregated `EXPENSE` doc in `cashBookEntries` (idempotent doc ID `cbsal_{schoolId}_{yearMonth}`) with zero individual employee names/IDs/PII in `note`.
  - Gate creation/update with existing `Z(O, 'salary', V())` inside `H5`/`E7` (0 new functions in `org` scope).
- **Function / AST impact:** `0` org functions, `0–1` local helper in `cashBookEntries`, `~+450 B` stripped AST.
- **Impacted probes:** `cashBookEntries` create/update allow/deny matrix (especially Clerk with `cashBook` only vs `salary` editor vs Owner).
- **Risk & rollback:** Medium (double-counting if manual salary expense entries also exist). Rollback: ignore `sourceModule == 'SALARY'` in client or remove the `SALARY` branch in `H5`/`E7`.

### 2.2 RC-2 / RC-3 / RC-4: Contra Entries, Monthly Closing Snapshots & Stock/Library Auto-Posting
- **Problem:**
  - **RC-2 (Contra):** No way to record `CASH_TO_BANK` / `BANK_TO_CASH` transfers without distorting Income/Expense totals.
  - **RC-3 (Monthly snapshots):** Opening balance scans historical records instead of anchored monthly closing docs.
  - **RC-4 (Stock-In purchase & staff library fine):** `stockTransactions` (`firestore.rules:1048, 1077, 1139, 1155`) and `libraryLoans` (`firestore.rules:2481–2504`, `H2`/`H4`) do not post linked Cash Book entries atomically.
- **Current rules:**
  - `cashBookEntries` (`L1399`): `entryType in ['EXPENSE', 'OTHER_INCOME']`.
  - `cashBookDayClosings` (`L1052, L1117, L1128, L1139, L1155`).
  - `stockTransactions` (`L1048, L1077, L1139, L1155`).
  - `libraryLoans` (`L2481–2504`).
- **Proposed change (D4-B):**
  - **RC-2:** Extend `C7` (`L1399`) to `entryType in ['EXPENSE', 'OTHER_INCOME', 'CONTRA']` and add optional `contraDirection in ['CASH_TO_BANK', 'BANK_TO_CASH']` (reusing `n3`/existing size budget formula).
  - **RC-3:** Add new `match /cashBookMonthClosings/{I}` subcollection under `/organisations/{O}` (keep validator local, `0` org functions). Restrict create/update to `Q(O)` (Owner) or `Z(O, 'cashBook', V())`, delete Owner-only.
  - **RC-4:** Permit `sourceModule in ['STOCK_PURCHASE', 'LIBRARY_FINE']` in `cashBookEntries` gated by `stock:edit` / `fees:edit` respectively (inside local `H5`), linking `targetDocId` so client batches write both records atomically.
- **Function / AST impact:** `0` org functions, `+1` local validator in `cashBookMonthClosings`, `~+1,800 B` stripped AST.
- **Impacted probes:** `cashBookEntries` `entryType` negative probes (must flip `CONTRA` to allow only with valid `contraDirection`), `stockTransactions` / `libraryLoans` cross-module probes.
- **Risk & rollback:** Medium-High (affects `cashBookEntries` size count check at `L1397`). Rollback: revert `C7` / `H5` / remove `cashBookMonthClosings` match block.

### 2.3 RC-7: Closed-Day Server Lock + Owner Override with Reason
- **Problem:** Currently `cashBookDayClosings` (`L1128`) is advisory only; anyone with `cashBook:edit` or `fees:edit` can still create, edit, or cancel entries/receipts dated on a closed day after `closedAtMs`.
- **Current rules:**
  - `match /cashBookEntries/{I}` (`L1433`): no `exists(cashBookDayClosings)` check.
  - `match /feeReceipts/{I}` (`L1352`): no `exists(cashBookDayClosings)` check.
  - `cashBookDayClosings` (`L1128`): doc ID `cbcls_{schoolId}_{dateIso}`.
- **Proposed change (D4-B):**
  - Add 1 local helper inside `cashBookEntries` and reuse inline `exists(f0(O, 'cashBookDayClosings', 'cbcls_' + schoolId + '_' + dateIso))` in `feeReceipts` (watch the 10-read budget — currently max `<= 5` reads, so `+1` read stays safely at `<= 6/10`).
  - Block non-Owner writes on closed dates; allow Owner (`Q(O)`) override **only** when non-empty `closedDayOverrideReason` is supplied (`1..300` chars).
- **Function / AST impact:** `0` org functions, `+1–2` local checks, `~+950 B` stripped AST, `+1` distinct doc read on `feeReceipts` and `cashBookEntries` writes.
- **Impacted probes:** Closed-day create/edit/cancel probes for Clerk (expected DENY) and Owner with/without reason (ALLOW/DENY).
- **Risk & rollback:** High operational impact if a school closes today by mistake and offline staff queue receipts later. Recommend starting with **warning-only (shipped in D4-A)** and enabling server lock behind a school setting (`enforceDayCloseLock`, default `false`).

### 2.4 Cheque Clearance / Bounce & Split Payment Mode on `feeReceipts`
- **Problem:** `feeReceipts` (`L1329–1354`) only accepts a single `paymentMode` (`CASH | UPI | CHEQUE | OTHER`) and has no cheque status lifecycle (`PENDING | CLEARED | BOUNCED`) or split-payment legs (e.g. ₹1,000 Cash + ₹500 UPI).
- **Current rules:**
  - `match /feeReceipts/{I}` validator `C0` (`L1330–1341`): `b4(a, 40, 'policySnapshot')` (`L1331`), `n3(a.paymentMode)` (`L1340`).
- **Proposed change (D4-B):**
  - Keep `paymentMode` for single-mode backward compatibility; add optional `paymentLegs` list (`<= 4` maps of `{mode, amount, refNo}`, sum of `leg.amount == amountPaid`).
  - Add optional `chequeStatus in ['PENDING', 'CLEARED', 'BOUNCED']`, `chequeNumber`, `chequeDateIso`, `chequeClearedAtMs`, `bounceReason`. Allow transition updates in `C0`/`update` branch (`L1352`) only by `Z(O, 'fees', J())` with immutable financial totals.
  - **CEL Expression Warning:** `feeReceipts` already has a large validator (`C0`, `L1330–1341`). Avoid deep list comprehensions inside `rules` (enforce `sum(paymentLegs) == amountPaid` only if unrolled over `<= 4` indices, and benchmark on the real Firestore emulator for the 1,000-expression cap!).
- **Function / AST impact:** `0` org functions, `+1` local helper inside `feeReceipts`, `~+1,400 B` stripped AST.
- **Impacted probes:** Existing `feeReceipts` `b4(a, 40, 'policySnapshot')` key-count probes and update allowlist probes.
- **Risk & rollback:** Medium (legacy Parent app & Transport app read `feeReceipts` indirect summaries; additive optional fields preserve full backward compatibility).

---

## 3. Recommended Rollout Order (D4-B)
1. Wait for **D6-1b / D6-1c** rules verification & snapshot baseline to merge cleanly.
2. Verify remaining AST headroom (`~8.5 KB` soft budget — prune/inline cold helpers first if combined delta exceeds budget).
3. Ship **RC-7 (behind `enforceDayCloseLock` flag, default off)** + **RC-2 (Contra)** first — lowest cross-module blast radius.
4. Ship **RC-1 (Summary salary voucher)** + **RC-3 (Month closings)** + **RC-4 (Stock/Library auto-post)**.
5. Ship **Cheque lifecycle + split `paymentLegs`** last, with full emulator 1,000-expression tests.

---

## 4. `rules बजट` — `M-REL-2` वास्तविक Emulator माप (कोई नियम नहीं बदला गया)

> **माप का तरीका:** `cloud-firestore-emulator-v1.22.0.jar` + वर्तमान `firestore.rules` (`135,487 B`, `ORG-CODE-2` / `ORG-CODE-2b` आधार — कोई अक्षर नहीं बदला गया) पर संतुलित runtime-term probe (`(request.time != null)` का binary tree) चलाया गया।
> **Calibration:** `d4bCalib/{X}` (`allow get`) पर `maxPass = 166`, `firstFail = 167` (**`~6.0241` expressions प्रति term**)।
> *(नोट: यह `ORG-CODE-2b` के `calib=199` से अलग term लागत है, पर `1,000` सीमा के अनुपात में परिणाम पूरी तरह तुलनात्मक व सटीक हैं।)*

### 4.1 वर्तमान Expression माप बनाम D4-B अनुमान

| कार्रवाई | मापा गया `headroom` | `firstFail` | वर्तमान `~expr / 1,000` | `1,000` से शेष | Emulator `1000` cap पुष्टि | D4-B अतिरिक्त अनुमान | अनुमानित post-D4-B `~expr` | स्थिति |
|---|---:|---:|---:|---:|---|---:|---:|---|
| **`feeReceipts create`** (staff, conc=100, **WITH `policySnapshot`**) | **`11 / 166`** | `12` | **`~934`** | **`~66`** | `evaluation error` *(non-string)* | **`+120` से `+280`** *(closed-day + cheque + split `paymentLegs`)* | **`~1,054–1,214`** | **🔴 लाल — सीमा पार (`> 1,000` तय!)** |
| **`feeReceipts create`** (staff, conc=100, **no `policySnapshot`**) | **`13 / 166`** | `14` | **`~922`** | **`~78`** | `true` (`cap`) | **`+120` से `+280`** | **`~1,042–1,202`** | **🔴 लाल — सीमा पार (`> 1,000` तय!)** |
| **`cashBookEntries create`** (staff, `EXPENSE <= limit`) | **`30 / 166`** | `31` | **`~819`** | **`~181`** | `true` (`cap`) | **`+90` से `+180`** *(payeeName + closed-day + contra + auto-post)* | **`~909–999`** | **🔴 लाल — `> 900` ख़तरा क्षेत्र** |
| **`cashBookEntries update`** (staff edit) | **`45 / 166`** | `46` | **`~729`** | **`~271`** | `true` (`cap`) | `+70` से `+150` | `~799–879` | 🟡 सावधानी (`~880` तक) |
| **`salaryMonthlyRecords update`** (staff, locked override) | **`62 / 166`** | `63` | **`~627`** | **`~373`** | `true` (`cap`) | `+20` से `+50` | `~647–677` | 🟢 सुरक्षित |
| **`salaryMonthlyRecords create`** (staff, locked override) | **`64 / 166`** | `65` | **`~614`** | **`~386`** | `true` (`cap`) | `+20` से `+50` | `~634–664` | 🟢 सुरक्षित |
| **`feeReceipts update`** (staff cancel) | **`104 / 166`** | `105` | **`~373`** | **`~627`** | `true` (`cap`) | `+50` से `+110` *(closed-day + cheque status)* | `~423–483` | 🟢 सुरक्षित |

*(नोट: `feeReceipts create` का `WITH policySnapshot` मामला पहले से `1,000` के बेहद करीब होने के कारण `cap` जांच स्ट्रिंग में न होकर सामान्य evaluation error के रूप में लौटा; `no policySnapshot` व `cashBookEntries create/update` तथा `salaryMonthlyRecords create/update` सभी ने स्पष्ट रूप से `maximum of 1000 expressions` दिखाया।)*

### 4.2 `organisations/{O}` Function Slot व AST बजट

| संसाधन | वर्तमान मान (`ORG-CODE-2b`) | सीमा | अभी शेष | D4-B ज़रूरत (अनुमानित) | समाधान (`ORG_CODE_ALIAS_PROPOSAL.md` §8 से तुलना) |
|---|---:|---:|---:|---:|---|
| **`organisations/{O}` scope functions** | **`99 / 100`** | `100` | **`1` स्लॉट** | `0` (यदि सभी helpers local रहें) से **`2–3` स्लॉट** (यदि `closed-day` / `cheque` साझा helpers चाहिए) | §8 के **8** सुरक्षित inline उम्मीदवारों में से स्टेप 1 (`ym`, `s2`, `s5`, `t0`) से **`4` स्लॉट (`99 → 95`)** और स्टेप 2 (`q5`, `s8`, `I6`, `O4`) से कुल **`8` स्लॉट (`99 → 91`)** वापस मिल सकते हैं। *(`s2`, `t0` सीधे `cashBookEntries` में उपयोग होते हैं, इसलिए उन्हें inline करने पर अतिरिक्त स्लॉट व स्पष्टता दोनों मिलेंगी।)* |
| **कुल functions** | `357` | `360` soft | `3` | `0–2` (local helpers मिलाकर) | ऊपर की 4 inline क्रियाओं से `357 → 353` होकर आरामदायक जगह बनेगी। |
| **Compiled `strippedAst`** | `208,010 B` | `215,000 B` लक्ष्य / `230,000 B` CI guard / `256,000 B` Firebase hard | `6,990 B` (vs 215 KB) / `21,990 B` (vs CI) | **`~+4,600 B`** (`RC-1 +450`, `RC-2/3/4 +1,800`, `RC-7 +950`, `cheque+split +1,400`) | कुल `~212,610 B` — `215 KB` के ठीक नीचे, पर `230 KB` CI guard के भीतर। **एक भी extra `hasAll`/list-unroll `~215 KB` पार कर सकता है।** |
| **Distinct doc reads (`feeReceipts` / `cashBookEntries`)** | `<= 5` | `10` | `>= 5` | `+1` (`cashBookDayClosings`) | `<= 6/10` — सुरक्षित। |

### 4.3 मुख्य सिफ़ारिश: **1-Shot नहीं — 2-चरण (2-Phase) बाँटना अनिवार्य है**

1. **क्यों 1-shot सुरक्षित नहीं है:**
   - **`feeReceipts create` पहले से `~922–934 / 1,000` (लाल ख़तरा!)** पर है — केवल **`~66–78`** expressions की जगह बची है। इस पर closed-day check + cheque lifecycle + split `paymentLegs` (sum check) एक साथ डालने पर असली Firestore emulator पर **`1,000`-expression त्रुटि आना लगभग तय है**।
   - **`cashBookEntries create` पहले से `~819 / 1,000`** पर है — केवल **`~181`** expressions बचे हैं। `payeeName` + closed-day + `CONTRA` + auto-post (`SALARY` / `STOCK_PURCHASE` / `LIBRARY_FINE`) एक साथ डालने पर यह भी **`> 900` (संभवतः `~999`)** पहुँच जाएगा।
2. **संस्तुत 2-Phase योजना (D4-B शुरू करने से पहले):**
   - **D4-B Phase 1 (पहले स्लॉट व expression की सफ़ाई + हल्के नियम):**
     1. `ORG_CODE_ALIAS_PROPOSAL.md` §8 का स्टेप 1 (`ym`, `s2`, `s5`, `t0`) inline करें → `organisations/{O}` **`99 → 95`**।
     2. **`feeReceipts.C0` और `cashBookEntries.C7` से redundant expressions घटाएँ** (जैसे `hasAll` सूची को मर्ज/छोटा करना, एक बार `let` में `member`/`settings` रखना, और `create` बनाम `update` की शर्तें अलग `allow create:` / `allow update:` में तोड़ना ताकि D6-1c जैसा `~200–300` expressions का अतिरिक्त मार्जिन खुले!)।
     3. पहले केवल **`RC-2` (`CONTRA`) + `RC-7` (Closed-day lock, डिफ़ॉल्ट बंद फ़्लैग के साथ) + `payeeName`** जोड़कर असली emulator पर probe दोबारा चलाएँ (लक्ष्य: हर मार्ग **`<= 850/1,000`**)।
   - **D4-B Phase 2 (केवल Phase 1 `<= 850/1,000` सत्यापन के बाद):**
     1. `RC-1` (Salary summary voucher), `RC-3` (`cashBookMonthClosings`), `RC-4` (`STOCK_PURCHASE` / `LIBRARY_FINE` auto-post)।
     2. **Cheque lifecycle + split `paymentLegs` सबसे अंत में** — और `sum(paymentLegs) == amountPaid` को `feeReceipts` में तभी रखें जब `C0` को पुनर्गठित कर `create` headroom कम से कम **`>= 250` expressions** हो; वरना client-side invariant + `paymentLegs.size() <= 4` टाइप-चेक तक सीमित रखें।

---

## 5. Phase 0 परिणाम (`D4B-0` — केवल refactor, कोई नियम-अर्थ नहीं बदला)

> **Branch:** `d4b-phase0` *(अभी deploy नहीं हुआ; `GIT=no` — मालिक इसे केवल branch पर push करें, `main` पर नहीं।)*
> **सत्यापन:** `cloud-firestore-emulator-v1.22.0.jar`, `calib maxPass=167, firstFail=168` (`~5.988 expr/term`, `cap=true`)।
> **समतुल्यता:** `firestore.differential.test.js` = **`2,699/2,699` अपरिवर्तित**; नया `tests/firestore.d4b-phase0-equivalence.test.js` = **`208/208` (`ALLOW=51, DENY=157`, `diffs=0`, `snapDiffs=0`)**; सभी **`32/32`** Firestore emulator test suites पास।

### 5.1 Before / After माप तालिका

| मीट्रिक / कार्रवाई | पहले (`orig`) | बाद (`D4B-0`) | बदलाव | लक्ष्य / सीमा | स्थिति |
|---|---:|---:|---:|---|---|
| `firestore.rules` आकार | `135,487 B` | **`135,151 B`** | **`-336 B`** | कम रहे | ✅ पास |
| कुल functions | `357` | **`350`** | **`-7`** | `<= 357` | ✅ पास |
| `organisations/{O}` स्लॉट | `99 / 100` | **`95 / 100`** | **`-4`** | `<= 95` | ✅ पास |
| Compiled `fullAst` | `678,225 B` | **`678,960 B`** | `+735 B` | — | — |
| Compiled `strippedAst` | `208,010 B` | **`207,932 B`** | **`-78 B`** | **`<= 208,010 B`** *(hard cap)* | ✅ पास |
| **`feeReceipts create`** (`conc=100`, **WITH `ps`**) | `~934` (`rem=66`) | **`~868`** (`rem=132`) | **`-66`** *(headroom `2×`)* | आदर्श `<= 800`\* | 🟡 `strippedAst` सीमा से रुका\* |
| **`feeReceipts create`** (`conc=100`, **NO `ps`**) | `~922` (`rem=78`) | **`~856`** (`rem=144`) | **`-66`** | आदर्श `<= 800`\* | 🟡 `strippedAst` सीमा से रुका\* |
| **`feeReceipts create`** (`conc=0`, NO `ps`) | `~850` (`rem=150`) | **`~814`** (`rem=186`) | **`-36`** | — | ✅ सुधार |
| `feeReceipts update` (staff cancel) | `~377` (`rem=623`) | **`~371`** (`rem=629`) | **`-6`** | कोई गिरावट नहीं | ✅ पास |
| **`cashBookEntries create`** (`EXPENSE <= limit`) | `~820` (`rem=180`) | **`~766`** (`rem=234`) | **`-54`** *(headroom `+30%`)* | आदर्श `<= 700`\* | 🟡 `strippedAst` सीमा से रुका\* |
| `cashBookEntries update` (staff edit) | `~731` (`rem=269`) | **`~713`** (`rem=287`) | **`-18`** | कोई गिरावट नहीं | ✅ पास |
| `salaryMonthlyRecords create` (locked override) | `~629` (`rem=371`) | **`~629`** (`rem=371`) | `0` | कोई गिरावट नहीं | ✅ पास |
| `salaryMonthlyRecords update` (locked override) | `~617` (`rem=383`) | **`~617`** (`rem=383`) | `0` | कोई गिरावट नहीं | ✅ पास |

> **\*`strippedAst <= 208,010 B` बनाम `<= 800` / `<= 700` ट्रेडऑफ़ (वास्तविक emulator माप):**
> `C0` और `C7` के सभी DB-scope helper calls को पूरी तरह inline करने पर **`feeReceipts create` `~719`** और **`cashBookEntries create` `~587`** तक पहुँच जाता है (`-215` और `-233` expr!), लेकिन उससे `strippedAst` बढ़कर **`215,615 B`** (`+7,605 B`, `230 KB` CI guard के `14,385 B` अंदर / `256 KB` hard limit के `40,385 B` अंदर) हो जाता है। चूँकि `D4B-0` की कड़ी शर्त **`strippedAst <= 208,010 B`** थी, इसलिए इस branch में संतुलित अधिकतम सुरक्षित सुधार (`strippedAst = 207,932 B`, **`-78 B`**) रखा गया है।

### 5.2 D4-B Phase 1 के लिए शेष बजट व सिफ़ारिश
- **`organisations/{O}` स्लॉट:** अब **`5` स्लॉट खाली (`95/100`)** — Phase 1 के लिए पर्याप्त।
- **`strippedAst`:** **`207,932 B`** (`215 KB` लक्ष्य से `7,068 B` नीचे, `230 KB` CI guard से `22,068 B` नीचे, `256 KB` Firebase hard से `48,068 B` नीचे)।
- **`feeReceipts create` (WITH `ps`):** अभी **`~868 / 1,000` (`rem=132`)** — केवल `closed-day` check (`~+30–45` expr) जोड़ा जा सकता है (`~900–913`), पर **cheque + split `paymentLegs` (`+120–280`)** अभी भी सुरक्षित नहीं। इन्हें जोड़ने से पहले मालिक निर्णय लें कि क्या Phase 1 में `strippedAst` को `~215.6 KB` (`<= 230 KB` CI guard के अंदर) तक जाने की अनुमति देकर `C0`/`C7` को पूरी तरह inline किया जाए (जिससे `fee_create_ps ~719` और `cb_create ~587` मिल जाएगा)।
- **`cashBookEntries create`:** अभी **`~766 / 1,000` (`rem=234`)** — `payeeName` + `CONTRA` + `closed-day` हल्के रूप में जोड़े जा सकते हैं (`~856–900`)।
- **विशेष सावधानी:** `childSummaries.x6` (`K(a)` के बजाय मूल `get(/databases/.../members/...).data`) को **न छुएँ** — `m17-parent-data.test.js` का worst-case test बिल्कुल `1,000`-expression सीमा के पास है।
