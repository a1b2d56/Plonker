package com.music.bitchord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class CredentialBackupPolicyTest {

    /** The app module, whether Gradle runs the tests from it or from the project root. */
    private val moduleDir: File = File(".").canonicalFile.let { root ->
        if (File(root, "app/src/main").exists()) File(root, "app") else root
    }

    private fun xml(path: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(moduleDir, "src/main/$path")).documentElement

    private fun Element.elements(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun Element.excludedPreferences() = elements("exclude")
        .filter { it.getAttribute("domain") == "sharedpref" }
        .map { it.getAttribute("path") }
        .toSet()

    /** Every credential or Keystore-bound store, and the party identity. */
    private val excluded = listOf(
        "bitchord_auth.xml",
        "bitchord_auth_plain.xml",
        "bitchord_sources.xml",
        "bitchord_sources_plain.xml",
        "bitchord_addon_auth.xml",
        "bitchord_addon_auth_secure.xml",
        "bitchord_spotify_tokens.xml",
        "bitchord_spotify_tokens_secure.xml",
        "bitchord_listen_together.xml",
        "bitchord_party_secret.xml",
        "bitchord_drive_backup.xml",
    )

    private fun assertExcludes(rules: Element) {
        val paths = rules.excludedPreferences()
        excluded.forEach { name ->
            assertTrue("$name missing from ${rules.tagName}", name in paths)
        }
    }

    @Test
    fun `credentials and the party identity stay out of auto backup`() {
        assertExcludes(xml("res/xml/backup_rules.xml"))
    }

    @Test
    fun `credentials and the party identity stay out of cloud backup and device transfer`() {
        val rules = xml("res/xml/data_extraction_rules.xml")
        val cloud = rules.elements("cloud-backup").single()
        assertEquals("true", cloud.getAttribute("disableIfNoEncryptionCapabilities"))
        assertExcludes(cloud)
        assertExcludes(rules.elements("device-transfer").single())
    }

    @Test
    fun `settings stay in backup now that their credentials live in AuthStore`() {
        // AppSettings keeps every credential in the encrypted AuthStore
        // (readSecret / writeSecret), so the settings file itself is safe to
        // back up, and excluding it would cost everyone their settings on a
        // new phone.
        listOf("backup_rules.xml", "data_extraction_rules.xml").forEach { file ->
            val paths = xml("res/xml/$file").excludedPreferences()
            assertFalse("bitchord_settings.xml must stay in $file", "bitchord_settings.xml" in paths)
        }
    }

    @Test
    fun `the phone state permission a library drags in is removed`() {
        val phoneState = xml("AndroidManifest.xml").elements("uses-permission").single {
            it.getAttributeNS("http://schemas.android.com/apk/res/android", "name") == "android.permission.READ_PHONE_STATE"
        }
        assertEquals("remove", phoneState.getAttributeNS("http://schemas.android.com/tools", "node"))
    }
}
