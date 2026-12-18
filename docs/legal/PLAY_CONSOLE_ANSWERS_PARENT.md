# Play Console answers — School Parent

App: `com.vivek.schoolparent` · Draft — pending legal review.
Sources: FACTS block for School Parent (P1–P11) verified by the owner's assistant from the
School Parent repository docs and manifest on 18 Dec 2026, plus Main repo documents
(`docs/PARENT_DATA_CONTRACT_V1.md`, `docs/PRIVACY_AND_DPDP.md`, `docs/ROLE_PERMISSION_MATRIX.md`,
`docs/KNOWN_LIMITATIONS.md`).
Every `[OWNER TO CONFIRM: ...]` needs the owner's answer before publishing.

## 1. Data Safety form

Use the Play categories exactly as listed in Play Console.

| Play category | Collected? | Shared? | Optional? | Purpose / notes |
|---|---|---|---|---|
| Location | No (by the app) | No (by the app) | n/a | The Parent app manifest has no location permission. The parent's phone GPS is never collected. Bus location shown to a parent comes from the school's bus data (`busLive`) only for children linked to that parent. Note: the ads SDK (AdMob) can process approximate location derived from the IP address (see Device or other IDs). `[OWNER TO CONFIRM: Play Data Safety treatment of IP-derived approximate location processed by the ads SDK — lawyer]` |
| Personal info — Name | Yes | No | No | Name (`displayName`) from Google Sign-In (Firebase Auth). |
| Personal info — Email address | Yes | No | No | Email address from Google Sign-In (Firebase Auth). |
| Personal info — User IDs | Yes | No | No | Firebase UID, and the school's student/parent link identifiers. |
| Financial info | Yes (read-only summary) | No | No | The parent reads the linked child's fee receipt summary (dues, pending months, last 10 receipts). The app has no online fee payment ("No Online Payments"). Payments are handled by the school, not the app. |
| Health and fitness | No | No | n/a | No health data is shown or collected. |
| Messages | No | No | n/a | No in-app messaging, SMS or email sending. No push notifications (no FCM in the Parent docs). |
| Photos and videos | Yes (read-only) | No | No | The child's optional photo from the school summary, unless photo consent is withdrawn. No camera or gallery upload permission in the manifest. |
| Audio | No | No | n/a | No microphone permission and no audio feature. |
| Files and docs | No | No | n/a | No storage permission and no file upload or download by the app. |
| Calendar | No | No | n/a | School calendar items are school-entered text. No device calendar access. |
| Contacts | No | No | n/a | No contacts permission. |
| App activity | Yes (in-app actions) | No | No | Read-notice markers and homework "done" ticks stay only on the device and are never uploaded. The only server write is the guardian link (the parent's UID added to `guardianUids`). Other device-only items: theme/language, App Lock setting, first-run tips flag, cached summary state. |
| Web browsing | No | No | n/a | No browsing history collected. |
| App info and performance — Crash logs | Yes | No | Yes | Firebase Crashlytics in release builds; parent can switch it OFF in Profile → Share crash reports (default ON in release, OFF in debug). Automatic crash traces. App-level strings are scrubbed (no email, name, phone, child names, school names, document contents). Kept up to 90 days. Processed by Google Firebase Crashlytics as processor. |
| App info and performance — Diagnostics | Yes | No | Yes | Crashlytics diagnostics: device information and an installation identifier, under the same Profile → Share crash reports switch. |
| Device or other IDs | Yes | Yes — with Google (AdMob/UMP) for ads | No while ads are on; Crashlytics can be switched OFF | 1) Android advertising ID processed by Google AdMob + Google UMP for ads only, and only after consent where required. Ads are off when remote flag `ads_enabled_parent` is false, when release AdMob IDs are empty, or when UMP does not allow ad requests. 2) Crashlytics installation identifier. The ads SDK also processes approximate location derived from the IP address, ad interaction events and ads SDK diagnostics. |
| Data encrypted in transit | Yes | — | — | HTTPS only; cleartext traffic is disabled. |
| Data deletion | Yes | — | — | In-app: Profile & Settings → Account & Legal → Delete Account & Data. Web: `legal-site/account-deletion.html`. Email: `vivekvishawkarma10@gmail.com` with subject "Delete School Parent Account". |

### Ads note (AdMob + UMP)
- Ad formats: banner, interstitial and app-open (startup) ads only. No rewarded ads. No native ads.
- Ads are off when remote flag `ads_enabled_parent` is false, when release AdMob IDs are empty, or when Google UMP does not allow ad requests.
- Device or other IDs (advertising ID) are shared with Google for ads only, and only after consent where consent is required.
- Approximate location (IP-derived) is processed by the ads SDK.

### Crash reporting note (Crashlytics)
- Release builds only; the parent can switch it off in Profile → Share crash reports (default ON in release, OFF in debug).
- Declare "Crash logs", "Diagnostics" and "Device or other IDs" in Data Safety.
- Also collects automatic crash traces, device information and an installation identifier. App-level strings are scrubbed.

