package com.example.domain

/**
 * Central Play Store legal/support URL and contact metadata.
 * Replace the [YOUR_HOST_DOMAIN] placeholders with your hosted GitHub Pages / Firebase Hosting
 * URLs before publishing on Google Play Console.
 */
object LegalConfig {
    const val CONTACT_EMAIL_PLACEHOLDER = "vivekvishawkarma10@gmail.com"
    const val LAST_UPDATED_EN = "28 November 2026"
    const val LAST_UPDATED_HI = "28 नवंबर 2026"
    const val PRIVACY_POLICY_URL = "https://[YOUR_HOST_DOMAIN]/privacy.html"
    const val DELETE_ACCOUNT_URL = "https://[YOUR_HOST_DOMAIN]/delete-account.html"
    const val SUPPORT_URL = "https://[YOUR_HOST_DOMAIN]/support.html"

    fun isConfiguredUrl(url: String): Boolean =
        url.startsWith("https://") && !url.contains("[YOUR_")
}
