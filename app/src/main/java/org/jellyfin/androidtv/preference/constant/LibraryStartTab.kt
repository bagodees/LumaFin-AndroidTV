package org.jellyfin.androidtv.preference.constant

import org.jellyfin.androidtv.R
import org.jellyfin.preference.PreferenceEnum

/** Which tab a Movies or TV library opens on (#114). */
enum class LibraryStartTab(override val nameRes: Int) : PreferenceEnum {
	RECOMMENDED(R.string.library_tab_recommended),
	LIBRARY(R.string.library_tab_library),
	LAST_USED(R.string.library_start_last_used),
}

/** The tab name to open [folderId] on, from the setting and the remembered "folder=Tab" list; null means Recommended. */
fun libraryStartTabName(setting: LibraryStartTab, lastTabs: String, folderId: String, available: List<String>): String? = when (setting) {
	LibraryStartTab.RECOMMENDED -> null
	LibraryStartTab.LIBRARY -> "Library"
	LibraryStartTab.LAST_USED -> lastTabs.split(',').firstNotNullOfOrNull { entry ->
		entry.split('=').takeIf { it.size == 2 && it[0] == folderId }?.get(1)
	}
}?.takeIf { it in available }

/** [lastTabs] with [folderId]'s tab set to [tab], keeping the most recent libraries only. */
fun rememberLibraryTab(lastTabs: String, folderId: String, tab: String): String =
	(listOf("$folderId=$tab") + lastTabs.split(',').filter { it.isNotBlank() && !it.startsWith("$folderId=") })
		.take(20)
		.joinToString(",")