### Deletion note
1. Profile & Settings → Account & Legal → Delete Account & Data.
2. Tick the confirmation checkbox and confirm in the dialog.
3. The app removes the parent's UID from `guardianUids` on every linked child summary.
4. The app deletes the Firebase Auth user (asks for Google re-sign-in if Firebase requires it).
5. The app clears all local data on the device.
6. If unlinking fails or the phone is offline, deletion stops without deleting the login, so the parent can retry.
7. The school's own records (enrolment, attendance, fee ledger/receipts, marks, notices, homework) are not removed; the parent contacts the school office.
8. Email route: from the registered Google email address, subject "Delete School Parent Account". Processing time: `[OWNER TO CONFIRM: SLA for School Parent email deletion requests, lawyer/CA]`.

## 2. App content

### Target audience and children
- Audience: parents and guardians (adults). Entry is through a school link code.
- The app shows data of children (only the linked child).
- `[OWNER TO CONFIRM: Families Policy applicability — lawyer]`
- Children's consent is handled by the school as Data Fiduciary.

### Ads declaration
- Ads: **Yes**. Google AdMob with Google UMP consent; banner, interstitial and app-open (startup) only; no rewarded or native ads.
- Off when `ads_enabled_parent` is false, when release AdMob IDs are empty, or when UMP does not allow ad requests.

### Permissions table

| Permission | Source | Justification |
|---|---|---|
| `android.permission.INTERNET` | School Parent manifest (P1) | Google Sign-In and reading the linked child's summary from Firebase. |
| `android.permission.ACCESS_NETWORK_STATE` | School Parent manifest (P1) | Check whether internet is available. |
| `com.google.android.gms.permission.AD_ID` | School Parent manifest (P1) | AdMob advertising ID for ads, after consent where required. |

No location, camera, microphone, contacts, SMS, calendar or storage permission is declared. The parent's phone GPS is never collected.

### Foreground-service-location declaration
- Not applicable to School Parent. The Parent app has no location permission and no location foreground service. The declaration applies to School Transport; see `PLAY_CONSOLE_ANSWERS_TRANSPORT.md`.

### Security and config notes
- HTTPS only (cleartext disabled), Android Auto Backup disabled.
- Optional App Lock (biometric or device credential) and screenshot blocking (`FLAG_SECURE`) while App Lock is on.
- Remote Config flags: `bus_live_enabled_parent` (default false), `bus_contract_v11_enabled_parent` (default false), `ads_enabled_parent`.
- Firebase App Check is integrated. Enforcement in the Firebase console is OFF until all three apps ship App Check.

## 3. Store listing checklist
- Short/long description: `[OWNER TO CONFIRM: provide Parent store listing text]`.
- Icon 512 × 512 px, feature graphic 1024 × 500 px, phone screenshots min 2 — list only.
- `[OWNER TO CONFIRM: final app title, short description and screenshots ready for submission]`.

## 4. URLs
- Privacy policy URL: `[OWNER TO CONFIRM: https://<your-host>/privacy-policy.html]`
- Account deletion URL: `[OWNER TO CONFIRM: https://<your-host>/account-deletion.html]`
- Support URL: `[OWNER TO CONFIRM: https://<your-host>/support.html]` — email vivekvishawkarma10@gmail.com

## 5. Pre-launch checklist
- [ ] `bus_live_enabled_parent` stays `false` at launch (default is `false`).
- [ ] `bus_contract_v11_enabled_parent` stays `false` at launch (default is `false`).
- [ ] `ads_enabled_parent` checked before release.
- [ ] App Check: enforcement stays OFF in the Firebase console until all three apps ship App Check.
- [ ] Firestore rules deployed and allow parent reads only for own `guardianUids`.
- [ ] Crashlytics switch visible as Profile → Share crash reports.
- [ ] Legal pages hosted and Play Console Data Safety filled from this file.

## हिंदी सारांश
School Parent ऐप का Play Console जवाबों का ड्राफ़्ट (18 दिसंबर 2026 को दिए गए तथ्यों पर)।
साइन-इन Google से (Firebase Auth); नाम, ईमेल, UID और स्कूल के लिंक पहचानकर्ता लिए जाते हैं।
अभिभावक का फोन GPS कभी नहीं लिया जाता। अनुमतियाँ केवल INTERNET, ACCESS_NETWORK_STATE और AD_ID।
विज्ञापन AdMob + UMP से केवल बैनर, इंटरस्टिशियल और ऐप-ओपन; `ads_enabled_parent` false होने, AdMob ID खाली होने या UMP अनुमति न देने पर बंद। विज्ञापन ID (Device or other IDs) Google को केवल विज्ञापन के लिए, सहमति के बाद।
Crashlytics रिलीज़ में; Profile → Share crash reports से बंद। खाता हटाना: Profile & Settings → Account & Legal → Delete Account & Data।
Data Safety में Crash logs, Diagnostics और Device or other IDs ज़रूर भरें। Families Policy `[OWNER TO CONFIRM — lawyer]`।
