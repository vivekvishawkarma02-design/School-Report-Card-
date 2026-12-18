# Play Console answers — School Transport

App: `com.vivek.schooltransport` · Draft — pending legal review.
Sources: FACTS block for School Transport (T1–T12) verified by the owner's assistant from the
School Transport repository docs and manifest on 18 Dec 2026, plus Main repo documents
(`docs/DRIVER_DATA_CONTRACT_V1.md`, `docs/TRANSPORT_PLAN.md`, `docs/PRIVACY_AND_DPDP.md`,
`docs/ROLE_PERMISSION_MATRIX.md`, `docs/KNOWN_LIMITATIONS.md`).
Every `[OWNER TO CONFIRM: ...]` needs the owner's answer before publishing.

Note (T12): the Transport app is not yet registered in Firebase with its SHA fingerprints (owner action). Do not put fingerprints or any key in any document.

## 1. Data Safety form

Use the Play categories exactly as listed in Play Console.

| Play category | Collected? | Shared? | Optional? | Purpose / notes |
|---|---|---|---|---|
| Location — Precise location | Yes | Yes — with the school and the parents of students on that bus (viewer allow-list) | No on GPS-enabled trips; the driver starts each trip | Collected only on GPS-enabled trips, only after the driver taps Start, through a foreground service of type "location" (`BusTripForegroundService`) with a persistent notification "Trip running — Stop". Purpose: App functionality. User-initiated. Not stored as history: one live record per bus (`busLive/{busKey}`) is overwritten, and coordinates are removed when the trip ends. Manual-mode (free) vehicles do not write live location. `[OWNER TO CONFIRM: Play Data Safety treatment of IP-derived approximate location processed by the ads SDK — lawyer]` |
| Location — Approximate location | No (by the app) | No (by the app) | n/a | The ads SDK can process approximate location derived from the IP address (see Device or other IDs). |
| Personal info — Name | Yes | No | No | Name from Google Sign-In (Firebase Auth). |
| Personal info — Email address | Yes | No | No | Email address from Google Sign-In (Firebase Auth). |
| Personal info — User IDs | Yes | No | No | Firebase UID. |
| Personal info — Phone number | Yes | Yes — with the school administrator the driver asks to join | Yes | Optional phone number in the driver join form, entered by the driver. |
| Financial info | No | No | n/a | No fee or payment data in the Transport app. Plan status fields only. |
| Health and fitness | No | No | n/a | No health data. |
| Messages | No | No | n/a | No messaging. No SMS or email sending. No push notifications in docs (POST_NOTIFICATIONS is only for the ongoing trip notification). |
| Photos and videos | Yes (read-only) | No | No | The app reads the optional child photo URL from the school-published bus roster, unless photo consent is withdrawn. No camera, microphone or storage permission in the manifest. |
| Audio | No | No | n/a | No microphone permission and no audio feature. |
| Files and docs | No | No | n/a | Reads driver-document expiry dates only (insurance, fitness, PUC, permit); no document numbers and no files. |
| Calendar | No | No | n/a | No calendar access. |
| Contacts | No | No | n/a | No contacts permission. |
| App activity | Yes | Yes — with the school; boarding status also with that child's authorised guardians | No | Driver-marked boarding/drop/absent status with timestamps and stop order (`childBusStatus`, expires after 8 days). One trip summary per finished trip (`busTrips`: start/end time, distance, stop arrival times, attendance counts; expires after 8 days). Live bus status and optional fixed status code with a fixed reason code (no free text). |
| Web browsing | No | No | n/a | No browsing history collected. |
| App info and performance — Crash logs | Yes | No | Yes | Firebase Crashlytics in release builds; the driver can switch it OFF in Settings → Crash reports. Automatic crash traces. Kept up to 90 days. Processed by Google Firebase Crashlytics as processor. |
| App info and performance — Diagnostics | Yes | No | Yes | Crashlytics diagnostics: device information and an installation identifier, under the same Settings → Crash reports switch. A local masked log of the last 20 errors stays only on the phone; it is shared only if the driver taps "Report a problem"; it is cleared on sign-out and account deletion. |
| Device or other IDs | Yes | Yes — with Google (AdMob/UMP) for ads | No while ads are on; Crashlytics can be switched OFF | 1) Android advertising ID processed by Google AdMob + Google UMP, only for vehicles on the free or over-limit plan and only when remote flag `plan_gating_enabled` is true; never for paid vehicles; never on sign-in, join, trip consent, running trip, boarding during an active trip or the deletion screen; child-safe ad request configuration. 2) Crashlytics installation identifier. The ads SDK also processes approximate location derived from the IP address, ad interaction events and ads SDK diagnostics. |
| Data encrypted in transit | Yes | — | — | HTTPS only. Android Auto Backup is disabled. |
| Data deletion | Yes | — | — | In-app: Settings → Delete my account. Web: `legal-site/account-deletion.html`. Email: `vivekvishawkarma10@gmail.com`. School membership records are managed by the school ("To leave, ask your school"). |

