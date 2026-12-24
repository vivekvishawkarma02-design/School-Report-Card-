# Main ऐप CI Workflows की केवल-पठन समीक्षा (`TASK M-CI-1`)

> **दायरा:** `.github/workflows/release-aab.yml` (244 पंक्तियाँ) और `.github/workflows/build-apk.yml` (485 पंक्तियाँ)।  
> **नियम पालन:** इस समीक्षा के दौरान किसी भी मौजूदा workflow फ़ाइल में **कोई बदलाव नहीं** किया गया है।

---

## 1. सारांश तालिका

| विषय | `release-aab.yml` | `build-apk.yml` |
|---|---|---|
| मुख्य उद्देश्य | Play Store के लिए signed release AAB बनाना | टेस्टिंग के लिए debug APK बनाना व GitHub Release प्रकाशित करना |
| Triggers | `workflow_dispatch`, `push.tags: ['v*']` | `push.branches: [main]`, `workflow_dispatch` |
| Permissions | `contents: read` (न्यूनतम ✅) | `contents: write` (GitHub Release बनाने के कारण व्यापक) |
| `concurrency:` समूह | **नहीं है** (सुझाव: जोड़ें) | **नहीं है** (सुझाव: जोड़ें) |
| अनिवार्य Secrets | 4 (`UPLOAD_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_SERVICES_JSON`) | कोई अनिवार्य नहीं (`GOOGLE_SERVICES_JSON` वैकल्पिक) |
| Unit / Robolectric Tests | **नहीं चलते** | **नहीं चलते** (केवल `check-kotlin-imports.mjs`) |
| PR / Fork से secret leak जोखिम | **कम / नहीं** (कोई `pull_request` trigger नहीं) | **कम / नहीं** (कोई `pull_request` trigger नहीं) |
| Unintended push build जोखिम | **कम** (केवल `v*` tag या manual) | **मध्यम/उच्च** (हर `main` push पर build + GitHub Release!) |

---

## 2. `.github/workflows/release-aab.yml` — विस्तृत समीक्षा

### क्या अच्छा है ✅
1. **सही Triggers (`L3–18`):** केवल `workflow_dispatch` और `push.tags: ['v*']` पर चलता है — सामान्य branch push या PR पर भारी/signed build नहीं चलता।
2. **न्यूनतम Permissions (`L20–21`):** `contents: read`।
3. **शुरुआत में Secrets की स्पष्ट जाँच (`L32–51`):** चारों अनिवार्य secrets (`UPLOAD_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_SERVICES_JSON`) न होने पर साफ़ `::error::` संदेश के साथ तुरंत `exit 1`।
4. **सुरक्षित Keystore प्रबंधन (`L89–97, L137, L239–243`):**
   - Keystore `${RUNNER_TEMP}/my-upload-key.jks` में `chmod 600` के साथ decode होता है।
   - `keytool` पासवर्ड `-storepass:env STORE_PASSWORD_VAL` से लेता है (command-line argument में नहीं छपता)।
   - अंत में `if: always()` के साथ `my-upload-key.jks`, `crashlytics-sa.json`, और `app/google-services.json` साफ़ किए जाते हैं।
5. **`google-services.json` पैकेज सत्यापन (`L100–131`):** `com.vivek.schoolreportcard` मौजूद होने की पक्की जाँच।
6. **Artifacts (`L200–205, L231–237`):** `school-report-card-release-aab` (`if-no-files-found: error`) और `release-proguard-mapping` (`if: always()`, `if-no-files-found: ignore`) दोनों अपलोड होते हैं।

### कमियाँ और सुधार के सुझाव (बिना फ़ाइल बदले)
1. **AdMob secrets खाली होने पर चेतावनी नहीं (`L159–164`):** `ADMOB_APP_ID` आदि वैकल्पिक हैं। खाली रहने पर `app/build.gradle.kts:75–76` inert dummy ID डाल देता है (ऐप crash नहीं करता, पर विज्ञापन बंद रहते हैं)। *सुझाव:* Play release से पहले यदि `ADMOB_APP_ID` खाली हो तो `::warning::` (या optional fail flag) दिखाएँ।
2. **Version validation (`L168–177`):**
   - `version_code` `^[0-9]+$` से जाँचा जाता है — इससे `0` भी पास हो जाएगा। *सुझाव:* `^[1-9][0-9]*$` करें।
   - `version_name` पर कोई format validation नहीं है (सिर्फ़ bash array quoting है)। *सुझाव:* `^[0-9]+\.[0-9]+\.[0-9]+([+-][0-9A-Za-z.-]+)?$` जैसी जाँच जोड़ें।
