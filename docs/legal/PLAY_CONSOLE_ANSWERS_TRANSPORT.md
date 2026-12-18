# Play Console answers — School Transport

App: `com.vivek.schooltransport` · Draft — pending legal review.
Sources: `docs/DRIVER_DATA_CONTRACT_V1.md`, `docs/TRANSPORT_PLAN.md`, `docs/PRIVACY_AND_DPDP.md`,
`docs/ADS_POLICY_AND_PLACEMENTS.md`, `docs/ROLE_PERMISSION_MATRIX.md`, `docs/KNOWN_LIMITATIONS.md`.
**The School Transport source and manifest are in a separate repository.** App-specific facts are
marked `[OWNER TO CONFIRM: ...]`.

## 1. Data Safety form

| Play category | Collected? | Shared? | Optional? | Purpose / notes |
|---|---|---|---|---|
| Location | Yes — precise location, only during a driver-started RUNNING trip | Yes — with the school and linked parents of active students on that bus | No | Live bus location (`busLive`: lat, lng, accuracy, optional speed, heading, next stop, status, reason). One current record per bus, overwritten; coordinates removed when trip ends; no history. `[OWNER TO CONFIRM: confirm foreground-only, no background location permission, visible ongoing notification; this repo documents Main app manifest only]` |
| Personal info | Yes | No | No | Driver/helper account (Firebase Auth email, UID, name), plus read access to student names, class, section, roll on linked bus. |
| Financial info | No | No | n/a | No fee or payment data in Transport app. Plan status fields only. |
| Health & fitness | No | No | n/a | No health data. |
| Messages | No | No | n/a | No messaging; no push notifications in docs. |
| Photos & videos | Yes (read-only) | No | No | Sees student photo on linked bus unless photo consent is withdrawn. `[OWNER TO CONFIRM: confirm no camera/gallery upload permission in Transport app]` |
| Audio | No | No | n/a | No audio feature in docs. |
| Files & docs | No | No | n/a | Vehicle document expiry dates only (insurance, fitness, PUC, permit); no document numbers or files. |
| Calendar | No | No | n/a | No calendar access. |
| Contacts | No | No | n/a | `[OWNER TO CONFIRM: confirm Transport app does not use contacts]` |
| App activity | Yes | No | No | Boarding marks (opaque child key, status, timestamps) and trip summaries (counts, stop times, distance, ping count; no coordinates, no names). Expire about 8 days (cap 10 days). |
| Web browsing | No | No | n/a | Not described. |
| App info & performance | `[OWNER TO CONFIRM: whether the Transport app includes Crashlytics, Analytics or other SDKs; not documented in this repository]` | `[OWNER TO CONFIRM]` | `[OWNER TO CONFIRM]` | — |
| Device or other IDs | Yes (Firebase installation ID); ads ID `[OWNER TO CONFIRM: whether AdMob is in the Transport app]` | No | No | Ads shown for free/over-limit vehicles; no ads on paid slot (`adsRequired` field). |
| Data encrypted in transit | Yes | — | — | Firebase TLS/HTTPS. `[OWNER TO CONFIRM: confirm all Transport traffic is HTTPS]` |
| Users can request deletion | Yes | — | — | Self-unlink from bus in app (removes UID from `busSummaries.driverUids`); email `vivekvishawkarma10@gmail.com`; in-app account delete path `[OWNER TO CONFIRM: in-app account deletion path for School Transport]`. |

## 2. App content

### Target audience and children
- Audience: drivers and helpers approved by the school Owner (adults).
- App shows children's names, class, section, roll and optional photo for the linked bus. `[OWNER TO CONFIRM: Families policy review needed; adults use the app but it displays student data]`.

### Ads declaration
- Ads: **Yes** for vehicles on free or over-limit plan; **No** for vehicles with a paid slot. `[OWNER TO CONFIRM: confirm ad SDK and consent flow in the Transport app]`.

### Foreground-service-location declaration text
> School Transport uses the device's precise location only while the driver has started a trip and the trip is running. The app writes the bus's current position (latitude, longitude, accuracy) to the school's database so the school and linked parents of students on that bus can see the live bus status. Location is collected in the foreground only; there is no background location access. An ongoing visible notification tells the driver that location sharing is active, and sharing stops when the driver ends the trip.

`[OWNER TO CONFIRM: paste exact wording requirements from Play Console; confirm the ongoing notification text and that no background-location permission is requested]`.

### Permissions table

| Permission | Source | Justification |
|---|---|---|
| `INTERNET` | expected for Firebase `[OWNER TO CONFIRM: confirm from Transport manifest]` | Sign-in, read bus summary, write location and boarding marks. |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | expected for live bus location `[OWNER TO CONFIRM: confirm from Transport manifest]` | Bus location during a driver-started trip for the linked bus only. |
| `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION` | `[OWNER TO CONFIRM: confirm from Transport manifest]` | Run location updates while a trip is running with a visible notification. |
| `POST_NOTIFICATIONS` | `[OWNER TO CONFIRM: confirm from Transport manifest]` | Show the ongoing trip notification. |
| `[OWNER TO CONFIRM: full Transport manifest permission list]` | Transport repo | — |

## 3. Store listing checklist
- Short/long description: source text `[OWNER TO CONFIRM: provide Transport listing text]`.
- Icon 512 × 512 px, feature graphic 1024 × 500 px, phone screenshots min 2 — list only.
- `[OWNER TO CONFIRM: confirm whether a demo login or video is needed for Play review of the driver app]`.

## 4. URLs
- Privacy policy URL: `[OWNER TO CONFIRM: https://<your-host>/privacy-policy.html]`
- Account deletion URL: `[OWNER TO CONFIRM: https://<your-host>/account-deletion.html]`
- Support URL: `[OWNER TO CONFIRM: https://<your-host>/support.html]` — email vivekvishawkarma10@gmail.com

## 5. Pre-launch checklist
- [ ] `bus_contract_v11_enabled*` must stay `false` at launch. `[OWNER TO CONFIRM: exact flag names and value; not found in the repository]`.
- [ ] `bus_live_enabled_parent` stays `false` at launch. `[OWNER TO CONFIRM: exact name]`.
- [ ] App Check state for Transport app `[OWNER TO CONFIRM: OFF at launch per Main app docs; confirm Transport app]`.
- [ ] Firestore TTL enabled for `childBusStatus` and `busTrips`; rules deployed.
- [ ] Transport plan document activation is manual today (Firebase Console/admin tools); `[OWNER TO CONFIRM: when transport slots move to Google Play Billing]`.
- [ ] Legal pages hosted and Play Console filled from this file.

## हिंदी सारांश
School Transport ऐप का Play Console जवाबों का ड्राफ़्ट। ड्राइवर द्वारा शुरू की गई यात्रा के दौरान ही सटीक लोकेशन ली जाती है और स्कूल तथा उस बस के जुड़े छात्रों के अभिभावकों को दिखती है; कोई बैकग्राउंड लोकेशन नहीं और कोई GPS इतिहास नहीं। बोर्डिंग मार्क और यात्रा सारांश लगभग 8 दिन (अधिकतम 10 दिन) में समाप्त होते हैं। फ्री वाहन पर विज्ञापन, पेड स्लॉट पर नहीं। अनुमतियाँ, विज्ञापन SDK और खाता हटाने का ऐप-मार्ग `[OWNER TO CONFIRM]` हैं क्योंकि Transport ऐप का सोर्स अलग रिपॉज़िटरी में है।
