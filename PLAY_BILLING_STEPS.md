# Google Play स्कूल प्लान (Set C) और Firebase डिप्लॉय गाइड — सरल हिन्दी में (`PLAY_BILLING_STEPS.md`)

यह गाइड आपको **केवल फोन के ब्राउज़र से** (बिना लैपटॉप/कंप्यूटर के) **N8 Google Play Billing (Set C — 4 पेड प्लान + आरंभ मुफ़्त प्लान)**, Firebase Blaze प्लान, सर्वर सत्यापन (Cloud Functions), RTDN और **"Deploy Firebase"** वर्कफ़्लो का पूरा सेटअप सही क्रम में करना सिखाती है।

> **संकेत:** जिन चरणों के आगे **`👤 [केवल आप कर सकते हैं]`** लिखा है, वे केवल आपके निजी Google / Firebase / Play Console / GitHub खाते से ही हो सकते हैं।  
> **सुरक्षा:** इस गाइड में या ऐप कोड में कोई भी निजी कुंजी / JSON / पासवर्ड कभी न लिखें।

---

## Set C प्लान संरचना (एक नज़र में)

| प्लान | सक्रिय बच्चे | डिफ़ॉल्ट मासिक (`monthly`) | डिफ़ॉल्ट वार्षिक (`yearly`, 10×) | Play Product ID |
|---|---|---|---|---|
| **आरंभ (Starter)** | 200 तक | ₹0 (मुफ़्त, विज्ञापन सहित) | ₹0 | Play प्रोडक्ट नहीं बनता |
| **विकास (Growth)** | 201–300 | ₹509 | ₹5,090 *(2 महीने मुफ़्त)* | `school_plan_vikas` |
| **उन्नति (Advance)** | 301–500 | ₹849 | ₹8,490 *(2 महीने मुफ़्त)* | `school_plan_unnati` |
| **शिखर (Peak)** | 501–1,000 | ₹1,525 | ₹15,250 *(2 महीने मुफ़्त)* | `school_plan_shikhar` |
| **असीम (Unlimited)** | 1,001+ *(असीमित)* | ₹2,499 | ₹24,990 *(2 महीने मुफ़्त)* | `school_plan_aseem` |

*(पहले से सक्रिय पुराने `school_ad_free` ग्राहक माइग्रेशन/रिन्यूअल पर भी अपने आप सपोर्ट रहेंगे, लेकिन नए ग्राहकों को केवल यही Set C प्लान दिखेंगे।)*

---

## चरण 1: Firebase प्रोजेक्ट को Blaze (Pay-as-you-go) प्लान पर अपग्रेड करें `👤 [केवल आप कर सकते हैं]`

Firebase Cloud Functions (जो Google Play से खरीद की पक्की जाँच और सक्रिय बच्चों की गिनती सर्वर पर करते हैं) केवल **Blaze प्लान** पर चलते हैं।