3. **Crashlytics step पर `if: always()` (`L207–229`):** यदि `:app:bundleRelease` विफल हो जाए, तब भी यह step चलकर अनावश्यक चेतावनी देता है। *सुझाव:* `if: success()` या केवल `mapping.txt` मौजूद होने पर चलाएँ।
4. **Concurrency समूह अनुपस्थित:** एक ही टैग/manual run दोबारा शुरू होने पर दो release build एक साथ चल सकते हैं। *सुझाव:* `concurrency: { group: release-aab-${{ github.ref }}, cancel-in-progress: false }`।
5. **Masking व `SHA` summary (`L137–149`):** GitHub के auto-masking के अलावा स्पष्ट `::add-mask::` नहीं लगा है (जोखिम कम है क्योंकि raw secret प्रिंट नहीं हो रहा)। `SHA-1` व `SHA-256` `GITHUB_STEP_SUMMARY` में लिखे जाते हैं (`L145–146`); ये सार्वजनिक certificate fingerprints हैं, पर मालिक को इसकी जानकारी रहनी चाहिए।
6. **AAB signature जाँच व Tests अनुपस्थित (`L179–198`):** build से पहले `check-kotlin-imports.mjs` / unit tests नहीं चलते और बने AAB पर `jarsigner -verify` की जाँच नहीं है। *नोट:* Tests अब नए `verify-tests.yml` से चलेंगे।
7. **`gradle` बनाम `./gradlew` (`L179, L225`):** `setup-gradle` से `9.3.1` पिन है, पर wrapper (`./gradlew`) इस्तेमाल करने से स्थानीय व CI व्यवहार एक-समान रहता है।
8. **Tag protection अनुशंसा:** चूँकि `v*` tag push पर signed AAB बनता है, GitHub repository settings में `v*` tags के लिए protection rule चालू रखें ताकि केवल मालिक ही tag push कर सके।

---

## 3. `.github/workflows/build-apk.yml` — विस्तृत समीक्षा

### क्या अच्छा है ✅
1. **बिल्ड विफलता रिपोर्टिंग (`L182–241`):** `build.log` से `e: ` और `* What went wrong:` निकालकर अधिकतम 10 GitHub annotations और Step Summary में लिखता है, और `build-log` artifact `if: always()` से अपलोड करता है।
2. **Import सुरक्षा-जाल (`L169–171`):** `node scripts/check-kotlin-imports.mjs` चलता है।
3. **`google-services.json` पैकेज जाँच (`L124–167`):** मौजूद होने पर `com.vivek.schoolreportcard` की पुष्टि; खाली होने पर स्पष्ट चेतावनी (और `gradle.properties:28` के `googleServices.missing.passthrough=true` से build चलता रहता है)।
4. **PR / Fork सुरक्षा:** इसमें कोई `pull_request` / `pull_request_target` trigger नहीं है, इसलिए बाहरी PR से secrets leak होने का जोखिम नहीं है।
5. **Debug APK backup (`L336–342, L382`):** GitHub Release publish विफल होने पर भी `continue-on-error: true` के कारण `app-debug-apk` artifact सुरक्षित रहता है।

### कमियाँ और सुधार के सुझाव (बिना फ़ाइल बदले)
1. **हर `main` push पर build + GitHub Release (`L3–7, L406–434`):** हर commit push पर पूरा debug APK build होता है और `--latest` flag के साथ नई GitHub Release बन जाती है। इससे Actions मिनट तेज़ी से खर्च होते हैं और debug APK गलती से "Latest release" दिख सकता है। *सुझाव:* `main` push की जगह केवल `workflow_dispatch` रखें (या `--latest` हटाकर `--prerelease` लगाएँ)।
2. **व्यापक Permissions (`L9–10`):** workflow स्तर पर `contents: write` दिया गया है। *सुझाव:* workflow स्तर पर `contents: read` रखें और `contents: write` केवल अलग release-publish job को दें।
3. **Concurrency समूह अनुपस्थित:** लगातार दो pushes पर दो समानांतर build मिनट बर्बाद करेंगे। *सुझाव:* `cancel-in-progress: true` के साथ `concurrency:` जोड़ें।
4. **`fetch-depth: 0` (`L21`):** पूरा git इतिहास डाउनलोड होता है जबकि build को इसकी ज़रूरत नहीं है। *सुझाव:* हटाएँ (default `1` रखें)।
5. **Logs में पूरा `keytool -list -v` (`L303, L330`):** यह केवल debug keystore है (release key नहीं), फिर भी अनावश्यक विस्तृत प्रमाणपत्र विवरण logs में छपता है। केवल `SHA-1` और `SHA-256` पंक्तियाँ पर्याप्त हैं।
6. **Cleanup step अनुपस्थित:** अंत में `app/google-services.json` हटाने के लिए `if: always()` step नहीं है (ephemeral runner पर जोखिम कम है, पर जोड़ना अच्छी प्रथा है)।
7. **`gradle` बनाम `./gradlew` (`L178`):** `release-aab.yml` की तरह यहाँ भी `./gradlew` बेहतर एकरूपता देगा।
8. **Unit tests नहीं चलते:** पहले कोई भी workflow JVM/Robolectric या Firestore rules tests नहीं चलाता था। यह कमी अब नए `.github/workflows/verify-tests.yml` से पूरी होती है।

