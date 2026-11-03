package org.jellyfin.androidtv.preference.constant

import org.jellyfin.androidtv.R
import org.jellyfin.preference.PreferenceEnum

/**
 * The accent color (#90): focus rings, focused buttons, progress and highlighted text. The stored
 * names are the old theme names, so earlier choices carry over (Dark is LumaFin, Muted purple is
 * Violet, Emerald is Mint).
 */
enum class AppTheme(
	override val nameRes: Int,
	val accent: Long,
) : PreferenceEnum {
	DARK(R.string.pref_accent_lumafin, 0xFF39CEF3),
	MUTED_PURPLE(R.string.pref_accent_violet, 0xFFB9A4FF),
	EMERALD(R.string.pref_accent_mint, 0xFF4FE0B0),
	AMBER(R.string.pref_accent_amber, 0xFFFFC857),
	ROSE(R.string.pref_accent_rose, 0xFFFF8FC8),
}
