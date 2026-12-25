# Remote Config Flags Registry (Main App)

> **स्थिति:** सभी flags डिफ़ॉल्ट **`false`** हैं। किसी भी flag को बिना नीचे दिए गए **"सुरक्षित क्रम"** और प्री-शर्तों की पुष्टि किए `true` न करें।
> यह सूची `app/src/main/java/` के वास्तविक `Firebase.remoteConfig` readers से सत्यापित है और `RemoteConfigFlagsRegistryTest` द्वारा लॉक की गई है।

## 1. सक्रिय Firebase Remote Config Flags (कोड में मौजूद)

| Flag Key | डिफ़ॉल्ट | Reader फ़ाइल | क्या करता है | ऑन करने से पहले की जाँच | Enable क्रम | Kill-switch व्यवहार (`false` करने पर) |
|---|---|---|---|---|---|---|
| `promotion_continuity_v2_enabled` | `false` | `app/src/main/java/com/example/data/cloud/PromotionContinuityFlags.kt` (`PromotionContinuityFlagPolicy.KEY_V2_ENABLED`) | बस roster और `busViewers` पर active-session filtering लागू करता है, promoted छात्रों पर वैकल्पिक `studentRootId` लगाता है, और पुराने session के बस-दर्शकों की सफाई (`BusViewer` cleanup) सक्षम करता है। | `firestore.rules` (D6-1c) deploy हो चुकी हो; 6 smoke tests पास हों; एक pilot स्कूल में बस roster पर promoted छात्र का double-count न दिखे। | **1** | अगले fetch/restart पर बस filtering और v2 continuity metadata पुराना (pre-D6-1) व्यवहार लौटा देते हैं। पहले से लिखे `studentRootId` सुरक्षित रहते हैं। |
| `promotion_carry_parent_links_enabled` | `false` | `app/src/main/java/com/example/data/cloud/PromotionContinuityFlags.kt` (`PromotionContinuityFlagPolicy.KEY_CARRY_PARENT_LINKS_ENABLED`) | Session promotion के दौरान `guardianUids` को पुराने `childSummaries/{oldDocId}` से नए `childSummaries/{newDocId}` पर दो-चरण (Phase 1 write → Phase 2 detach) में आगे बढ़ाता है और Owner के लिए D6-2 parent-link मरम्मत कार्ड दिखाता है। **इसके लिए `promotion_continuity_v2_enabled = true` ज़रूरी है।** | `promotion_continuity_v2_enabled = true` हो; एक छोटी कक्षा पर pilot promotion + असली Parent App पर जाँच हो कि नया कार्ड दिखे और पुराना कार्ड बिना त्रुटि हटे; Owner द्वारा Parent repo में पुष्टि। | **2** | अगले fetch/restart पर carry-forward और मरम्मत कार्ड तुरंत बंद हो जाते हैं। पहले से carry हुए दस्तावेज़ सुरक्षित रहते हैं (7 दिन की सीमा में Undo उपलब्ध)। |
| `promotion_carry_aux_enabled` | `false` | `app/src/main/java/com/example/data/cloud/PromotionContinuityFlags.kt` (`PromotionContinuityFlagPolicy.KEY_CARRY_AUX_ENABLED`) | Promotion Step 4 में सहायक छात्र डेटा (DPDP consent, authorized pickups, optional fee concession/installments, library lineage) का पूर्वावलोकन और carry-forward चालू करता है। **इसके लिए `promotion_continuity_v2_enabled = true` ज़रूरी है।** | `v2` और `carry_parent_links` pilot सफल हों; `WITHDRAWN` DPDP सहमति सुरक्षित रहने की जाँच; Step 4 preview संख्याएँ असली डेटा पर सत्यापित। | **3** | अगले fetch/restart पर Step 4 aux preview व carry-forward बंद हो जाता है; मुख्य promotion flow बिना रुके चलता है। |
| `promotion_invite_slips_enabled` | `false` | `app/src/main/java/com/example/data/cloud/PromotionContinuityFlags.kt` (`PromotionContinuityFlagPolicy.KEY_INVITE_SLIPS_ENABLED`) | Unlinked अभिभावकों के लिए A4 4-up (2×2) text-only प्रिंट पर्चियों (बिना QR) का विकल्प और dialog खोलता है (अधिकतम 200 छात्र प्रति बैच)। Design doc में इसे अस्थायी रूप से `promotion_qr_fallback_slips_enabled` कहा गया था। | Phone पर एक कक्षा (या 5 छात्र) की PDF बनाकर Devanagari नाम, लंबा/छोटा स्कूल कोड, प्रिंट व share जाँचना। | **4** (स्वतंत्र) | अगले fetch/restart पर पर्चियों वाला entry point और dialog तुरंत छिप जाते हैं। पहले से जारी `parentLinkCodes` वैधता अवधि तक काम करते हैं। |
| `app_check_enabled` | `false` | `app/src/main/java/com/example/data/cloud/AppCheckManager.kt` (`AppCheckPolicy.REMOTE_CONFIG_KEY`) | Release में `PlayIntegrityAppCheckProviderFactory` (और Debug में dynamic class lookup से `DebugAppCheckProviderFactory`) install करता है। | तीनों ऐप्स (Main, Parent, Transport) के लिए Firebase Console में Play Integrity रजिस्टर्ड हो; App Check **enforcement अभी OFF** रहे; कुछ दिन traffic metrics साफ़ दिखें। | **5** (सबसे अंत में) | `false` करने पर अगले **app restart** के बाद provider install नहीं होता (`AppCheckManager` runtime में पहले से installed provider को हटा नहीं सकता)। |
| `org_alias_code_enabled` | `false` | `app/src/main/java/com/example/data/cloud/OrgCodeAliasFlags.kt` (`OrgCodeAliasFlagPolicy.KEY_ALIAS_CODE_ENABLED`) | पुराने (`code.length > 8`) स्कूलों के Owner के लिए एक बार सेट होने वाला 8-अक्षर छोटा alias कोड (`orgCodes/{aliasCode}` → वही `orgId`) बनाने का कार्ड और बटन सक्षम करता है। | `org-code-2` branch की `firestore.rules` असली emulator पर सत्यापित व deploy हो चुकी हो; `ORG_CODE_FORMAT.md` और `RULES_DEPLOY_RUNBOOK.md` के दोनों alias smoke tests पास हों। | **6** (स्वतंत्र, rules deploy के बाद) | अगले fetch/restart पर "छोटा स्कूल कोड बनाएँ" बटन छिप जाता है। **पहले से बने** alias और पुराने दोनों कोड Parent/Transport/Main में काम करते रहते हैं और Owner को दोनों दिखते रहते हैं। |
| `parent_adoption_hub_enabled` | `false` | `app/src/main/java/com/example/data/cloud/ParentAdoptionFlags.kt` (`ParentAdoptionFlagPolicy.KEY_HUB_ENABLED`) | Manage → Checks & Tools में स्कूल-स्तरीय "अभिभावक जुड़ाव हब" (कुल, जुड़े, अनलिंक्ड, %, कक्षावार विवरण, अनलिंक्ड फ़िल्टर) खोलता है। कोई नई Firestore query या rules बदलाव नहीं। | असली फ़ोन पर बड़े डेटा, `fontScale = 2.0`, EN/HI लेबल, और `promotion_invite_slips_enabled` OFF/ON दोनों स्थितियों में जाँच। | **7** (स्वतंत्र, UI-only) | अगले fetch/restart पर हब entry point और dialog तुरंत छिप जाते हैं। पहले से जुड़े अभिभावकों पर कोई असर नहीं। |

