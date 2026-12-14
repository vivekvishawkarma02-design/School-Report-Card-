# R8 / ProGuard Configuration Review (`app/proguard-rules.pro` — C1)

- **Build Types (`app/build.gradle.kts`):**
  - `release`: `isMinifyEnabled = true`, `isShrinkResources = true`, uses `getDefaultProguardFile("proguard-android-optimize.txt")` + `app/proguard-rules.pro`.
  - `debug`: Unminified (`debugImplementation` includes `firebase.appcheck.debug` and Compose tooling; **never** included in release).
- **Mapping & Crashlytics Deobfuscation (`.github/workflows/release-aab.yml`):**
  - Release workflow verifies `app/build/outputs/mapping/release/mapping.txt` and archives it as artifact `release-proguard-mapping`.
  - When `FIREBASE_CRASHLYTICS_SERVICE_ACCOUNT_JSON` + `app/google-services.json` are present, runs `:app:uploadCrashlyticsMappingFileRelease` automatically; Play Console also receives debug symbols via AAB upload.

---

## Rule-by-Rule Audit of `app/proguard-rules.pro`

| Section | Purpose | Risk / Necessity | Verdict |
|---|---|---|---|
| **Line Numbers & Annotations** (`-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod`, `-renamesourcefileattribute SourceFile`) | Ensures readable Play Console & Crashlytics stack traces while anonymizing local workstation paths. | Low binary overhead; essential for debugging production crashes. | **Keep (Verified)** |
| **`@Keep` Annotations** (`androidx.annotation.Keep`) | Preserves explicitly annotated entry points & reflection targets. | Standard AndroidX rule. | **Keep (Verified)** |
| **Domain Models & Enums** (`com.example.domain.**`, `java.lang.Enum`) | Preserves data classes and enums constructed/serialized with Firestore maps, `enum.valueOf(...)`, and report/bridge DTOs. | Necessary until full compile-time serialization replaces all reflection; safe against shrinking bugs. | **Keep (Verified)** |
| **Firestore `@PropertyName` & Auth** | Preserves `@PropertyName` fields/methods for Firestore POJO mapping. | Required by `firebase-firestore` SDK. | **Keep (Verified)** |
| **AndroidX Credentials & Google Identity** (`androidx.credentials.**`, `com.google.android.libraries.identity.googleid.**`, `com.google.android.gms.auth.**`) | Prevents obfuscation/removal of Credential Manager `GetSignInWithGoogleOption` providers loaded reflectively by Play Services. | Essential — missing rules cause release-only Google Sign-In failures. | **Keep (Verified)** |
| **Room Database** (`RoomDatabase`, `@Entity`) | Preserves generated Room DAO/DB implementations. | Required by `androidx.room`. | **Keep (Verified)** |
| **Kotlin Coroutines** (`MainDispatcherFactory`, `CoroutineExceptionHandler`) | Ensures `ServiceLoader` finds `Dispatchers.Main` on Android in minified builds. | Required (`ServiceLoader` lookup fails otherwise). | **Keep (Verified)** |
| **AdMob & Google UMP Consent** (`com.google.android.gms.ads.**`, `com.google.ads.**`, `com.google.android.ump.**`, `MediationAdapter`, `MobileAdsInitProvider`) | Keeps AdMob & UMP SDK classes, mediation hooks, and `ContentProvider` initialization. | Required by AdMob SDK on release builds. | **Keep (Verified)** |
| **Google Play Billing & Firebase Functions** (`com.android.billingclient.api.**`, `com.android.vending.billing.**`, `com.google.firebase.functions.**`) | Prevents R8 from stripping AIDL/Play Store billing binder interfaces and Cloud Functions callable serializers. | Required for Set C school subscriptions in production. | **Keep (Verified)** |

---

## Recommendations & Follow-Up Verification

1. **Future binary size trim (optional):** Once `domain/**` DTOs are fully annotated or migrated off full wildcard keeps, `com.example.domain.** { *; }` can be narrowed to `@Keep` classes only (~50–150 KB R8 saving), tested with release smoke testing first.
2. **Pre-release smoke check on real `.aab`:** Always install from Play Store Internal Testing track (signed with Play App Signing) and verify:
   - Google Sign-In completes cleanly,
   - Room offline queue writes/reads cleanly,
   - Billing flow queries SKU details without `ClassNotFoundException`,
   - AdMob UMP + Test/Live ad slot initializes cleanly,
   - PDF export and `FileProvider` WhatsApp share open without `SecurityException`.
