package org.jellyfin.androidtv.preference

import androidx.compose.ui.graphics.Color
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.preference.constant.AppTheme
import org.jellyfin.androidtv.ui.base.LumaFinPalette

class AccentColorTests : FunSpec({
	test("Earlier theme choices carry over to the matching accent") {
		AppTheme.valueOf("DARK").accent shouldBe 0xFF39CEF3
		AppTheme.valueOf("MUTED_PURPLE").accent shouldBe 0xFFB9A4FF
		AppTheme.valueOf("EMERALD").accent shouldBe 0xFF4FE0B0
	}

	test("LumaFin cyan stays first and the default") {
		AppTheme.entries.first() shouldBe AppTheme.DARK
		UserPreferences.appTheme.defaultValue shouldBe AppTheme.DARK
	}
})

class AccentTintTests : FunSpec({
	afterEach { LumaFinPalette.Accent = LumaFinPalette.Cyan }

	test("LumaFin cyan keeps the original navy") {
		LumaFinPalette.Accent = LumaFinPalette.Cyan
		LumaFinPalette.Background shouldBe Color(0xFF080D1C)
		LumaFinPalette.Raised shouldBe Color(0xFF1B2A45)
	}

	test("Another accent tints the backgrounds with its hue at the same darkness") {
		LumaFinPalette.Accent = Color(AppTheme.MUTED_PURPLE.accent)
		LumaFinPalette.Background shouldBe Color(0xFF0D081C)
		LumaFinPalette.Raised shouldBe Color(0xFF251B45)
		LumaFinPalette.Blue shouldBe LumaFinPalette.Accent
	}
})
