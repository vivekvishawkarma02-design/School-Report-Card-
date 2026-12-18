# Play Console answers — School Parent

App: `com.vivek.schoolparent` · Draft — pending legal review.
Sources: `docs/PARENT_DATA_CONTRACT_V1.md`, `docs/PRIVACY_AND_DPDP.md`, `docs/ROLE_PERMISSION_MATRIX.md`,
`docs/ADS_POLICY_AND_PLACEMENTS.md`, `docs/KNOWN_LIMITATIONS.md`.
**The School Parent source code and manifest are in a separate repository.** App-specific facts not in
this repo are marked `[OWNER TO CONFIRM: ...]`.

## 1. Data Safety form

| Play category | Collected? | Shared? | Optional? | Purpose / notes |
|---|---|---|---|---|
| Location | No (app reads school bus status text; no device location) | No | n/a | Device location is not in the Parent app docs. `[OWNER TO CONFIRM: confirm the Parent app manifest has no location permission]` |
| Personal info | Yes | No | No | Firebase Auth account (email, UID) for guardian sign-in; reads linked child's name, class, section, roll. `[OWNER TO CONFIRM: confirm exact account fields collected by the Parent app]` |
| Financial info | Yes (read-only) | No | No | Guardian views own child's fee dues, pending months and last 10 receipts. No payment is taken in the app. |
| Health & fitness | No | No | n/a | No health data exposed to parents. |
| Messages | No | No | n/a | No in-app messaging or SMS; no push notifications (no FCM per docs). |
| Photos & videos | Yes (read-only) | No | No | Guardian sees the child's optional photo unless photo consent is withdrawn. `[OWNER TO CONFIRM: confirm the Parent app has no camera/gallery upload permission]` |
| Audio | No | No | n/a | No audio feature in docs. |
| Files & docs | No | No | n/a | No upload or file storage described for parents. `[OWNER TO CONFIRM: confirm whether receipts or report cards can be downloaded to device storage]` |
| Calendar | No | No | n/a | Upcoming calendar items are school-entered text; no device calendar access. |
| Contacts | No | No | n/a | No contacts access in docs. `[OWNER TO CONFIRM: confirm Parent app does not use contacts (for example for invite/share)]` |
| App activity | `[OWNER TO CONFIRM: whether the Parent app writes any app-activity or analytics events; not documented in this repository]` | No | n/a | — |
| Web browsing | No | No | n/a | No browsing history described. |
| App info & performance | `[OWNER TO CONFIRM: whether the Parent app includes Crashlytics, Analytics or other SDKs; not documented in this repository]` | `[OWNER TO CONFIRM]` | `[OWNER TO CONFIRM]` | — |
| Device or other IDs | Yes (Firebase installation ID used by Firebase SDK) | No | No | `[OWNER TO CONFIRM: confirm whether AdMob or any ads SDK is present in the Parent app]` |
| Data encrypted in transit | Yes | — | — | Firebase traffic uses TLS/HTTPS. `[OWNER TO CONFIRM: confirm all Parent app traffic is HTTPS]` |
| Users can request deletion | Yes | — | — | Unlink child in app (removes guardian UID from `guardianUids`); email `vivekvishawkarma10@gmail.com`; in-app account delete path `[OWNER TO CONFIRM: in-app account deletion path for School Parent]`. |

## 2. App content

### Target audience and children
- Audience: parents and guardians (adults). Users enter through a school link code.
- The app shows data of children (the linked child only). `[OWNER TO CONFIRM: Families policy review needed; app is used by adults but holds children's data]`.
- Children's consent is handled by the school as Data Fiduciary.

### Ads declaration
- Ads: `[OWNER TO CONFIRM: whether the School Parent app shows ads; the ADS_POLICY_AND_PLACEMENTS.md document in this repo covers Main app placements only]`.

### Permissions table

| Permission | Source | Justification |
|---|---|---|
| `INTERNET` | expected for Firebase (`[OWNER TO CONFIRM: confirm from Parent app manifest]`) | Sign-in and read child summary from Firestore. |
| `[OWNER TO CONFIRM: full permission list from the School Parent app manifest in its own repository]` | Parent repo | — |

### Foreground-service-location declaration
- Not applicable to School Parent.

## 3. Store listing checklist
- Short/long description: source text is in the Parent repo `[OWNER TO CONFIRM: provide Parent listing text]`.
- Icon 512 × 512 px, feature graphic 1024 × 500 px, phone screenshots min 2 — list only.

## 4. URLs
- Privacy policy URL: `[OWNER TO CONFIRM: https://<your-host>/privacy-policy.html]`
- Account deletion URL: `[OWNER TO CONFIRM: https://<your-host>/account-deletion.html]`
- Support URL: `[OWNER TO CONFIRM: https://<your-host>/support.html]` — email vivekvishawkarma10@gmail.com

## 5. Pre-launch checklist
- [ ] `bus_live_enabled_parent` must stay `false` at launch. `[OWNER TO CONFIRM: exact flag name and value; not found in the repository]`.
- [ ] `bus_contract_v11_enabled*` flags must stay `false` at launch. `[OWNER TO CONFIRM: exact flag names; not found in the repository]`.
- [ ] App Check state for Parent app: `[OWNER TO CONFIRM: App Check OFF for all apps at launch per Main app docs; confirm Parent app behaviour]`.
- [ ] Firestore rules deployed and allow parent reads only for own `guardianUids`.
- [ ] Legal pages hosted and Play Console Data Safety filled from this file.

## हिंदी सारांश
School Parent ऐप का Play Console जवाबों का ड्राफ़्ट। अभिभावक Firebase से साइन-इन करके लिंक कोड से जुड़े बच्चे का केवल-पढ़ने वाला सारांश देखता है। इस रिपॉज़िटरी में Parent ऐप का सोर्स नहीं है, इसलिए अनुमतियाँ, विज्ञापन, SDK और खाता हटाने का ऐप-मार्ग `[OWNER TO CONFIRM]` हैं। शेष जानकारी मुख्य ऐप के समान Firebase सुरक्षा पर आधारित है।
