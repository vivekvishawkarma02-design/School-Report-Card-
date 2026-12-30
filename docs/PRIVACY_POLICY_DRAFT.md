# Privacy Policy Draft — School Report Card (`LAWYER/CA MUST APPROVE`)

> **`LAWYER/CA MUST APPROVE` — NOT LEGAL ADVICE**  
> This document is a draft operational summary mapped to actual data flows in **School Report Card** (`com.vivek.schoolreportcard`). Before publishing on Play Console or syncing to `legal-site/privacy-policy.html`, have a qualified Indian lawyer / Chartered Accountant review and finalize jurisdiction, entity name, Grievance Officer details under the DPDP Act 2023, and hosted URLs in `LegalConfig.kt`.

---

## Owner Inputs Required Before Publication

- `[LEGAL_ENTITY_NAME]` — Individual proprietor, trust, society, or registered company operating **School Report Card**.
- `[REGISTERED_CITY_STATE_INDIA]` — Registered correspondence address / jurisdiction (e.g., District & State, India).
- `[GRIEVANCE_OFFICER_NAME]` — Name/designation for DPDP Grievance Redressal contact (`vivekvishawkarma10@gmail.com` currently configured as technical support email).
- `[HOSTED_HTTPS_BASE_URL]` — Final production HTTPS domain hosting `privacy.html`, `delete-account.html`, and `support.html` (update in `app/src/main/java/com/example/domain/LegalConfig.kt`).

---

## Draft Policy Text (English)

**Last Updated:** 28 November 2026 *(update on publish date)*  
**App Name:** School Report Card (`com.vivek.schoolreportcard`)  
**Operator / Data Fiduciary (Platform Account Data):** `[LEGAL_ENTITY_NAME]`, `[REGISTERED_CITY_STATE_INDIA]`  
**Contact / Grievance Support:** `vivekvishawkarma10@gmail.com` (`[GRIEVANCE_OFFICER_NAME]`)

### 1. Audience & Role of Each School Organisation
- School Report Card is built exclusively for adult school owners, principals, office operators, and teachers (**18+ only**). It is not intended for direct use by minors.
- Each subscribing school or coaching organisation acts as the **Data Fiduciary** for student, parent, and staff academic/administrative records entered into its private organisation workspace; Google Cloud Firebase serves as our cloud data processor.

### 2. Information We Collect & Process
1. **Account & Organisation Identity:** Name, email address, optional mobile number, and Firebase User ID (`UID`) used strictly for authentication, role-based access control, and audit logging.
2. **School & Student Records Entered by Authorised Staff:** Admission details, marks, attendance, timetables, certificates, fee receipts, library loans, curriculum logs, gate passes, optional photo thumbnails (`< 150 KB` picked intentionally via Android Photo Picker), and optional transport stop/route assignments.
3. **Companion Summary Feeds (Opt-In Organisation Linking):**
   - *Parent App Summaries (`childSummaries` / `childBusStatus` / `busLive`):* Exposed strictly to verified guardian UIDs linked by active school staff (`<= 1` read-only status summary per child). Live bus location (`busLive`) stores only the current active trip's coordinates in-place and clears coordinates on trip end — no historical GPS trail is stored.
   - *Transport Driver App Summaries (`busSummaries`):* Exposed strictly to active linked `DRIVER`/`HELPER` members for their assigned bus only (`<= 60` students; zero parent/student/driver phone numbers or financial/marks records).
4. **Optional Subscriptions (Google Play Billing):** Card/UPI details are handled exclusively by Google Play; our servers store only plan status, expiry timestamps, and a one-way SHA-256 purchase token hash.
5. **Advertising & Consent (Free Organisations Only):** On organisations using the free plan (excluding the first 24 hours after install and all paid/trial organisations), Google Mobile Ads (AdMob) SDK and Google User Messaging Platform (UMP) collect Advertising ID, IP-derived coarse region, and ad interaction metrics. Ad requests disable child-directed targeting and restrict ratings to General (`G`). Zero school, student, or staff personal data is ever passed to AdMob.
6. **Optional Crash Diagnostics (Firebase Crashlytics):** Collects anonymized crash stack traces and whitelisted non-PII keys (`appVersion`, `buildType`, `screen`, `language`, `theme`, `planId`, `lockEnabled`, `role`). All logs pass through `CrashLogScrubber`, and users may disable Crashlytics anytime in **Settings**.
7. **Device Security Features:** Optional OS App Lock (`BiometricPrompt`) never leaves Android OS; optional Screenshot Protection (`FLAG_SECURE`) can be enabled in Settings.

### 3. Storage, Security & Deletion
- All network traffic uses TLS/HTTPS (`cleartextTrafficPermitted="false"`). Local OS cloud backups are disabled (`allowBackup="false"`).
- Users may delete their individual account in-app (**Settings → Account → Delete My Account**) or via `[HOSTED_HTTPS_BASE_URL]/delete-account.html`. School Owners may delete an entire organisation cleanly in-app after exporting backups.

---

## संक्षिप्त गोपनीयता सारांश (Hindi Summary — `LAWYER/CA MUST APPROVE`)

- **School Report Card** केवल वयस्क (18+) स्कूल मालिकों, प्रधानाचार्यों और शिक्षकों के लिए है।
- आपके स्कूल का डेटा केवल आपके निजी स्कूल संगठन में सुरक्षित रहता है; पासवर्ड/पिन या बायोमेट्रिक डेटा हम कभी एकत्र नहीं करते।
- मुफ्त प्लान वाले स्कूलों में 24 घंटे बाद सीमित व सुरक्षित Google विज्ञापन (केवल G-रेटिंग, बिना किसी स्कूल/छात्र डेटा के) दिख सकते हैं; पेड/ट्रायल प्लान पूरी तरह विज्ञापन-रहित हैं।
- आप किसी भी समय Settings में जाकर क्रैश रिपोर्ट बंद कर सकते हैं, स्क्रीनशॉट सुरक्षा चालू/बंद कर सकते हैं, या अपना अकाउंट व संगठन डेटा स्थायी रूप से हटा सकते हैं।
