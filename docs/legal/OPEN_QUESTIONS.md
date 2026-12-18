# Open questions for the owner (`[OWNER TO CONFIRM]` items)

Draft — pending legal review. Regenerated in LEGAL-2 (18 December 2026) from the School Parent (P1–P11)
and School Transport (T1–T12) facts. Answer each numbered item, then replace the matching
`[OWNER TO CONFIRM: ...]` in `legal-site/` and the Play answer sheets.

Total items in `legal-site/`: **70** (was 96 in LEGAL-1).
Per page: index 4 + 4, privacy-policy 10 + 10, terms 10 + 10, account-deletion 7 + 7, support 4 + 4, 404 0 + 0.
English and Hindi twins have the same items.

## Changed since LEGAL-1

Answered from the Parent and Transport facts (placeholders removed):
- Parent app: list of data collected by the Parent app (sign-in data, link code, child summary, device-only data, ads, Crashlytics, security settings).
- Parent app: whether it shows ads (AdMob + UMP; banner, interstitial, app-open only; off when `ads_enabled_parent` is false, AdMob IDs are empty or UMP blocks requests).
- Transport app: foreground-only location, no background-location permission, persistent notification "Trip running — Stop", consent screen `TripConsentScreen`.
- Transport app: list of data collected by the Transport app (sign-in, optional phone number, roster read, boarding marks, trip summaries, diagnostics).
- Transport app: ads SDK and consent flow (AdMob + UMP, free/over-limit only when `plan_gating_enabled` is true, child-safe config, blocked screens).
- Parent app: in-app account deletion path (Profile & Settings → Account & Legal → Delete Account & Data) and what deletion does.
- Transport app: in-app account deletion path (Settings → Delete my account) and what deletion does.
- Parent app: email deletion subject ("Delete School Parent Account") from the registered Google email.
- Report a problem: Transport app has it in Settings; Parent app is planned (task P21) and has a new placeholder that must stay until it ships.
- Remote Config flag names confirmed: `plan_gating_enabled`, `bus_contract_v11_enabled`, `ads_enabled_transport`, `bus_live_enabled_parent`, `bus_contract_v11_enabled_parent`, `ads_enabled_parent` (defaults false where given). `app_check_enabled` in the Main sheet stays as before; App Check enforcement is OFF until all three apps ship App Check.
- Parent and Transport permissions confirmed from their manifests (Parent 3, Transport 8, with no background location permission).
- Main sheet `PLAY_CONSOLE_ANSWERS_MAIN.md` was not changed in LEGAL-2; its older notes that some flag names were "not found in the repository" are now answered by the facts above.

## A. All apps — operator, dates, contact, legal clauses
1. Legal name of the operator (person, proprietor, trust, society or company).
2. Registered address, city and state in India.
3. Effective date of the Privacy Policy and Terms after legal review.
4. Grievance Officer: name, designation, email, phone and postal address.
5. Support hours and expected response time.
6. Response time for data-rights requests and grievances.
7. Notice method and notice period for changes to the Privacy Policy and Terms.
8. Final public URLs: `https://<your-host>/privacy-policy.html`, `/account-deletion.html`, `/support.html` (and the `LEGAL_PRIVACY_POLICY_URL`, `LEGAL_DELETE_ACCOUNT_URL`, `LEGAL_SUPPORT_URL` build values).
9. CA review of GST, tax invoice, refund, cancellation and Google Play fee wording for school subscriptions and transport slots.
10. Retention periods for backups, audit logs, support emails, server logs and residual copies after account deletion; legal retention limits for records that must be kept after deletion (lawyer and CA).
11. Limitation of liability and exclusions clause, including any amount cap (lawyer).
12. Platform suspension or termination process and notice period.
13. Governing city and state in India, and the dispute-resolution or arbitration clause (lawyer).
14. Children's data: consent and age-check process under the DPDP Act, 2023 (lawyer).

## B. School Report Card (Main app)
15. Confirm no medical or health notes are stored in student profiles (Data Safety "Health and fitness" row).
16. Confirm Data Safety answers against Google's current AdMob/Crashlytics guidance before submitting.
17. Confirm final app title, short description and screenshot content.
18. Firebase App Check: keep OFF at launch or turn ON; confirm when all three apps have shipped App Check so console enforcement can be turned on.
19. Legal and tax retention period for school fee and accounting records (CA).
20. Confirm the latest `firestore.rules` are deployed before release.
21. Confirm Firestore time-to-live is enabled for `childBusStatus` and `busTrips`.
22. Families Policy applicability for the Main app (adult app that stores student data) — lawyer.

## C. School Parent (`com.vivek.schoolparent`)
23. Offline behaviour of the School Parent app (support page Q3).
24. Report-a-problem in the Parent app is planned (task P21). The support page keeps the placeholder `[OWNER TO CONFIRM: Report-a-problem is planned for the Parent app (task P21); mention it only after it ships]`; update the page only after the feature ships.
25. Processing time (SLA) for School Parent email deletion requests ("Delete School Parent Account").
26. Parent store listing text, final title, icon and screenshots.
27. Families Policy applicability for the Parent app (adult users, children's data shown) — lawyer.
28. Play Data Safety treatment of approximate location derived from the IP address and processed by the ads SDK — lawyer.

## D. School Transport (`com.vivek.schooltransport`)
29. Offline behaviour and queue handling of the School Transport app (support page Q3).
30. Transport store listing text, and whether a demo login or video is needed for Play review.
31. Exact Foreground-service-location declaration wording required by Play Console; confirm the notification text "Trip running — Stop" and that the 5-step review-video script is accepted.
32. When transport paid slots move to Google Play Billing, and the final billing terms (activation is manual today).
33. Register the Transport app in Firebase with its SHA fingerprints (owner action). Keep fingerprints and keys out of every document and page.
34. Families Policy applicability for the Transport app (adult drivers, student roster shown) — lawyer.
35. Play Data Safety treatment of approximate location derived from the IP address and processed by the ads SDK (same question as item 28).

## हिंदी सारांश
यह सूची LEGAL-2 में नए तथ्यों (School Parent P1–P11, School Transport T1–T12) के बाद फिर से बनाई गई है। कुल `[OWNER TO CONFIRM]` अब 70 हैं (पहले 96)। जिन सवालों के जवाब तथ्यों में मिल गए (Parent/Transport के डेटा, विज्ञापन, अनुमतियाँ, खाता हटाने का ऐप-मार्ग, Crashlytics) वे हटा दिए गए हैं। बाकी सवाल संचालक व पता, प्रभावी तिथि, शिकायत अधिकारी, होस्टिंग URL, वकील/CA वाले भाग, Parent का offline व्यवहार व भविष्य का "Report a problem" (P21), Transport का बिना इंटरनेट व्यवहार, Play की घोषणा का सही शब्द, SHA फिंगरप्रिंट पंजीकरण और Families Policy की समीक्षा हैं।