### Ads note (AdMob + UMP)
- Only for vehicles on the free or over-limit plan, and only when remote flag `plan_gating_enabled` is true. Never for paid vehicles.
- Never on sign-in, the join screen, the trip consent screen, a running trip, boarding during an active trip, or the deletion screen.
- Child-safe ad request configuration.
- Device or other IDs (advertising ID) shared with Google for ads only, and only after consent where consent is required. Approximate location (IP-derived) is processed by the ads SDK.
- Remote flag `ads_enabled_transport` is also read for transport ads.

### Crash reporting note (Crashlytics)
- Release builds only; the driver can switch it off in Settings → Crash reports.
- Declare "Crash logs", "Diagnostics" and "Device or other IDs" in Data Safety.
- Also collects automatic crash traces, device information and an installation identifier.
- Local masked log of the last 20 errors: on the phone only; shared only if the driver taps "Report a problem"; cleared on sign-out and account deletion.

### Deletion note
1. Settings → Delete my account.
2. Ends any running trip, cancels pending school join requests, unlinks assigned buses.
3. Deletes the Firebase Auth user (asks for Google re-auth if Firebase requires it).
4. Wipes all local data on the phone, including the local masked error log.
5. School membership records are managed by the school ("To leave, ask your school"). Bus summaries, boarding marks and trip summaries belong to the school; `childBusStatus` and `busTrips` expire after about 8 days (capped at 10 days) once Firestore time-to-live is enabled.

## 2. App content

### Target audience and children
- Audience: drivers and helpers approved by the school Owner (adults).
- The app reads the school-published bus roster (child name, class, section, optional roll number, optional photo URL). It never includes parent phone numbers or home addresses.
- `[OWNER TO CONFIRM: Families Policy applicability — lawyer]`

### Ads declaration
- Ads: **Yes** for vehicles on the free or over-limit plan, and only when remote flag `plan_gating_enabled` is true; **No** for vehicles with a paid slot.
- Google AdMob with Google UMP consent; child-safe ad request configuration.

### Foreground-service-location declaration text
> School Transport uses the device's precise location only on GPS-enabled trips, and only after the driver taps Start. The trip runs through a foreground service of type "location" (`BusTripForegroundService`) with a persistent notification: "Trip running — Stop". The app writes the bus's current position (latitude, longitude, accuracy) to the school's database (`busLive/{busKey}`) so the school and the parents of students on that bus (viewer allow-list) can see the live bus status. Location is collected only while the trip is running in the foreground; there is no background location permission and no background location collection. Sharing stops when the driver taps End trip or uses the notification action. No GPS history or trail is stored: one live record per bus is overwritten, and coordinates are removed when the trip ends. Before the location and notification permissions are asked, and before every trip start, the app shows a consent screen (`TripConsentScreen`).

`[OWNER TO CONFIRM: paste text exactly as Play Console requires; confirm the notification text "Trip running — Stop"]`.

### Permissions table (8 permissions, T1)

| Permission | Source | Justification |
|---|---|---|
| `android.permission.INTERNET` | Transport manifest (T1) | Sign-in, read bus roster, write live location, boarding marks and trip summaries. |
| `android.permission.ACCESS_NETWORK_STATE` | Transport manifest (T1) | Check whether internet is available. |
| `android.permission.ACCESS_FINE_LOCATION` | Transport manifest (T1) | Precise bus location only during a driver-started GPS-enabled trip. |
| `android.permission.ACCESS_COARSE_LOCATION` | Transport manifest (T1) | Approximate location paired with fine location for the live bus position. |
| `android.permission.FOREGROUND_SERVICE` | Transport manifest (T1) | Run the trip service while a trip is running. |
| `android.permission.FOREGROUND_SERVICE_LOCATION` | Transport manifest (T1) | Foreground service of type "location" for trip tracking. |
| `android.permission.POST_NOTIFICATIONS` | Transport manifest (T1) | Show the persistent trip notification "Trip running — Stop". |
| `com.google.android.gms.permission.AD_ID` | Transport manifest (T1) | AdMob advertising ID for ads, after consent where required. |

