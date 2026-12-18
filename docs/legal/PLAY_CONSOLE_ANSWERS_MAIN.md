# Play Console answers — School Report Card (Main app)

App: `com.vivek.schoolreportcard` · Draft — pending legal review.
Sources: `docs/PRIVACY_AND_DPDP.md`, `docs/PLAY_DATA_SAFETY.md`, `docs/PLAY_DATA_DELETION.md`,
`docs/ADS_POLICY_AND_PLACEMENTS.md`, `docs/PLAY_STORE_LISTING.md`, `docs/ROLE_PERMISSION_MATRIX.md`,
`docs/KNOWN_LIMITATIONS.md`, `app/src/main/java/com/example/domain/LegalConfig.kt`.
Every `[OWNER TO CONFIRM: ...]` needs the owner's answer before publishing.

## 1. Data Safety form

| Play category | Collected? | Shared? | Optional? | Purpose / notes |
|---|---|---|---|---|
| Location | No | No | n/a | Main app declares no location permission and has no GPS collection. Transport live location is in the Transport app only. |
| Personal info (name, email, phone, address, DOB) | Yes | No | No for staff account (name, email; phone optional) | Login, role-based access, audit log. Student/guardian details are entered by school staff for school records. |
| Financial info (fee records, cash book, salary) | Yes | No | No | School fee receipts, fee structures, cash book and staff salary are stored in the school workspace. Payments for subscriptions are handled by Google Play; the app does not store card, UPI or bank details. |
| Health & fitness | No | No | n/a | No health data field in the docs. `[OWNER TO CONFIRM: confirm no medical or health notes are stored in student profiles]` |
| Messages | No | No | n/a | No in-app messaging, SMS or email sending. |
| Photos & videos | Yes | No | Yes | Optional student/staff photo thumbnails under 150 KB picked with the Android Photo Picker. No camera permission. |
| Audio | No | No | n/a | No microphone permission or audio recording. |
| Files & docs | Yes | No | Yes | Exports and backups the user creates (PDF report cards, CSV/JSON backups) and document checklist status/notes (no file copies stored in the app). |
| Calendar | No | No | n/a | Calendar items are school-entered text, not device calendar. |
| Contacts | No | No | n/a | No contacts permission. |
| App activity | Yes | No | No | Audit log entries (user ID, staff name, timestamp, change summary) and local masked error log (last 20 entries). No Firebase Analytics events. |
| Web browsing | No | No | n/a | No browsing history collected. |
| App info & performance | Yes | No | Yes (Crashlytics can be turned OFF in Settings) | Firebase Crashlytics: scrubbed crash stack traces, device/OS info, Crashlytics installation ID and non-personal context keys. Kept up to 90 days. Firebase Remote Config reads switches; App Check uses Play Integrity when enabled. |
| Device or other IDs | Yes | No | No | Android advertising ID (AdMob/UMP) on FREE organisations only, after first 24 hours from install; Crashlytics installation ID when crash reports are ON. |
| Data encrypted in transit | Yes | — | — | All traffic uses TLS/HTTPS (Firebase Authentication, Firestore, AdMob, Crashlytics). |
| Users can request deletion | Yes | — | — | In-app: Manage → Settings → Account → Delete My Account. Web: legal-site/account-deletion.html. Email route: vivekvishawkarma10@gmail.com. |
| No ad targeting on children's data | Yes | — | — | AdMob requests set child-directed treatment to false, max ad content rating General; no school or student data is sent to AdMob. |

Notes: `[OWNER TO CONFIRM: confirm Data Safety declarations for Google Play's console after checking Google's current AdMob/Crashlytics data-collection guidance]`.

## 2. App content

### Target audience and children
- Main app is for adults 18+ (school owners, principals, office staff, teachers).
- `[OWNER TO CONFIRM: review whether schools using the app for children's records triggers Google Play Families policy review; the app is not directed at children but stores student data]`.
- Each school is the Data Fiduciary for student records; the school handles parent/guardian consent under the DPDP Act, 2023.

### Ads declaration
- Ads: **Yes**. Google Mobile Ads (AdMob) with UMP consent; shown only on FREE organisations after first 24 hours from install. Paid, 7-day trial and grace-period organisations see no ads.
- Ads consent can be changed in Settings → Privacy and ad choices. Rewarded ads are voluntary.

