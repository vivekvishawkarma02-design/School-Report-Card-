# Play Permissions Audit — Main App (`com.vivek.schoolreportcard`)

> यह दस्तावेज़ `app/src/main/AndroidManifest.xml` और `app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml` (release merged manifest) तथा `app/build/outputs/logs/manifest-merger-release-report.txt` के आधार पर तैयार किया गया है।
> **इस task में कोई manifest बदलाव नहीं किया गया है।**

## 1. सारांश
- **ऐप द्वारा सीधे घोषित permissions:** `3` (`INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID`)
- **लाइब्रेरी/SDK द्वारा अपने-आप जुड़ी permissions (release merged manifest):** `11` (`RECEIVE_BOOT_COMPLETED` `play-services-ads-lite` के `tools:node="remove"` के कारण हटाई जा चुकी है और अंतिम release manifest में मौजूद **नहीं** है)
- **Dangerous / runtime permissions:** **`0`** (कैमरा, लोकेशन, माइक्रोफ़ोन, स्टोरेज, कॉन्टैक्ट्स, नोटिफ़िकेशन जैसी कोई runtime permission नहीं माँगी जाती)
- **क्लीयरटेक्स्ट ट्रैफ़िक:** `android:usesCleartextTraffic="false"` (सुरक्षित)
- **बैकअप:** `android:allowBackup="false"`

## 2. ऐप द्वारा सीधे घोषित Permissions (`app/src/main/AndroidManifest.xml`)

| Permission | फ़ाइल:लाइन | क्यों चाहिए | न होने / ब्लॉक होने पर व्यवहार | ज़रूरी? | टिप्पणी |
|---|---|---|---|---|---|
| `android.permission.INTERNET` | `app/src/main/AndroidManifest.xml:5` | Firebase Auth, Firestore sync, Cloud Functions, Play Billing, Crashlytics, AdMob | ऑफ़लाइन कैश व स्थानीय PDF चलते हैं; लॉगिन/क्लाउड सिंक/बिलिंग/विज्ञापन नहीं चलते | हाँ (अनिवार्य) | Normal (install-time) permission |
| `android.permission.ACCESS_NETWORK_STATE` | `app/src/main/AndroidManifest.xml:6` | `NetworkConnectivityMonitor` द्वारा ऑनलाइन/ऑफ़लाइन स्थिति दिखाना व sync गेटिंग | ऑफ़लाइन-सुरक्षित संकेत नहीं दिखेंगे; Firebase SDK वैसे भी इसे जोड़ता है | हाँ (अनिवार्य) | Normal permission |
| `com.google.android.gms.permission.AD_ID` | `app/src/main/AndroidManifest.xml:7` | FREE प्लान संगठनों के लिए Google Mobile Ads (AdMob) — Android 13+ | AdMob व्यक्तिगत विज्ञापन/एट्रिब्यूशन के बिना सामान्य/सीमित फ़िल करेगा; Play Console में **Advertising ID = Yes** घोषित करना अनिवार्य `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]` | हाँ (यदि FREE प्लान पर विज्ञापन रखने हैं) | `play-services-ads-lite:23.6.0` भी इसे जोड़ता है |

## 3. SDK / Transitive Libraries से जुड़ी Permissions (Release Merged Manifest)

*(स्रोत: `app/build/outputs/logs/manifest-merger-release-report.txt`)*

