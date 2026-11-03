package org.jellyfin.androidtv.preference

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.preference.constant.AppTheme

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
