package org.jellyfin.androidtv.util.profile

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.androidtv.constant.Codec
import org.jellyfin.sdk.model.api.DeviceProfile

private fun profile(trueHd: Boolean, dts: Boolean): DeviceProfile = createDeviceProfile(
	mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true) { every { supportsHevc() } returns true },
	maxBitrate = 100_000_000,
	isAC3PrefEnabled = true,
	isEAC3PrefEnabled = true,
	isDTSPrefEnabled = dts,
	isTrueHDPrefEnabled = trueHd,
	downMixAudio = false,
	assDirectPlay = false,
	pgsDirectPlay = false,
	userAVCLevel = null,
	userHEVCLevel = null,
	forceEnabledHdr = emptySet(),
	forceDisabledHdr = emptySet(),
	fmp4TranscodingEnabled = false,
)

class DirectPlayAudioTests : FunSpec({
	test("with only Dolby Digital passthrough, TrueHD and DTS switches go through the server") {
		val dolbyOnly = profile(trueHd = false, dts = false)
		dolbyOnly.directPlaysVideoAudio(Codec.Audio.TRUEHD) shouldBe false
		dolbyOnly.directPlaysVideoAudio("TrueHD") shouldBe false
		dolbyOnly.directPlaysVideoAudio(Codec.Audio.DTS) shouldBe false
		dolbyOnly.directPlaysVideoAudio(Codec.Audio.AC3) shouldBe true
		dolbyOnly.directPlaysVideoAudio(Codec.Audio.EAC3) shouldBe true
		dolbyOnly.directPlaysVideoAudio(Codec.Audio.AAC) shouldBe true
	}

	test("a device that takes TrueHD and DTS directly keeps the instant switch") {
		val full = profile(trueHd = true, dts = true)
		full.directPlaysVideoAudio(Codec.Audio.TRUEHD) shouldBe true
		full.directPlaysVideoAudio(Codec.Audio.DTS) shouldBe true
	}

	test("an unknown codec or profile keeps the instant switch") {
		profile(trueHd = false, dts = false).directPlaysVideoAudio(null) shouldBe true
		(null as DeviceProfile?).directPlaysVideoAudio(Codec.Audio.TRUEHD) shouldBe true
	}
})
