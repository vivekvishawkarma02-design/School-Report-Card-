# Open questions for the owner (`[OWNER TO CONFIRM]` items)

Draft — pending legal review. Answer each numbered item, then replace the matching
`[OWNER TO CONFIRM: ...]` in `legal-site/` and the Play answer sheets. Total items in `legal-site/`:
**96** (index 4 + 4, privacy 15 + 15, terms 10 + 10, account-deletion 12 + 12, support 7 + 7, 404 0 + 0; English and Hindi twins have the same items).

## A. Shared across pages (operator, dates, contact)
1. Legal name of the operator (person, proprietor, trust, society or company).
2. Registered address, city and state in India.
3. Effective date of the Privacy Policy and Terms after legal review.
4. Grievance Officer: name, designation, email, phone and postal address.
5. Support hours and expected response time.
6. Response time for data rights requests and grievances.
7. Notice method and notice period for changes to the Privacy Policy.
8. Notice method and notice period for changes to the Terms.
9. Final public URLs: `https://<your-host>/privacy-policy.html`, `/account-deletion.html`, `/support.html` (and the `LEGAL_PRIVACY_POLICY_URL`, `LEGAL_DELETE_ACCOUNT_URL`, `LEGAL_SUPPORT_URL` build values).

## B. Home page (`index.html` / `index.hi.html`)
10. Effective date (item 3).
11. Operator legal name (item 1).
12. Registered address (item 2).
13. Grievance officer name and designation (item 4).

## C. Privacy Policy (`privacy-policy.html` / `.hi.html`)
14. Effective date (item 3).
15. Operator legal name (item 1).
16. Registered address (item 2).
17. Grievance officer name, designation and contact (item 4).
18. **School Parent app:** list of data collected by the Parent app itself (account details, diagnostics, any third-party SDKs). Parent source is in a separate repository.
19. **School Parent app:** whether it shows ads (repo ads docs cover the Main app only).
20. **School Transport app:** confirm location is requested only while a trip runs in the foreground, no background-location permission, and a visible ongoing notification is shown.
21. **School Transport app:** list of data collected by the Transport app itself (account details, diagnostics, SDKs).
22. **School Transport app:** confirm the ads SDK and its data collection.
23. Children's data: consent and age-check process under the DPDP Act, 2023 (lawyer to confirm).
24. Response time for rights requests and Grievance Officer name (item 6 / item 4).
25. Retention periods for backups, audit logs, support emails, server logs and residual copies after account deletion (lawyer and CA advice).
26. Notice method and period for policy changes (item 7).
27. Contact section: operator legal name and address (item 1, item 2).
28. Contact section: Grievance Officer name and contact details (item 4).

## D. Terms of Use (`terms.html` / `.hi.html`)
29. Effective date (item 3).
30. Operator legal name (item 1).
31. Registered address (item 2).
32. Transport slots: when they move to Google Play Billing and the final billing terms (today activation is manual).
33. CA review of GST, tax invoice, refund, cancellation and Google Play fee wording.
34. Limitation of liability and exclusions clause, including any amount cap (lawyer).
35. Platform suspension or termination process and notice period.
36. Notice method and period for changes to the Terms (item 8).
37. Governing city and state in India, and dispute-resolution or arbitration clause (lawyer).
38. Support hours and response time (item 5).

## E. Account Deletion (`account-deletion.html` / `.hi.html`)
39. Final public URL of this page (item 9).
40. Legal and tax retention period for school fee and accounting records (CA).
41. Days needed to verify and complete email deletion requests.
42. How long backups, audit logs and support emails are kept after deletion, and their deletion schedule.
43. **School Parent app:** exact in-app path to delete the account.
44. **School Parent app:** what is deleted and kept when the account is deleted.
45. **School Parent app:** time needed to process deletion requests.
46. **School Transport app:** exact in-app path to delete the account.
47. **School Transport app:** what is deleted and kept when the account is deleted.
48. **School Transport app:** time needed to process deletion requests.
49. Days needed to verify and complete email deletion requests (all apps; same as item 41).
50. Legal retention limits for records that must be kept after deletion (lawyer and CA).

