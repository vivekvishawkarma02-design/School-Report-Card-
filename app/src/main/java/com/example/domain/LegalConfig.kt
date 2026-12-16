package com.example.domain

import com.example.BuildConfig

/**
 * Central Play Store legal/support URL and contact metadata.
 * Hosted HTTPS URLs are injected at build time via `LEGAL_PRIVACY_POLICY_URL`,
 * `LEGAL_DELETE_ACCOUNT_URL`, and `LEGAL_SUPPORT_URL` Gradle properties or env vars.
 */
object LegalConfig {
    const val CONTACT_EMAIL_PLACEHOLDER = "vivekvishawkarma10@gmail.com"
    const val LAST_UPDATED_EN = "28 November 2026"
    const val LAST_UPDATED_HI = "28 नवंबर 2026"
    val PRIVACY_POLICY_URL: String get() = BuildConfig.LEGAL_PRIVACY_POLICY_URL.trim()
    val DELETE_ACCOUNT_URL: String get() = BuildConfig.LEGAL_DELETE_ACCOUNT_URL.trim()
    val SUPPORT_URL: String get() = BuildConfig.LEGAL_SUPPORT_URL.trim()

    fun isConfiguredUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains("[YOUR_")
    }
}
