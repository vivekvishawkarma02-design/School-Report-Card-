package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * TASK M16 (B1): Enforces strict least-privilege manifest permissions,
 * `allowBackup="false"`, explicit backup/data-extraction exclusions,
 * non-exported `FileProvider`, and `networkSecurityConfig` prohibiting cleartext traffic.
 */
class ManifestPermissionAllowListTest {

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(5) {
            val current = dir
            if (current != null && File(current, "app/src/main/AndroidManifest.xml").isFile) {
                return current
            }
            dir = current?.parentFile
        }
        error("Could not locate repository root from ${System.getProperty("user.dir")}")
    }

    private fun parseXml(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        return factory.newDocumentBuilder().parse(file)
    }

    @Test
    fun androidManifest_hasExactAllowedPermissionsAndHardenedFlags() {
        val root = resolveRepoRoot()
        val manifestFile = File(root, "app/src/main/AndroidManifest.xml")
        val doc = parseXml(manifestFile)

        val perms = mutableListOf<String>()
        val permNodes = doc.getElementsByTagName("uses-permission")
        for (i in 0 until permNodes.length) {
            val el = permNodes.item(i) as Element
            val name = el.getAttributeNS("http://schemas.android.com/apk/res/android", "name")
                .ifBlank { el.getAttribute("android:name") }
            perms.add(name)
        }

        val allowedPermissions = setOf(
            "android.permission.INTERNET",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_NETWORK_STATE",
            "com.google.android.gms.permission.AD_ID"
        )
        assertEquals(
            "Manifest permissions must strictly match minimal allow-list (no storage, camera, location, contacts, SMS)",
            allowedPermissions,
            perms.toSet()
        )
        assertEquals("Duplicate <uses-permission> entries found", allowedPermissions.size, perms.size)

        val appEl = doc.getElementsByTagName("application").item(0) as Element
        fun appAttr(localName: String): String =
            appEl.getAttributeNS("http://schemas.android.com/apk/res/android", localName)
                .ifBlank { appEl.getAttribute("android:$localName") }

        assertEquals("false", appAttr("allowBackup"))
        assertEquals("false", appAttr("usesCleartextTraffic"))
        assertEquals("@xml/network_security_config", appAttr("networkSecurityConfig"))
        assertEquals("@xml/backup_rules", appAttr("fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", appAttr("dataExtractionRules"))

        // Verify FileProvider is non-exported and uses private cache paths only
        val providers = doc.getElementsByTagName("provider")
        assertEquals(1, providers.length)
        val fp = providers.item(0) as Element
        val fpExported = fp.getAttributeNS("http://schemas.android.com/apk/res/android", "exported")
            .ifBlank { fp.getAttribute("android:exported") }
        val fpAuthority = fp.getAttributeNS("http://schemas.android.com/apk/res/android", "authorities")
            .ifBlank { fp.getAttribute("android:authorities") }
        assertEquals("false", fpExported)
        assertEquals("\${applicationId}.fileprovider", fpAuthority)
    }

    @Test
    fun backupNetworkSecurityAndFilePathsXml_enforceStrictExclusionsAndNoCleartext() {
        val root = resolveRepoRoot()

        // 1. network_security_config.xml
        val nscFile = File(root, "app/src/main/res/xml/network_security_config.xml")
        assertTrue("network_security_config.xml must exist", nscFile.isFile)
        val nscDoc = parseXml(nscFile)
        val baseConfig = nscDoc.getElementsByTagName("base-config").item(0) as Element
        assertEquals("false", baseConfig.getAttribute("cleartextTrafficPermitted"))
        val certs = nscDoc.getElementsByTagName("certificates")
        assertEquals(1, certs.length)
        assertEquals("system", (certs.item(0) as Element).getAttribute("src"))

        // 2. backup_rules.xml
        val backupDoc = parseXml(File(root, "app/src/main/res/xml/backup_rules.xml"))
        val backupExcludes = backupDoc.getElementsByTagName("exclude")
        val excludedDomains = (0 until backupExcludes.length)
            .map { (backupExcludes.item(it) as Element).getAttribute("domain") }
            .toSet()
        assertEquals(setOf("sharedpref", "database", "file", "root"), excludedDomains)

        // 3. data_extraction_rules.xml
        val extractionDoc = parseXml(File(root, "app/src/main/res/xml/data_extraction_rules.xml"))
        val cloudBackup = extractionDoc.getElementsByTagName("cloud-backup").item(0) as Element
        assertEquals("true", cloudBackup.getAttribute("disableIfNoEncryptionCapabilities"))
        val cloudExcludes = cloudBackup.getElementsByTagName("exclude")
        val cloudDomains = (0 until cloudExcludes.length)
            .map { (cloudExcludes.item(it) as Element).getAttribute("domain") }
            .toSet()
        assertEquals(setOf("sharedpref", "database", "file", "root"), cloudDomains)

        val deviceTransfer = extractionDoc.getElementsByTagName("device-transfer").item(0) as Element
        val transferExcludes = deviceTransfer.getElementsByTagName("exclude")
        val transferDomains = (0 until transferExcludes.length)
            .map { (transferExcludes.item(it) as Element).getAttribute("domain") }
            .toSet()
        assertEquals(setOf("sharedpref", "database", "file", "root"), transferDomains)

        // 4. file_paths.xml — only private cache-path (never external-path or root-path)
        val fpDoc = parseXml(File(root, "app/src/main/res/xml/file_paths.xml"))
        assertEquals(0, fpDoc.getElementsByTagName("root-path").length)
        assertEquals(0, fpDoc.getElementsByTagName("external-path").length)
        assertFalse(fpDoc.getElementsByTagName("cache-path").length == 0)
    }
}
