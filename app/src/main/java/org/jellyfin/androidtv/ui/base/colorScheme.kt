package org.jellyfin.androidtv.ui.base

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.jellyfin.design.Tokens

/**
 * Logo-derived palette. The backgrounds, panels and grey text take the hue of the chosen [Accent] (#90),
 * keeping their darkness, so the whole app follows it; with LumaFin cyan they're the original navy.
 */
internal object LumaFinPalette {
	val Cyan = Color(0xFF39CEF3)
	val Purple = Color(0xFFB9A4FF)
	val Selected = Color(0xFF302448)
	val Text = Color(0xFFF2F5FF)

	/** The chosen accent color; Compose redraws when it changes. Set from the app theme setting. */
	var Accent by mutableStateOf(Cyan)

	val Background: Color get() = tinted(0xFF080D1C)
	val Surface: Color get() = tinted(0xFF101A2D)
	val Raised: Color get() = tinted(0xFF1B2A45)
	val FocusedRow: Color get() = tinted(0xFF233E64)
	/** Resting buttons and chips that sit on artwork, a little brighter than [Raised]. */
	val Control: Color get() = tinted(0xFF26395E)
	val SecondaryText: Color get() = tinted(0xFFB6C3DC)
	val Muted: Color get() = tinted(0xFF9BAFD0)
	/** Progress fill: LumaFin's blue beside cyan, otherwise the accent itself. */
	val Blue: Color get() = if (Accent == Cyan) Color(0xFF679BFF) else Accent

	/** Profile tiles without a picture: LumaFin's blues, or the accent's hue at the same depths. */
	private val profileNavies = longArrayOf(0xFF285788, 0xFF544288, 0xFF236477, 0xFF35458A, 0xFF674576)
	fun profileColor(seed: Int): Color = tinted(profileNavies[Math.floorMod(seed, profileNavies.size)])

	/** [navy] with the accent's hue, keeping its saturation and lightness. */
	private fun tinted(navy: Long): Color {
		if (Accent == Cyan) return Color(navy)
		val (_, saturation, lightness) = hsl(Color(navy))
		return Color.hsl(hsl(Accent)[0], saturation, lightness).let {
			// Back to whole 8-bit channels, as the classic views' resources have
			Color(it.toArgb())
		}
	}

	private fun hsl(color: Color): FloatArray {
		val max = maxOf(color.red, color.green, color.blue)
		val min = minOf(color.red, color.green, color.blue)
		val lightness = (max + min) / 2
		if (max == min) return floatArrayOf(0f, 0f, lightness)
		val delta = max - min
		val saturation = delta / (1 - kotlin.math.abs(2 * lightness - 1))
		val hue = when (max) {
			color.red -> ((color.green - color.blue) / delta).mod(6f)
			color.green -> (color.blue - color.red) / delta + 2
			else -> (color.red - color.green) / delta + 4
		} * 60
		return floatArrayOf(hue, saturation.coerceIn(0f, 1f), lightness)
	}

	/** Text on [Selected]: purple, or cyan when the accent is already purple so selected and focused differ. */
	val SelectedText: Color get() = if (Accent == Purple) Cyan else Purple

	/** For classic views, which build their drawables when created. */
	val accentArgb: Int get() = Accent.toArgb()
	val selectedTextArgb: Int get() = SelectedText.toArgb()
	val backgroundArgb: Int get() = Background.toArgb()
	val surfaceArgb: Int get() = Surface.toArgb()
	val raisedArgb: Int get() = Raised.toArgb()
	val focusedRowArgb: Int get() = FocusedRow.toArgb()
	val secondaryTextArgb: Int get() = SecondaryText.toArgb()
	val mutedArgb: Int get() = Muted.toArgb()
	val blueArgb: Int get() = Blue.toArgb()
}

fun colorScheme(): ColorScheme = ColorScheme(
	background = LumaFinPalette.Background,
	onBackground = LumaFinPalette.Text,
	button = LumaFinPalette.Raised,
	onButton = LumaFinPalette.SecondaryText,
	buttonFocused = LumaFinPalette.Accent,
	onButtonFocused = LumaFinPalette.Background,
	buttonDisabled = LumaFinPalette.Raised.copy(alpha = 0.4f),
	onButtonDisabled = LumaFinPalette.Muted.copy(alpha = 0.65f),
	buttonActive = LumaFinPalette.Selected,
	onButtonActive = LumaFinPalette.SelectedText,
	input = LumaFinPalette.Muted,
	onInput = LumaFinPalette.SecondaryText,
	inputFocused = LumaFinPalette.Accent,
	onInputFocused = LumaFinPalette.Text,
	rangeControlBackground = LumaFinPalette.Raised,
	rangeControlFill = LumaFinPalette.Blue,
	rangeControlKnob = LumaFinPalette.Accent,
	seekbarBuffer = LumaFinPalette.Muted,
	recording = Tokens.Color.colorRed300,
	onRecording = Tokens.Color.colorRed25,
	badge = LumaFinPalette.Accent,
	onBadge = LumaFinPalette.Background,
	listHeader = LumaFinPalette.Text,
	listOverline = LumaFinPalette.Muted,
	listHeadline = LumaFinPalette.Text,
	listCaption = LumaFinPalette.SecondaryText,
	listButton = Color.Transparent,
	listButtonFocused = LumaFinPalette.FocusedRow,
	surface = LumaFinPalette.Surface,
	scrim = LumaFinPalette.Background.copy(alpha = 0.78f),
)

@Immutable
data class ColorScheme(
	val background: Color,
	val onBackground: Color,

	val button: Color,
	val onButton: Color,
	val buttonFocused: Color,
	val onButtonFocused: Color,
	val buttonDisabled: Color,
	val onButtonDisabled: Color,
	val buttonActive: Color,
	val onButtonActive: Color,

	val input: Color,
	val onInput: Color,
	val inputFocused: Color,
	val onInputFocused: Color,

	val rangeControlBackground: Color,
	val rangeControlFill: Color,
	val rangeControlKnob: Color,
	val seekbarBuffer: Color,

	val recording: Color,
	val onRecording: Color,

	val badge: Color,
	val onBadge: Color,

	val listHeader: Color,
	val listOverline: Color,
	val listHeadline: Color,
	val listCaption: Color,
	val listButton: Color,
	val listButtonFocused: Color,

	val surface: Color,
	val scrim: Color,
)

val LocalColorScheme = staticCompositionLocalOf { colorScheme() }
