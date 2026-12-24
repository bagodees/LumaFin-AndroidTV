package org.jellyfin.androidtv.browsing

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.LibraryStartTab
import org.jellyfin.androidtv.preference.constant.libraryStartTabName
import org.jellyfin.androidtv.preference.constant.rememberLibraryTab

class LibraryStartTabTests : FunSpec({
	val movieTabs = listOf("Recommended", "Library", "Collections", "Genres")
	val tvTabs = listOf("Recommended", "Library", "Genres", "Studios")

	test("Recommended stays the default, as before") {
		UserPreferences.libraryStartTab.defaultValue shouldBe LibraryStartTab.RECOMMENDED
		libraryStartTabName(LibraryStartTab.RECOMMENDED, "movies=Genres", "movies", movieTabs) shouldBe null
	}

	test("Library opens the full grid") {
		libraryStartTabName(LibraryStartTab.LIBRARY, "", "movies", movieTabs) shouldBe "Library"
	}

	test("Last used reopens each library on its own last tab") {
		val last = rememberLibraryTab(rememberLibraryTab("", "movies", "Collections"), "tv", "Studios")
		libraryStartTabName(LibraryStartTab.LAST_USED, last, "movies", movieTabs) shouldBe "Collections"
		libraryStartTabName(LibraryStartTab.LAST_USED, last, "tv", tvTabs) shouldBe "Studios"
	}

	test("Last used with nothing remembered, or a tab this library lacks, falls back to Recommended") {
		libraryStartTabName(LibraryStartTab.LAST_USED, "", "movies", movieTabs) shouldBe null
		libraryStartTabName(LibraryStartTab.LAST_USED, "tv=Collections", "tv", tvTabs) shouldBe null
	}

	test("Remembering a tab replaces that library's old one and keeps the list short") {
		rememberLibraryTab("movies=Genres,tv=Library", "movies", "Library") shouldBe "movies=Library,tv=Library"
		var last = ""
		repeat(30) { last = rememberLibraryTab(last, "lib$it", "Library") }
		last.split(',').size shouldBe 20
	}
})