### Permissions table

| Permission | Source | User-facing justification |
|---|---|---|
| `android.permission.INTERNET` | Main app manifest (docs/PRIVACY_AND_DPDP.md) | Needed to sign in and sync school data with Firebase and to load ads. |
| `android.permission.ACCESS_NETWORK_STATE` | Main app manifest | Checks whether internet is available so offline mode works and sync starts when the connection returns. |
| `com.google.android.gms.permission.AD_ID` | Main app manifest (ads SDK) | Used by AdMob on FREE organisations to serve ads and measure ad performance. |

No location, camera, microphone, contacts, SMS or storage permissions are declared in the Main app.

### Foreground-service-location declaration
- Not applicable to the Main app. This declaration applies to School Transport; see `PLAY_CONSOLE_ANSWERS_TRANSPORT.md`.

## 3. Store listing checklist
- Short description and full description: copy from `docs/PLAY_STORE_LISTING.md` (do not rewrite facts).
- App icon: 512 × 512 px PNG (list only; do not generate here).
- Feature graphic: 1024 × 500 px PNG/JPG.
- Phone screenshots: at least 2 (up to 8), 16:9 or 9:16.
- `[OWNER TO CONFIRM: final app title, short description and screenshot content ready for submission]`.

## 4. URLs (Play Console fields)
- Privacy policy URL: `[OWNER TO CONFIRM: https://<your-host>/privacy-policy.html]`
- Account deletion URL: `[OWNER TO CONFIRM: https://<your-host>/account-deletion.html]`
- Support URL / email: `[OWNER TO CONFIRM: https://<your-host>/support.html]` and vivekvishawkarma10@gmail.com
- Hosting steps: see `docs/legal/HOSTING_GUIDE.md`. Build properties: `LEGAL_PRIVACY_POLICY_URL`, `LEGAL_DELETE_ACCOUNT_URL`, `LEGAL_SUPPORT_URL` (named in `domain/LegalConfig.kt`; do not edit build files in this task).

## 5. Pre-launch checklist
- [ ] Firebase App Check: client is ready but OFF by default (`app_check_enabled=false`). `[OWNER TO CONFIRM: keep OFF at launch or turn ON and register Play Integrity for all three apps; console enforcement stays off until verified]`.
- [ ] Remote Config flag `plan_gating_enabled` must stay `false` at launch. `[OWNER TO CONFIRM: exact flag name and current value in Remote Config; this name was not found in the repository documents or source at the time of writing]`.
- [ ] Remote Config flag `bus_live_enabled_parent` must stay `false` at launch. `[OWNER TO CONFIRM: exact flag name and current value in Remote Config; not found in the repository]`.
- [ ] Remote Config flags `bus_contract_v11_enabled*` must stay `false` at launch. `[OWNER TO CONFIRM: exact flag names and values in Remote Config; not found in the repository]`.
- [ ] Firestore security rules deployed for the named database. `[OWNER TO CONFIRM: confirm latest firestore.rules are deployed before release]`.
- [ ] Firestore time-to-live policies enabled for `childBusStatus` and `busTrips` (about 8 days, capped at 10 days). `[OWNER TO CONFIRM: confirm TTL fields are enabled in Firebase console]`.
- [ ] Legal pages hosted at final HTTPS URLs and the three `LEGAL_*` build properties set.
- [ ] Play Console Data Safety, App content and store listing filled from this file.
- [ ] Lawyer and CA have reviewed `legal-site/`.

## हिंदी सारांश
School Report Card मुख्य ऐप के Play Console जवाबों का ड्राफ़्ट। खाता और स्कूल डेटा Firebase में रहता है, ट्रैफ़िक TLS से जाता है। विज्ञापन केवल FREE संगठनों को पहले 24 घंटे बाद, Crashlytics सेटिंग बंद करने पर बंद। अनुमतियाँ केवल INTERNET, ACCESS_NETWORK_STATE और AD_ID। कंपनी का नाम, पता, होस्टिंग URL, App Check और Remote Config फ़्लैग जैसी बातें `[OWNER TO CONFIRM]` हैं ― मालिक और वकील/CA की समीक्षा के बाद भरें।