Not declared: `ACCESS_BACKGROUND_LOCATION`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, and any contacts, SMS, call-log, camera, microphone or storage permission.

### 5-step review-video script (foreground service location)
Record on a test device with a test school, test bus and test driver account. Show the whole screen.

1. **Prominent disclosure and consent.** Open the app, show the `TripConsentScreen` that appears before location and notification permissions and before every trip start. Show its text: what is shared (live bus location during a trip), what is not shared (no background tracking between trips, no contacts, photos or files), and how to stop.
2. **Permission grant.** Accept the consent, then grant the location and notification permissions in the Android system dialogs.
3. **Start a GPS-enabled trip.** Tap Start. The persistent notification "Trip running — Stop" appears. Show the school's live view or the Firestore `busLive` record updating with the bus position.
4. **Move and show foreground-only behaviour.** Move the device (walk or drive) and show the live position updating while the app is in the foreground with the trip notification visible. If possible, show that closing the app does not keep tracking without the trip service.
5. **Stop the trip.** Tap End trip (and show the notification action as well). The notification disappears, sharing stops, and the coordinates are removed from the live record. Show that no GPS history is kept and that the finished trip summary has no coordinates.

`[OWNER TO CONFIRM: confirm Play Console accepts this script and the demo school/bus setup for review]`.

## 3. Store listing checklist
- Short/long description: `[OWNER TO CONFIRM: provide Transport store listing text]`.
- Icon 512 × 512 px, feature graphic 1024 × 500 px, phone screenshots min 2 — list only.
- `[OWNER TO CONFIRM: confirm whether a demo login or video is needed for Play review of the driver app]`.

## 4. URLs
- Privacy policy URL: `[OWNER TO CONFIRM: https://<your-host>/privacy-policy.html]`
- Account deletion URL: `[OWNER TO CONFIRM: https://<your-host>/account-deletion.html]`
- Support URL: `[OWNER TO CONFIRM: https://<your-host>/support.html]` — email vivekvishawkarma10@gmail.com

## 5. Pre-launch checklist
- [ ] `plan_gating_enabled` must stay `false` until billing is ready.
- [ ] `bus_contract_v11_enabled` stays `false` at launch (default is `false`).
- [ ] `ads_enabled_transport` checked before release.
- [ ] App Check: enforcement stays OFF in the Firebase console until all three apps ship App Check.
- [ ] Transport app registered in Firebase with its SHA fingerprints (owner action; keep fingerprints out of every document and page).
- [ ] Firestore rules deployed; time-to-live enabled for `childBusStatus` and `busTrips`.
- [ ] Transport plan activation is manual today (Firebase Console/admin tools); `[OWNER TO CONFIRM: when transport slots move to Google Play Billing]`.
- [ ] Legal pages hosted and Play Console filled from this file.

## हिंदी सारांश
School Transport ऐप का Play Console जवाबों का ड्राफ़्ट (18 दिसंबर 2026 को दिए गए तथ्यों पर)।
सटीक लोकेशन केवल GPS-चालू यात्रा में ड्राइवर के Start दबाने के बाद, "location" प्रकार की फ़ोरग्राउंड सेवा (`BusTripForegroundService`) से ली जाती है; लगातार सूचना "Trip running — Stop" दिखती है। कोई बैकग्राउंड लोकेशन अनुमति नहीं और कोई GPS इतिहास नहीं। लोकेशन स्कूल और उस बस के छात्रों के अभिभावकों से साझा होती है।
आठ अनुमतियाँ: INTERNET, ACCESS_NETWORK_STATE, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, FOREGROUND_SERVICE, FOREGROUND_SERVICE_LOCATION, POST_NOTIFICATIONS, AD_ID।
वैकल्पिक फ़ोन नंबर ड्राइवर जॉइन फ़ॉर्म में, केवल उस स्कूल एडमिनिस्ट्रेटर से साझा जिससे ड्राइवर जुड़ना चाहता है।
विज्ञापन केवल फ्री/ओवर-लिमिट वाहनों पर, `plan_gating_enabled` true होने पर, कभी पेड वाहनों पर नहीं और कभी साइन-इन, जॉइन, सहमति, चलती यात्रा, बोर्डिंग या खाता हटाने की स्क्रीन पर नहीं।
Crashlytics Settings → Crash reports से बंद। खाता हटाना: Settings → Delete my account। Data Safety में Crash logs, Diagnostics और Device or other IDs भरें। Families Policy `[OWNER TO CONFIRM — lawyer]`।
