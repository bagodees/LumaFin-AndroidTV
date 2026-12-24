package org.jellyfin.androidtv.ui.playback

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.UUID

class AudioRestartGuardTests : FunSpec({
	test("a title gets one automatic restart for the same audio track") {
		val guard = AudioRestartGuard()
		val id = UUID.randomUUID()
		guard.allowAutomaticRestart(id, 2) shouldBe true
		guard.allowAutomaticRestart(id, 2) shouldBe false
		guard.allowAutomaticRestart(id, 2) shouldBe false
	}

	test("another track of the same title still gets its own restart") {
		val guard = AudioRestartGuard()
		val id = UUID.randomUUID()
		guard.allowAutomaticRestart(id, 2) shouldBe true
		guard.allowAutomaticRestart(id, 3) shouldBe true
		guard.allowAutomaticRestart(id, 3) shouldBe false
	}

	test("the next title starts fresh") {
		val guard = AudioRestartGuard()
		val first = UUID.randomUUID()
		guard.allowAutomaticRestart(first, 2) shouldBe true
		guard.allowAutomaticRestart(UUID.randomUUID(), 2) shouldBe true
		guard.allowAutomaticRestart(first, 2) shouldBe true
	}
})
