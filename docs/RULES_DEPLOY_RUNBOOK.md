# Firestore Rules Deploy Runbook (Main App)

> **चेतावनी:** इस दस्तावेज़ में कोई असली Project ID, URL, ईमेल, SHA, keystore या secret नहीं रखा गया है। सभी मान अपने GitHub Secrets और Firebase Console से लें।

## 1. वर्तमान सत्यापित बेसलाइन (`ORG-CODE-2` branch के बाद — अभी deploy नहीं)

`scripts/check-firestore-rules-functions.mjs` और `scripts/check-firestore-rules-size.mjs` (compiler `cloud-firestore-emulator-v1.22.0.jar`) के अनुसार:

| मीट्रिक | वर्तमान मान | सीमा | शेष जगह (Headroom) |
|---|---:|---:|---:|
| `firestore.rules` स्रोत आकार | `135,487 B` (`+1,280 B` vs D6-1c `134,207 B`) | — | — |
| कुल functions | `357` (अपरिवर्तित) | `360` (soft target) | `3` |
| `database` scope functions | `88` (अपरिवर्तित) | `100` | `12` |
| `organisations/{O}` scope functions | **`99`** (अपरिवर्तित) | **`100`** | **`1` (अत्यंत कम)** |
| `childSummaries/{I}` functions | `12` (अछूता) | `100` | `88` *(1,000-expr सीमा पर संवेदनशील)* |
| `schools/{S}/students/{I}` functions | `12` (अछूता) | `100` | `88` *(1,000-expr सीमा पर संवेदनशील)* |
| Compiled `fullAst` | `678,225 B` | — | — |
| Compiled `strippedAst` | `208,010 B` (`+2,102 B` vs D6-1c `205,908 B`) | `230,000 B` CI guard / `215,000 B` ORG-CODE target / `256,000 B` Firebase hard | `21,990 B` (CI guard) / `6,990 B` (215 KB) / `47,990 B` (hard) |

## 2. Deploy से पहले अनिवार्य जाँचें (Pre-Deploy Checks)

1. पुष्टि करें कि सभी Remote Config flags (देखें `docs/REMOTE_CONFIG_FLAGS.md`, जिसमें `org_alias_code_enabled` भी शामिल है) deploy के समय **`false`** हैं।
2. स्थानीय या CI में ये चारों जाँचें पास करें:
   ```bash
   wc -c firestore.rules
   # अपेक्षित वर्तमान मान (ORG-CODE-2 branch): 135487 (D6-1c base: 134207)

   node scripts/check-firestore-rules-functions.mjs firestore.rules 100
   node scripts/check-firestore-rules-size.mjs firestore.rules 230000
   node scripts/check-kotlin-imports.mjs
   ```
3. असली Firestore emulator पर differential व snapshot सत्यापन चलाएँ (और `tests/firestore.d6-promotion-continuity.test.js` पास करें)। यदि snapshot जानबूझकर बदला गया हो, तो केवल emulator पास होने के बाद ही `tests/rules-decisions.snapshot.json` अपडेट करें।

## 3. GitHub Actions से Deploy (`rules-only`)

`.github/workflows/deploy-firebase.yml` के आधार पर:

1. GitHub repository में **Settings → Secrets and variables → Actions** में सुनिश्चित करें कि ये secrets मौजूद हैं:
   - `FIREBASE_SERVICE_ACCOUNT_JSON`
   - `FIREBASE_PROJECT_ID`
2. **Actions → "Deploy Firebase" → Run workflow** चुनें।
3. `target` इनपुट में **`rules-only`** (डिफ़ॉल्ट) चुनें और workflow चलाएँ।
4. Workflow स्वतः ये चरण चलाता है:
   - Node 24 सेटअप और credentials सत्यापन
   - `firebase-tools` Firestore emulator स्थापना
   - `check-firestore-rules-size.mjs firestore.rules 230000`
   - `check-firestore-rules-functions.mjs firestore.rules 100`
   - Firestore edition जाँच (`check-firestore-edition.mjs` — Enterprise Edition पर index deploy छोड़ता है)
   - Indexes deploy (त्रुटि वर्गीकरण `classify-indexes-deploy-error.mjs` के साथ)
   - Rules release (`scripts/release-firestore-rules.mjs --project "$PROJECT_ID" --summary-out "$SUMMARY_FILE"`)
   - Temp credentials सफ़ाई और readback summary सत्यापन
5. GitHub step summary में पुष्टि करें कि `errors=0` है और नया release active दिख रहा है।

## 4. Deploy के बाद 6 त्वरित फ़ोन Smoke Tests