| Permission | कहाँ से आई (सटीक लाइब्रेरी) | क्यों आती है | अस्वीकार/न मिलने पर व्यवहार | हटाएँ या रखें? |
|---|---|---|---|---|
| `com.android.vending.BILLING` | `com.android.billingclient:billing-ktx:7.1.1` (`L714`) व `billing:7.1.1` (`L715`) | स्कूल सब्सक्रिप्शन और ट्रांसपोर्ट GPS स्लॉट खरीद (`PlayBillingManager.kt`) | केवल पेड अपग्रेड प्रवाह नहीं चलेगा | **रखें** (Google Play Billing के लिए अनिवार्य) |
| `android.permission.USE_BIOMETRIC` | `androidx.biometric:biometric:1.1.0` (`L882`) | वैकल्पिक ऐप लॉक (`BiometricLockAuthenticator.kt`) | यदि डिवाइस पर बायोमेट्रिक न हो तो लॉक फ़ीचर ऑफ़/पिन फ़ॉलबैक पर चलता है | **रखें** (यूज़र सेटिंग से नियंत्रित ऐप लॉक) |
| `android.permission.USE_FINGERPRINT` | `androidx.biometric:biometric:1.1.0` (`L886`) | पुराने Android (API 24–27) पर फ़िंगरप्रिंट लॉक | केवल पुराने फ़ोनों के लिए संगतता | **रखें** (Biometric लाइब्रेरी की आवश्यक संगतता) |
| `android.permission.ACCESS_ADSERVICES_AD_ID` | `com.google.android.gms:play-services-ads-lite:23.6.0` (`L960`) | Android Privacy Sandbox विज्ञापन ID | AdMob फ़ॉलबैक पर चलता है | **रखें** (यदि AdMob चालू है) — Play Data Safety में घोषित करें `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]` |
| `android.permission.ACCESS_ADSERVICES_ATTRIBUTION` | `com.google.android.gms:play-services-ads-lite:23.6.0` (`L964`) | AdMob विज्ञापन एट्रिब्यूशन (Privacy Sandbox) | AdMob एट्रिब्यूशन सीमित | **रखें** (यदि AdMob चालू है) |
| `android.permission.ACCESS_ADSERVICES_TOPICS` | `com.google.android.gms:play-services-ads-lite:23.6.0` (`L968`) | AdMob Topics API (Privacy Sandbox) | केवल गैर-Topics विज्ञापन | **रखें या मूल्यांकन करें** — यदि गैर-व्यक्तिगत विज्ञापन ही चाहिए तो AdMob गाइड के अनुसार `tools:node="remove"` पर विचार कर सकते हैं `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]` |
| `com.google.android.providers.gsf.permission.READ_GSERVICES` | `com.google.android.recaptcha:recaptcha:18.6.1` (`L1091`) | Firebase Auth / App Check reCAPTCHA सत्यापन | reCAPTCHA चैलेंज प्रभावित हो सकता है | **रखें** (Firebase Auth की transitive आवश्यकता) |
| `android.permission.WAKE_LOCK` | `com.google.firebase:firebase-iid:21.1.0` (`L1109`), `work-runtime:2.7.0`, `play-services-cloud-messaging:16.0.0`, `play-services-measurement-sdk-api:20.1.2` | पृष्ठभूमि कार्य व टोकन/इवेंट डिलीवरी | बैकग्राउंड कार्य देरी से चल सकते हैं | **हटाएँ नहीं** (Firebase/WorkManager की मानक अनुमति) |
| `com.google.android.c2dm.permission.RECEIVE` | `com.google.firebase:firebase-iid:21.1.0` (`L1119`), `play-services-cloud-messaging:16.0.0` | पुरानी Firebase IID/messaging लाइब्रेरी संगतता | ऐप सीधे FCM संदेश नहीं भेजता; Firebase transitive dependency से आती है | भविष्य में यदि FCM उपयोग न हो तो dependency ट्री की जाँच कर सकते हैं *(अभी बिना टेस्ट किए हटाने की सलाह नहीं)* |
| `android.permission.FOREGROUND_SERVICE` | `androidx.work:work-runtime:2.7.0` (`L1161`) | `play-services-ads-lite` / WorkManager बैकग्राउंड शेड्यूलर | **ध्यान दें:** ऐप स्वयं कोई foreground service नहीं चलाता (`startForeground` = `0` कॉल)। फिर भी Google Play Console में **Foreground service** पर सवाल आए तो स्पष्ट करें कि यह `androidx.work:work-runtime:2.7.0` की transitive permission है और Android 14+ पर `foregroundServiceType` वाले हमारे अपने सेवाएँ नहीं हैं। | **जाँच योग्य (रिव्यू):** भविष्य में चाहें तो `tools:node="remove"` का असर टेस्ट के बाद परखें *(इस task में manifest नहीं बदला गया)* `[OWNER TO CONFIRM — Play Console / वकील-CA से पूछें]` |
| `com.vivek.schoolreportcard.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `androidx.core:core:1.18.0` (`L1425`, `protectionLevel="signature"`) | Android 13+/14+ में डायनेमिक ब्रॉडकास्ट सुरक्षा | केवल ऐप के अपने signature तक सीमित | **रखें** (AndroidX सुरक्षा आवश्यकता) |

## 4. Merged Release Manifest में सत्यापित सुरक्षा बिंदु
- `RECEIVE_BOOT_COMPLETED`: रिपोर्ट लाइन `971–973` पर `androidx.work:work-runtime:2.7.0` से आई थी, पर `play-services-ads-lite:23.6.0` के `tools:node="remove"` से **अस्वीकृत (REJECTED)** होकर अंतिम merged release manifest से बाहर है।
- `DebugCrashInitProvider` / `DebugCrashActivity`: **अनुपस्थित** (केवल `app/src/debug/AndroidManifest.xml` में)।
- `firebase-appcheck-debug`: release classpath पर **अनुपस्थित** (केवल `firebase-appcheck-playintegrity:20.0.0`)।
- `android:debuggable`: release manifest में सेट **नहीं** है (अर्थात `false`)।
- `android:usesCleartextTraffic`: **`"false"`**।
- **Providers (release):** `androidx.core.content.FileProvider` (PDF/CSV शेयर करने के लिए, `exported="false"`), `com.google.android.gms.ads.MobileAdsInitProvider`, `com.google.firebase.provider.FirebaseInitProvider`, `androidx.startup.InitializationProvider`।

## 5. फ़ोटो / फ़ाइल चयन (Zero-Permission)
- ऐप `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` में से **कोई** permission घोषित नहीं करता।
- रिपोर्ट कार्ड व शेयर करने के लिए `FileProvider` + सिस्टम `ACTION_SEND` शेयर शीट उपयोग की जाती है।