---

## 4. PR / Fork Secret Leak सुरक्षा मूल्यांकन

- `release-aab.yml` और `build-apk.yml` — **दोनों** में `pull_request` या `pull_request_target` trigger **नहीं** है। इसलिए किसी बाहरी fork के PR से न तो कोई GitHub Secret expose होता है और न ही `contents: write` token मिलता है।
- नया `.github/workflows/verify-tests.yml` `pull_request` (branches: `[main]`) पर चलता है, पर इसमें **0 secrets** और केवल `contents: read` permission है — इसलिए fork PRs के लिए भी पूरी तरह सुरक्षित है।

---

## 5. मालिक के लिए प्राथमिकता सूची (भविष्य के अलग PR के लिए)

1. `build-apk.yml` में `--latest` को `--prerelease` से बदलें या `push: [main]` हटाकर केवल `workflow_dispatch` करें (मिनट बचत + भ्रम से बचाव)।
2. दोनों workflows में `concurrency:` ब्लॉक जोड़ें और `build-apk.yml` से `fetch-depth: 0` हटाएँ।
3. `release-aab.yml` में `version_code` regex `^[1-9][0-9]*$` करें, Crashlytics upload step पर `if: success()` लगाएँ, और `v*` tag protection चालू करें।
4. `release-aab.yml` में `ADMOB_APP_ID` खाली होने पर साफ़ `::warning::` और AAB के लिए `jarsigner -verify` जाँच जोड़ें।

---

## 6. `M-CI-2` में क्या बदला (branch: `ci-hardening`)

> **ध्यान दें:** इस workspace में `.git` नहीं है (`GIT=no`)। ये बदलाव केवल **`ci-hardening` branch** पर push किए जाएँ, सीधे `main` पर नहीं।Reviewer diff देखने के बाद ही मालिक merge करे।

| फ़ाइल:पंक्ति (लगभग) | पहले | बाद |
|---|---|---|
| `build-apk.yml:12–14` | कोई `concurrency:` ब्लॉक नहीं | `concurrency: { group: build-apk-${{ github.ref }}, cancel-in-progress: true }` जोड़ा |
| `build-apk.yml:21–22` | `with: fetch-depth: 0` | हटाया (build/scripts/Gradle में कहीं git इतिहास निर्भरता नहीं मिली; default `1`) |
| `build-apk.yml:127, 134` | `app/google-services.json` लिखने के बाद कोई tracking/cleanup नहीं | `id: google_services` व `wrote_gs=true` output जोड़ा |
| `build-apk.yml:179` | `gradle :app:assembleDebug` | `./gradlew :app:assembleDebug` (`gradlew` व `gradle-wrapper.properties` = `9.3.1` सत्यापित) |
| `build-apk.yml:307` | पूरा `keytool -list -v` stdout में छपता था | केवल `SHA1:` / `SHA256:` पंक्तियाँ (`grep -E '^[[:space:]]*(SHA1\|SHA256):'`) |
| `build-apk.yml:330–337` | `GITHUB_STEP_SUMMARY` में पूरा `<details>keytool -list -v</details>` | हटाया; केवल `SHA-1` और `SHA-256` पंक्तियाँ रखीं |
| `build-apk.yml:482–485` | कोई cleanup step नहीं | अंत में `Cleanup temporary google-services.json` (`if: ${{ always() && steps.google_services.outputs.wrote_gs == 'true' }}`) |
| `release-aab.yml:23–25` | कोई `concurrency:` ब्लॉक नहीं | `concurrency: { group: release-aab-${{ github.ref }}, cancel-in-progress: false }` जोड़ा |
| `release-aab.yml:173–174` | `version_code` regex `^[0-9]+$` (`0` भी पास होता था) | `^[1-9][0-9]*$` किया (खाली रहने पर `gradle.properties` का मान चलता रहेगा) |
| `release-aab.yml:179–183` | `version_name` पर कोई format जाँच नहीं | `^[0-9]+\.[0-9]+\.[0-9]+([+-][0-9A-Za-z.-]+)?$` जाँच जोड़ी (खाली होने पर `gradle.properties` का मान चलता रहेगा) |
| `release-aab.yml:186–197` | `ADMOB_*` secrets खाली होने पर कोई चेतावनी नहीं | खाली होने पर केवल `::warning::` (error नहीं; विज्ञापन बंद रहने का स्पष्ट संदेश; कोई secret मान नहीं छपता) |
| `release-aab.yml:199` | `gradle :app:bundleRelease` | `./gradlew :app:bundleRelease` |
| `release-aab.yml:221–244` | बने AAB पर signature जाँच नहीं | नया `Verify release AAB signature` step (`jarsigner -verify` + `jar verified.` जाँच; self-signed upload key के लिए सुरक्षित — `-strict` जानबूझकर नहीं लगाया) |
| `release-aab.yml:254` | Crashlytics step पर `if: always()` | `if: success()` किया |
| `release-aab.yml:262–267` | `mapping.txt` का आकार केवल bytes में | bytes व MiB दोनों print + `> 200 MiB` होने पर `::warning::` (Main का mapping ~253 MB / ~241.6 MiB है) |
| `release-aab.yml:276` | `gradle :app:uploadCrashlyticsMappingFileRelease` | `./gradlew :app:uploadCrashlyticsMappingFileRelease` |

