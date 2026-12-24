package org.jellyfin.androidtv.ui.settings

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.ui.settings.compat.SettingsViewModel

class SetupGuideTests : FunSpec({
	test("Make it yours can open settings straight at a screen, and Back hides it") {
		val model = SettingsViewModel()
		model.visible.value shouldBe false
		model.showRoute(Routes.SETUP_SUBTITLES)
		model.visible.value shouldBe true
		model.openRoute shouldBe Routes.SETUP_SUBTITLES
		model.hide()
		model.visible.value shouldBe false
	}
	test("normal settings opening afterwards uses the normal entry point") {
		val model = SettingsViewModel()
		model.showRoute(Routes.SETUP_SUBTITLES)
		model.hide()
		model.show()
		model.visible.value shouldBe true
		model.openRoute shouldBe null
	}
})