> **Fetch अंतराल:** Debug builds में `minimumFetchIntervalInSeconds = 300` (5 मिनट), Release builds में `3600` (1 घंटा)। सभी readers offline-safe हैं और Firebase न होने पर भी crash नहीं करते।

## 2. अन्य दस्तावेज़ों में उल्लिखित, पर Main कोड में नहीं मिले

निम्न नाम `docs/legal/` (जैसे `PLAY_CONSOLE_ANSWERS_*.md` और `OPEN_QUESTIONS.md`) में `[OWNER TO CONFIRM]` जाँच-सूची के रूप में मिलते हैं, पर **Main ऐप के `app/src/main/java/` स्रोत में कोई `Firebase.remoteConfig` reader नहीं मिला:**

- `plan_gating_enabled` — Main स्रोत में अनुपस्थित।
- `bus_live_enabled_parent` — Main स्रोत में अनुपस्थित (संभवतः Parent/Transport repo से संबंधित; वहाँ अलग पुष्टि करें)।
- `bus_contract_v11_enabled*` — Main स्रोत में अनुपस्थित (संभवतः Transport/Parent repo से संबंधित; वहाँ अलग पुष्टि करें)।

## 3. स्पष्टीकरण: `RemoteAdsConfig` (Firestore `appConfig`, Firebase Remote Config नहीं)

`app/src/main/java/com/example/domain/AdsModelsAndPolicyEngine.kt` और `OrgAuthAndMembershipRepository.kt` में `ads_*`, `pdfCloseInterstitialEnabled`, `rewarded_quick_enabled` आदि फ़ील्ड **Firestore `appConfig` दस्तावेज़** से पढ़े जाते हैं — ये Firebase Remote Config keys नहीं हैं। इन्हें Firebase Remote Config Console में जोड़ने की आवश्यकता नहीं है।

## 4. सुरक्षित क्रम (Rollout Order)

1. **सभी Flags `false` रखते हुए Rules Deploy:** `docs/RULES_DEPLOY_RUNBOOK.md` के अनुसार `rules-only` deploy करें और 6 फ़ोन smoke tests (तथा `org-code-2` deploy के बाद 2 alias smoke tests) पास करें।
2. **`promotion_continuity_v2_enabled = true`:** केवल Rules deploy व pilot स्कूल में बस double-count जाँच के बाद चालू करें।
3. **`promotion_carry_parent_links_enabled = true`:** केवल step 2 सफल होने और एक छोटी कक्षा पर असली Parent App E2E (नया कार्ड दिखे, पुराना हटे) जाँचने के बाद।
4. **`promotion_carry_aux_enabled = true`:** केवल step 3 सफल होने और aux preview व `WITHDRAWN` DPDP सहमति की जाँच के बाद।
5. **`promotion_invite_slips_enabled = true`:** स्वतंत्र है; किसी असली फ़ोन पर 4-up PDF प्रिंट और शेयर सत्यापित करने के बाद चालू करें।
6. **`org_alias_code_enabled = true`:** स्वतंत्र है; केवल `org-code-2` rules असली emulator सत्यापन व deploy होने और दोनों alias smoke tests पास होने के बाद।
7. **`parent_adoption_hub_enabled = true`:** स्वतंत्र है (कोई rules बदलाव नहीं); असली फ़ोन पर adoption counts, कक्षावार फ़िल्टर और `fontScale = 2.0` जाँचने के बाद चालू करें।
8. **`app_check_enabled = true`:** सबसे अंत में, जब तीनों ऐप्स Play Integrity पर रजिस्टर्ड हों; पहले monitor-only चलाएँ, उसके बाद ही अलग निर्णय से Console enforcement पर विचार करें।