### जो जानबूझकर नहीं बदला गया और क्यों
1. **`build-apk.yml` — हर `main` push पर APK + GitHub Release (`--latest`):** यह मालिक के फ़ोन पर debug APK पाने का मुख्य रास्ता है; नीचे विकल्प खंड देखें।
2. **`build-apk.yml` — workflow-स्तर `permissions: contents: write`:** इसे केवल release step तक सीमित करने के लिए workflow को 2 अलग jobs (artifact upload/download सहित) में तोड़ना पड़ता, जिससे YAML संरचना काफी बदल जाती। इसलिए सुरक्षित रहने के लिए अभी नहीं बदला गया। *(सुझाव: भविष्य में अलग PR से 2-job विभाजन करें।)*
3. **`release-aab.yml` — `GITHUB_STEP_SUMMARY` में `SHA-1` और `SHA-256`:** ये सार्वजनिक certificate fingerprints हैं (Play/Firebase मिलाने में सहायक); रखना या हटाना मालिक तय करे।
4. **अन्य तीनों workflows व `app/` / `firestore.rules` / `gradle*` / `scripts/`:** नियमों के अनुसार बिल्कुल नहीं छुए गए।

### Secrets / `set -x` ऑडिट
- `build-apk.yml` और `release-aab.yml` — **दोनों** में कोई `set -x` नहीं है और किसी भी secret का मान `echo`/`printf` से logs में नहीं छपता (अन्य `echo` पंक्तियाँ केवल स्थिर स्थिति संदेश या अनुपस्थित secret का नाम बताती हैं)।

---

## 7. `build-apk.yml` के लिए Release विकल्प (भाग 1.6 — निर्णय मालिक का)

| विकल्प | Actions मिनट | "Latest release" बैज | फ़ोन पर APK ढूँढना | असर / सिफ़ारिश |
|---|---|---|---|---|
| **(क) `--latest` की जगह `--prerelease`** | वही रहते हैं (हर `main` push पर चलता है) | debug APK को "Latest" बैज नहीं मिलता; साफ़ "Pre-release" दिखता है | GitHub Releases सूची में सबसे ऊपर फिर भी मिल जाता है | **सिफ़ारिश (यदि हर push पर APK चाहिए):** बिना कार्यप्रवाह तोड़े भ्रम ख़त्म होता है। |
| **(ख) `push: [main]` हटाकर केवल `workflow_dispatch`** | सबसे ज़्यादा बचत (सिर्फ़ ज़रूरत पर चलता है) | केवल manual run पर नई release बनती है | हर बार GitHub → Actions → Run workflow दबाना पड़ता है | **सबसे ज़्यादा मिनट बचत:** जब रोज़ हर commit पर APK की ज़रूरत न हो। |
| **(ग) जैसा है वैसा रहे (`push: [main]` + `--latest`)** | ज़्यादा खर्च (हर push पर build) | debug APK "Latest release" दिखता है | सबसे आसान — Releases पेज पर सीधे सबसे ऊपर | **अभी यही रखा गया है** ताकि मालिक के फ़ोन पर APK आना किसी हाल में न टूटे। |

---

## 8. Rollback (फ़ोन से करने लायक छोटे चरण)

अगर `ci-hardening` branch को `main` में merge करने के बाद कोई workflow टूटे:
1. फ़ोन पर GitHub ऐप/ब्राउज़र में repo खोलें → **Commits** (`main`) पर जाएँ।
2. `ci-hardening` वाला merge commit चुनें → ऊपर **⋯ (Menu)** → **Revert** दबाएँ (या कंप्यूटर पर: `git revert -m 1 <merge-commit-sha> && git push origin main`)।
3. **Actions → Build and Publish Debug APK → Run workflow** चलाकर पुष्टि करें कि पुराना व्यवहार वापस आ गया।