1. **Parent-link:** एक test छात्र के लिए लिंक कोड जनरेट/पुनः उपयोग करके पुष्टि करें कि कोई permission error नहीं है (पुराना और नया दोनों व्यवहार safe रहे)।
2. **Fee Receipt:** एक नई फीस रसीद बनाएँ, PDF खोलें, और पुष्टि करें कि रसीद सूची व रकम सही दिखे।
3. **Attendance:** किसी कक्षा की दैनिक उपस्थिति सहेजें और रीफ़्रेश करके दोबारा पढ़ें।
4. **Marks:** एक छात्र के अंक सहेजें और फिर से पढ़कर पुष्टि करें कि बदलाव सुरक्षित है।
5. **Bus:** बस सूची/रूट और (यदि सेट हो) बस roster खोलें; कोई crash या permission-denied न हो।
6. **Promotion Dry-Run:** Session Promotion खोलकर केवल **पूर्वावलोकन / dry-run** चलाएँ (apply मत करें) और पुष्टि करें कि कोई rule denial नहीं है।

### `ORG-CODE-2` के बाद 2 अतिरिक्त Alias Smoke Tests
7. **(क) Alias से खोज:** Owner एक पुराने (`> 8` अक्षर) स्कूल के लिए alias बनाता है; फिर **Parent और Transport** ऐप्स में उसी 8-अक्षर alias कोड से खोजने पर वही स्कूल (`orgId`) खुलता है।
8. **(ख) पुराने कोड से खोज:** उसी स्कूल का **पुराना लंबा कोड** डालने पर भी वही स्कूल (`orgId`) खुलता है (कोई पुराना लिंक या बुकमार्क नहीं टूटता)।

## 5. Rollback (पिछली Ruleset पर वापसी)

यदि किसी smoke test में `permission-denied`, 1,000-expression त्रुटि, या अनपेक्षित अस्वीकृति दिखे:

1. **Firebase Console** खोलें → अपना प्रोजेक्ट चुनें → **Firestore Database → Rules**।
2. दाईं/ऊपरी तरफ़ **Rules History / Previous releases** खोलें।
3. Deploy से ठीक पहले वाली स्थिर ruleset चुनें और **Restore / Publish** दबाएँ।
4. सुनिश्चित करें कि सभी Remote Config flags **`false`** हैं।
5. 1–2 मिनट बाद उपरोक्त 6 smoke tests में प्रभावित प्रवाह दोबारा जाँचें।
6. वैकल्पिक रूप से repo में पिछला स्थिर `firestore.rules` commit वापस लाकर `Deploy Firebase` (`rules-only`) दोबारा चलाएँ ताकि Git इतिहास और live console एक-से रहें।

## 6. भविष्य के किसी भी Rules बदलाव में सबसे पहले क्या जाँचें

1. **`organisations/{O}` का 99/100 स्लॉट बजट:** वहाँ केवल **1** function स्लॉट शेष है — नया helper जोड़ने से पहले `docs/ORG_CODE_ALIAS_PROPOSAL.md` के Section 8 (`rules slot बजट`) के अनुसार सुरक्षित inline/merge करें।
2. **`strippedAst` आकार:** अभी `208,010 B` है (`ORG-CODE-2` branch); `215,000 B` conservative लक्ष्य से `6,990 B` नीचे और `230,000 B` CI guard से `21,990 B` नीचे।
3. **1,000-expression सीमा वाले संवेदनशील स्थान (D6-1c सबक़):**
   - `match /childSummaries/{I}` (`P0`, `P1`, `x8` — `create`/`update`)
   - `match /schools/{S}/students/{I}` (`y4`)
   किसी भी बदलाव के बाद इन्हें असली Firestore emulator पर चलाकर ही भरोसा करें।
4. **कोई भी नया `exists()` / `get()` / `getAfter()` जोड़ने से पहले** `let` से परिणाम reuse करें और कुल read calls सीमा जाँचें।
5. **`ORG-CODE-2b` से सत्यापित अतिरिक्त सुरक्षा-नियम:**
   - `organisations/{O}` के सबसे भारी नए/बदले रास्ते (`transfer_with_alias` `~698/1,000`, `session_promo_settings` `~693/1,000`, `alias_set_org` `~673/1,000`) अभी सुरक्षित हैं, पर `F4` में आगे कोई शर्त जोड़ते समय दोबारा expression headroom नापें।
   - एक ही emulator प्रोजेक्ट (`demo-no-project`) पर कई `*.test.js` फ़ाइलें चलाते समय **`node --test --test-concurrency=1`** (क्रमिक) अनिवार्य है, वरना समानांतर `clearFirestore()` झूठी विफलताएँ पैदा करता है।
   - `tests/firestore.org-code-alias-adversarial.test.js` को भी हर भविष्य के `orgCodes`/`organisations` rules बदलाव के बाद चलाएँ।
6. **D4B-0 सिर्फ़ तभी deploy करें जब पिछला deploy फ़ोन पर परखा जा चुका हो।**

