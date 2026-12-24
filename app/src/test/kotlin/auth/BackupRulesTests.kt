package org.jellyfin.androidtv.auth

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Android backups must not carry sign-ins: the authentication store holds access tokens, and PINs are kept out of
 * backups, so a restored PIN-locked user would otherwise open without the PIN.
 */
class BackupRulesTests : FunSpec({
	fun includes(file: String, section: String?): List<String> {
		val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$file"))
		val root = if (section == null) document.documentElement
		else document.getElementsByTagName(section).item(0) as Element
		val nodes = root.getElementsByTagName("include")
		return (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute("path") }
	}

	val rules = listOf(
		"cloud backup" to includes("backup_rules.xml", "cloud-backup"),
		"device transfer" to includes("backup_rules.xml", "device-transfer"),
		"full backup (Android 11 and older)" to includes("backup_content.xml", null),
	)

	for ((name, paths) in rules) {
		test("$name leaves out sign-ins and PINs") {
			paths shouldNotContain "authentication_store.json"
			paths shouldNotContain "lumafin_pin_lock"
		}

		test("$name still keeps settings") {
			paths shouldContain "io.github.bagodees.lumafin_preferences"
		}
	}

	test("the manifest uses these rules") {
		val manifest = File("src/main/AndroidManifest.xml").readText()
		manifest.contains("android:dataExtractionRules=\"@xml/backup_rules\"") shouldBe true
		manifest.contains("android:fullBackupContent=\"@xml/backup_content\"") shouldBe true
	}
})