1. फोन के ब्राउज़र में खोलें: [https://console.firebase.google.com](https://console.firebase.google.com) और अपना प्रोजेक्ट चुनें।
2. बाएँ मेनू में **Spark plan → Upgrade** (या **Usage and billing → Details & settings → Modify plan**) पर टैप करें।
3. **Blaze (Pay as you go)** चुनें और डेबिट/क्रेडिट कार्ड (International transactions चालू) जोड़ें।
4. **मासिक बजट अलर्ट ज़रूर लगाएँ (सुरक्षा):**
   - [Google Cloud Billing → Budgets & alerts](https://console.cloud.google.com/billing/budgets) में **₹200 प्रति माह** का बजट अलर्ट सेट करें ताकि 50%, 90% और 100% पर आपको ईमेल मिल जाए।
   - छोटे/मध्यम स्कूलों के लिए मुफ्त कोटे के कारण खर्च आमतौर पर बहुत कम (₹0–₹50/माह) रहता है।

---

## चरण 2: Google Cloud में जरूरी API चालू करें और Service Account JSON बनाएँ `👤 [केवल आप कर सकते हैं]`

1. खोलें: [https://console.cloud.google.com](https://console.cloud.google.com) और अपना वही Firebase प्रोजेक्ट चुनें।
2. **APIs & Services → Library** में जाकर ये APIs **Enable** करें:
   - **Google Play Android Developer API** (`androidpublisher.googleapis.com`)
   - **Cloud Pub/Sub API** (`pubsub.googleapis.com`)
   - **Cloud Functions API**, **Cloud Build API**, **Artifact Registry API**
3. **IAM & Admin → Service Accounts → Create Service Account**:
   - नाम रखें: `firebase-play-deployer`
   - Roles दें:
     - **Firebase Admin** (`roles/firebase.admin`)
     - **Service Account User** (`roles/iam.serviceAccountUser`)
     - **Cloud Functions Developer** (`roles/cloudfunctions.developer`)
   - **Done** दबाएँ।
4. बनाए गए Service Account → **Keys → Add Key → Create new key → JSON → Create**।
   - डाउनलोड हुई `.json` फ़ाइल सुरक्षित रखें (इसे कभी Git में न डालें)।
   - इसका ईमेल पता कॉपी कर लें।

---

## चरण 3: Google Play Console में Service Account को अनुमति दें `👤 [केवल आप कर सकते हैं]`

1. खोलें: [https://play.google.com/console](https://play.google.com/console)
2. **Users and permissions → Invite new users** → ऊपर कॉपी किया Service Account ईमेल डालें।
3. **App permissions** में अपना **School Report Card** ऐप चुनें और ये अनुमतियाँ टिक करें:
   - ✅ **View app information and download bulk reports (read-only)**
   - ✅ **View financial data, orders, and cancellation survey responses**
   - ✅ **Manage orders and subscriptions**
4. **Invite user** दबाएँ। *(अनुमतियाँ सक्रिय होने में कभी-कभी 15–30 मिनट लगते हैं।)*

---

## चरण 4: Google Play Console में 4 Set C सब्सक्रिप्शन प्रोडक्ट बनाएँ `👤 [केवल आप कर सकते हैं]`

> **महत्वपूर्ण:** ऐप कोड सीधे Google Play से कीमत पढ़ता है (भारत में ₹ और विदेश में स्थानीय मुद्रा)। नीचे दी गई चारों **Product ID** और दोनों **Base Plan ID (`monthly`, `yearly`)** बिल्कुल अक्षर-ब-अक्षर एक जैसी लिखें।

पहले **Play Console → आपका ऐप → Monetize with Play → Products → Subscriptions** खोलें *(यदि मेनू बंद दिखे, तो चरण 6 के अनुसार पहले नया signed `.aab` Internal Testing में अपलोड करें)*।

अब यही चरण **4 बार** दोहराएँ — चारों प्रोडक्ट के लिए:

### 1) `school_plan_vikas` — विकास (Growth: 201–300 बच्चे)
- **Product ID:** `school_plan_vikas`
- **Name:** `School Plan Vikas (201-300 Children)`
- **Base Plan 1:** ID = `monthly` | Auto-renewing | Period = `1 month` | Grace period = `7 days` | Account hold = चालू (`30 days`) | भारत कीमत = **₹509** → **Save & Activate**
- **Base Plan 2:** ID = `yearly` | Auto-renewing | Period = `1 year` | Grace period = `7 days` | Account hold = चालू (`30 days`) | भारत कीमत = **₹5,090** → **Save & Activate**

### 2) `school_plan_unnati` — उन्नति (Advance: 301–500 बच्चे)
- **Product ID:** `school_plan_unnati`
- **Name:** `School Plan Unnati (301-500 Children)`
- **Base Plan 1:** ID = `monthly` | `1 month` | Grace `7 days` | Hold चालू | भारत कीमत = **₹849** → **Save & Activate**
- **Base Plan 2:** ID = `yearly` | `1 year` | Grace `7 days` | Hold चालू | भारत कीमत = **₹8,490** → **Save & Activate**

### 3) `school_plan_shikhar` — शिखर (Peak: 501–1,000 बच्चे)
- **Product ID:** `school_plan_shikhar`
- **Name:** `School Plan Shikhar (501-1,000 Children)`
- **Base Plan 1:** ID = `monthly` | `1 month` | Grace `7 days` | Hold चालू | भारत कीमत = **₹1,525** → **Save & Activate**
- **Base Plan 2:** ID = `yearly` | `1 year` | Grace `7 days` | Hold चालू | भारत कीमत = **₹15,250** → **Save & Activate**

### 4) `school_plan_aseem` — असीम (Unlimited: 1,001+ बच्चे)
- **Product ID:** `school_plan_aseem`
- **Name:** `School Plan Aseem (Unlimited Children)`
- **Base Plan 1:** ID = `monthly` | `1 month` | Grace `7 days` | Hold चालू | भारत कीमत = **₹2,499** → **Save & Activate**
- **Base Plan 2:** ID = `yearly` | `1 year` | Grace `7 days` | Hold चालू | भारत कीमत = **₹24,990** → **Save & Activate**

*(यदि पहले से `school_ad_free` बना है और पुराने सब्सक्राइबर उपयोग कर रहे हैं, तो उसे हटाएँ नहीं — नए ग्राहकों के लिए ऐप केवल यही 4 Set C प्रोडक्ट दिखाता है।)*

---

## चरण 5: Play Console में License Testers जोड़ें `👤 [केवल आप कर सकते हैं]`

1. Play Console (All apps) → **Settings → License testing** खोलें।
2. अपने टेस्ट फोन का Gmail पता जोड़ें, **License response = `RESPOND_NORMALLY`** चुनें और **Save changes** करें।
3. टेस्ट कार्ड से बिना पैसे कटे खरीद, तुरंत अपग्रेड, अगले रिन्यूअल से डाउनग्रेड, कैंसिल, ग्रेस पीरियड और रिफंड की जाँच हो सकेगी।

---

## चरण 6: Signed Release `.aab` को Internal Testing पर अपलोड करें `👤 [केवल आप कर सकते हैं]`

1. AI Studio में **Push to GitHub** दबाएँ।
2. GitHub पर **Actions → Build Signed Release AAB → Run workflow** चलाएँ और `.aab` डाउनलोड करें।
3. Play Console → **Testing → Internal testing → Create new release** में `.aab` अपलोड करें और **Roll out** करें।
4. **Testers** लिंक से अपने फोन में ऐप इंस्टॉल करें *(Play Billing केवल Play Store से इंस्टॉल ऐप में खुलता है)*।

---

## चरण 7: Real-Time Developer Notifications (RTDN) Pub/Sub सेटअप करें `👤 [केवल आप कर सकते हैं]`

1. खोलें: [https://console.cloud.google.com/cloudpubsub/topic/list](https://console.cloud.google.com/cloudpubsub/topic/list)
2. **Create Topic** → **Topic ID (बिल्कुल यही):** `play-billing-rtdn` → **Create**।
3. टॉपिक के **Permissions → Add Principal** में जोड़ें:
   - **Principal:** `google-play-developer-notifications@system.gserviceaccount.com`
   - **Role:** `Pub/Sub Publisher`
   - **Save**।
4. पूरा टॉपिक नाम कॉपी करें: `projects/<आपका-FIREBASE_PROJECT_ID>/topics/play-billing-rtdn`
5. Play Console → आपका ऐप → **Monetize with Play → Monetization setup → Real-time developer notifications** में पेस्ट करें → **Send test notification** → **Save changes**।

---

## चरण 8: GitHub Secrets जोड़ें `👤 [केवल आप कर सकते हैं]`

GitHub रिपॉज़िटरी में **Settings → Secrets and variables → Actions → New repository secret**:

| Secret का नाम | क्या मान (Value) डालें |
|---|---|
| `FIREBASE_PROJECT_ID` | आपका Firebase Project ID |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | चरण 2 की डाउनलोड की गई `.json` फ़ाइल का पूरा टेक्स्ट |
| `PLAY_SERVICE_ACCOUNT_JSON` | वही `.json` फ़ाइल का टेक्स्ट जिसे चरण 3 में Play Console अनुमति दी गई है |

---

## चरण 9: फोन से **"Deploy Firebase"** वर्कफ़्लो चलाएँ `👤 [केवल आप कर सकते हैं]`

1. GitHub → **Actions → Deploy Firebase → Run workflow → Run workflow** दबाएँ।
2. 2–4 मिनट में `functions/` के सभी यूनिट टेस्ट चलेंगे और `firestore.rules`, `firestore.indexes.json` तथा Cloud Functions (`verifyPurchase`, `handlePlayRtdn`, `createRewardedAdNonce`, `admobRewardedSsv`) `asia-south1` में डिप्लॉय हो जाएँगे।

---

## चरण 10: फोन पर Set C खरीद, अपग्रेड, डाउनग्रेड व रिफंड की जाँच करें `👤 [केवल आप कर सकते हैं]`

1. Internal Testing से इंस्टॉल ऐप में **School Owner** खाते से लॉगिन करें।
2. **Settings → स्कूल प्लान और विज्ञापन (School Plans)** खोलें।
3. जाँचें:
   - Google Play से चारों पेड प्लान (**विकास**, **उन्नति**, **शिखर**, **असीम**) लाइव कीमत व **"वार्षिक पर 2 महीने मुफ़्त"** बचत के साथ दिख रहे हैं।
   - किसी प्लान पर टैप करने पर पुष्टि डायलॉग (**आगे बढ़ें — Google Play**) खुलता है।
4. **खरीद (New Purchase):** Play टेस्ट कार्ड से खरीदें → तुरंत `verifyPurchase` सर्वर पर चलेगा, `ACTIVE_PAID` दिखेगा, अगली रिन्यूअल तारीख दिखेगी और स्कूल के **हर सदस्य (ओनर, शिक्षक, क्लर्क, स्टाफ)** के फोन पर सभी विज्ञापन बंद हो जाएँगे।
5. **तुरंत अपग्रेड (Upgrade):** जैसे `विकास` से `उन्नति` चुनने पर Google Play शेष अवधि समायोजित कर तुरंत नई सीमा चालू करता है और पुराना टोकन अपने आप replace हो जाता है।
6. **डाउनग्रेड नियम (Downgrade):** यदि स्कूल में सक्रिय बच्चे छोटे प्लान की सीमा से अधिक हैं (जैसे 320 बच्चे होने पर `विकास (300)`), तो डाउनग्रेड बटन बंद रहेगा। सीमा के अंदर होने पर डाउनग्रेड अगले नवीनीकरण (`DEFERRED`) से लागू होगा।
7. **ग्रेस / एक्सपायरी / रिफंड:** ग्रेस अवधि में विज्ञापन बंद रहते हैं; अवधि समाप्त या Play Console से **Refund & Revoke** होने पर RTDN तुरंत प्लान को `EXPIRED` करता है, लेकिन **पुराने छात्र, शुल्क, अंक, उपस्थिति और रिपोर्ट कार्ड 100% सुरक्षित व संपादन योग्य रहते हैं।**
8. **गैर-ओनर जाँच:** यदि शिक्षक/अन्य सदस्य Settings खोलें तो केवल `"स्कूल प्लान देखने या बदलने के लिए अपने स्कूल ओनर से कहें"` संदेश दिखेगा।