## F. Support (`support.html` / `.hi.html`)
51. Support hours and expected response time (item 5).
52. Whether School Parent and School Transport have "समस्या बताओ / Report a problem" and the exact path in each.
53. Offline behaviour of the School Parent app.
54. Offline behaviour and queue handling of the School Transport app.
55. Whether the School Parent app shows ads.
56. In-app account deletion path in the School Parent app (item 43).
57. In-app account deletion path in the School Transport app (item 46).

## G. Play Console answers — Main app (`PLAY_CONSOLE_ANSWERS_MAIN.md`)
58. Confirm no medical or health notes are stored in student profiles (Health & fitness row).
59. Confirm Data Safety answers against Google's current AdMob/Crashlytics guidance before submitting.
60. Review whether schools using the app for children's records triggers Google Play Families policy review.
61. Confirm final app title, short description and screenshot content.
62. Privacy policy URL, account deletion URL and support URL (item 9).
63. Firebase App Check: keep `app_check_enabled=false` at launch or turn ON with Play Integrity for all three apps.
64. Remote Config flag `plan_gating_enabled`: exact flag name and current value (not found in the repository); must stay `false` at launch.
65. Remote Config flag `bus_live_enabled_parent`: exact name and value (not found); must stay `false` at launch.
66. Remote Config flags `bus_contract_v11_enabled*`: exact names and values (not found); must stay `false` at launch.
67. Confirm the latest `firestore.rules` are deployed before release.
68. Confirm Firestore time-to-live is enabled for `childBusStatus` and `busTrips`.

## H. Play Console answers — School Parent (`PLAY_CONSOLE_ANSWERS_PARENT.md`)
69. Confirm the Parent app manifest has no location permission.
70. Confirm exact account fields collected by the Parent app.
71. Confirm the Parent app has no camera or gallery upload permission.
72. Confirm whether receipts or report cards can be downloaded to device storage.
73. Confirm the Parent app does not use contacts (for example for share/invite).
74. Whether the Parent app writes app-activity or analytics events.
75. Whether the Parent app includes Crashlytics, Analytics or other SDKs (and whether shared).
76. Confirm whether AdMob or any ads SDK is present (also item 19).
77. Confirm all Parent app traffic is HTTPS.
78. In-app account deletion path for School Parent (item 43).
79. Families policy review for an adult app that shows children's data.
80. Full permission list from the Parent app manifest.
81. Provide Parent store listing text and confirm icon/screenshots.
82. Confirm App Check behaviour of the Parent app at launch.

## I. Play Console answers — School Transport (`PLAY_CONSOLE_ANSWERS_TRANSPORT.md`)
83. Confirm foreground-only location, no background-location permission, visible ongoing notification (also item 20).
84. Confirm no camera or gallery upload permission in the Transport app.
85. Confirm the Transport app does not use contacts.
86. Whether the Transport app includes Crashlytics, Analytics or other SDKs (and whether shared).
87. Whether AdMob is in the Transport app; confirm the ads SDK and consent flow (also item 22).
88. Confirm all Transport app traffic is HTTPS.
89. In-app account deletion path for School Transport (item 46).
90. Families policy review for an adult driver app that displays student data.
91. Exact Foreground-service-location declaration wording from Play Console; ongoing notification text; confirm no background-location permission.
92. Full Transport manifest permission list: INTERNET, ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION, FOREGROUND_SERVICE, FOREGROUND_SERVICE_LOCATION, POST_NOTIFICATIONS.
93. Provide Transport store listing text; confirm whether a demo login or video is needed for review.
94. Confirm App Check behaviour of the Transport app at launch.
95. Remote Config flag names `bus_contract_v11_enabled*` and `bus_live_enabled_parent` (items 65, 66).
96. When transport slots move to Google Play Billing (also item 32).

## हिंदी सारांश
यह सूची हर `[OWNER TO CONFIRM]` बिंदु को पृष्ठ और ऐप के हिसाब से समूहों में रखती है: संचालक का कानूनी नाम व पता, प्रभावी तिथि, शिकायत अधिकारी, होस्टिंग URL, GST व देयता वाले वकील/CA बिंदु, Parent व Transport ऐप के ऐप-मार्ग व अनुमतियाँ (उनका सोर्स इस रिपॉज़िटरी में नहीं है), और Play Console के लिए App Check तथा Remote Config फ़्लैग। मालिक हर नंबर का जवाब देकर `legal-site/` और `docs/legal/` में बदलाव करे, फिर `node scripts/check-legal-site.mjs` चलाए।
