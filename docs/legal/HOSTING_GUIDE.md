# Legal site hosting guide (Hinglish)

Draft — pending legal review. Goal: `legal-site/` folder ko free me host karna aur uske URL Play Console
me dalna, sirf phone se.

## Pehle ye jaan lo
- `legal-site/` me sirf HTML, ek `style.css` aur `robots.txt` hai. Koi JavaScript, CDN, font ya tracker nahi.
- Host karne ke baad har page ka URL aisa hoga: `https://<your-host>/privacy-policy.html`, `/terms.html`, `/account-deletion.html`, `/support.html`, `/index.html`, `/404.html`. Hindi pages `.hi.html` par hain.
- Hosting se pehle `node scripts/check-legal-site.mjs` chalao aur sab `[OWNER TO CONFIRM: ...]` bharo.

## Tarika 1 — GitHub Pages (public repo se, free)
1. Repo ko GitHub par **Public** karo (Settings → General → Danger Zone → Change visibility).
   **Dhyan:** Private repo par GitHub Pages ke liye paid GitHub plan chahiye. Free plan par Pages sirf public repo ke liye milta hai.
2. Phone browser me GitHub kholo → apna repo → **Settings** → **Pages**.
3. **Source** me **Deploy from a branch** chuno. **Branch** me `main` (ya jis branch par final files hain) aur folder **`/ (root)`** rakho → **Save**. (`/docs` mat chuno, kyunki site `legal-site/` folder me hai.)
4. Ya phir: `legal-site/` ki files `docs/` folder me daal do (`legal-site` nahi, seedha `docs/index.html`), tab Pages me folder `/docs` chuno.
5. 1–2 minute me URL milega: `https://<username>.github.io/<repo-name>/index.html`.
   Har page ka URL usi ke aage judega: `.../privacy-policy.html`, `.../account-deletion.html`, etc.
6. Custom domain chahiye to Pages settings me **Custom domain** dalo. `[OWNER TO CONFIRM: custom domain if any]`.

## Tarika 2 — Firebase Hosting (free Spark plan)
1. Phone par Chrome kholo → [Firebase Console](https://console.firebase.google.com) → apna project → **Build → Hosting → Get started**.
2. Hosting setup phone browser se mushkil hota hai; aasan raasta: kisi laptop/PC se Firebase CLI:
   `npm i -g firebase-tools` → `firebase login` → project folder me `firebase init hosting` → public folder `legal-site` → `firebase deploy --only hosting`.
3. Deploy ke baad URL milega: `https://<project-id>.web.app/privacy-policy.html` aur `.../account-deletion.html`.
   **Tip:** Firebase Hosting har page ko `/privacy-policy` (bina `.html`) par bhi serve karta hai; dono URL kaam karenge.
4. `404.html` Firebase Hosting apne aap 404 page ke liye use karta hai.

## Tarika 3 — Koi bhi static host (Netlify Drop, Cloudflare Pages, Surge)
1. **Netlify Drop:** phone browser me Netlify kholo → `app.netlify.com/drop` → `legal-site` folder ko zip karke upload karo. Turant `https://<random>.netlify.app` URL milta hai. Site settings se naam badal sakte ho.
2. **Cloudflare Pages:** Cloudflare dashboard → Workers & Pages → Create → Pages → **Direct Upload** → `legal-site` zip upload karo → `https://<name>.pages.dev`.
3. **Surge (CLI):** `npm i -g surge` → `surge legal-site` → email/password set karo → URL milta hai.

## URL ko app me kaise dalna hai (sirf describe)
Build me teen Gradle properties / secrets use hote hain, jo `app/src/main/java/com/example/domain/LegalConfig.kt` me padhe jate hain:
- `LEGAL_PRIVACY_POLICY_URL` = `https://<your-host>/privacy-policy.html`
- `LEGAL_DELETE_ACCOUNT_URL` = `https://<your-host>/account-deletion.html`
- `LEGAL_SUPPORT_URL` = `https://<your-host>/support.html`

Inko `~/.gradle/gradle.properties` (local machine) ya CI/CD ke repository secrets me daalo. Is task me koi build file edit nahi ki gayi; ye steps sirf bataane ke liye hain.

## Hosting ke baad ki jaanch
1. Phone browser me teeno URLs kholo: privacy policy, account-deletion aur support.
2. Har page par peela draft banner dikhna chahiye.
3. `account-deletion.html` ka heading bilkul `Delete your account and data` hona chahiye.
4. Play Console me Data Safety, Privacy policy URL aur Account deletion URL me wahi final HTTPS URL dalo.
5. `[OWNER TO CONFIRM: final hosted domain and the three LEGAL_* values]`.

## हिंदी सारांश
`legal-site/` ko muft me host karne ke teen aasan tarike: GitHub Pages (repo public hona chahiye; private repo ke liye paid plan chahiye), Firebase Hosting, ya koi bhi static host jaise Netlify/Cloudflare Pages. Hosting ke baad final HTTPS URL ko `LEGAL_PRIVACY_POLICY_URL`, `LEGAL_DELETE_ACCOUNT_URL` aur `LEGAL_SUPPORT_URL` build properties me daalna hai. Is kaam me koi build file badli nahi gayi.
