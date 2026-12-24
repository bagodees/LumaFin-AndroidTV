package org.jellyfin.androidtv.util.profile

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.androidtv.constant.Codec
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.jellyfin.sdk.model.api.VideoRangeType

private fun profile(dolbyVision: Boolean): DeviceProfile {
	val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true) {
		every { supportsHevc() } returns true
		every { supportsHevcMain10() } returns true
		every { supportsHevcHDR10() } returns true
		every { supportsHevcHDR10Plus() } returns true
		every { supportsHevcDolbyVision() } returns dolbyVision
		every { supportsHevcDolbyVisionEL() } returns false
	}

	return createDeviceProfile(
		mediaTest = mediaTest,
		maxBitrate = 100_000_000,
		isAC3PrefEnabled = true,
		isEAC3PrefEnabled = true,
		isDTSPrefEnabled = false,
		isTrueHDPrefEnabled = false,
		downMixAudio = false,
		assDirectPlay = false,
		pgsDirectPlay = false,
		userAVCLevel = null,
		userHEVCLevel = null,
		forceEnabledHdr = emptySet(),
		forceDisabledHdr = emptySet(),
		fmp4TranscodingEnabled = false,
	)
}

private fun DeviceProfile.hevcRangeTypesFor(container: String): Set<String> =
	codecProfiles
		.filter { it.type == CodecType.VIDEO && it.codec == Codec.Video.HEVC }
		.filter { it.container.isNullOrEmpty() || container in it.container!!.split(',') }
		.flatMap { it.conditions }
		.filter { it.property == ProfileConditionValue.VIDEO_RANGE_TYPE }
		.map { it.value.orEmpty().split('|').toSet() }
		.reduce { acc, values -> acc intersect values }

class DolbyVisionContainerProfileTests : FunSpec({
	test("Dolby Vision is not allowed for HEVC in MPEG-TS, so the server won't copy it into a TS transcode") {
		val rangeTypes = profile(dolbyVision = true).hevcRangeTypesFor(Codec.Container.TS)

		rangeTypes shouldNotContain VideoRangeType.DOVI.serialName
		rangeTypes shouldNotContain VideoRangeType.DOVI_WITH_HDR10.serialName
		rangeTypes shouldContain VideoRangeType.HDR10.serialName
	}

	test("the general HEVC rule does not cover MPEG-TS") {
		val general = profile(dolbyVision = true).codecProfiles
			.filter { it.type == CodecType.VIDEO && it.codec == Codec.Video.HEVC }
			.filter { profile -> profile.conditions.any { it.value.orEmpty().contains(VideoRangeType.DOVI.serialName) } }

		general.size shouldBe 1
		general.single().container!!.split(',') shouldNotContain Codec.Container.TS
	}

	test("Dolby Vision still direct plays from MKV and MP4") {
		val profile = profile(dolbyVision = true)

		for (container in listOf(Codec.Container.MKV, Codec.Container.MP4)) {
			val rangeTypes = profile.hevcRangeTypesFor(container)
			rangeTypes shouldContain VideoRangeType.DOVI.serialName
			rangeTypes shouldContain VideoRangeType.DOVI_WITH_HDR10.serialName
		}
	}

	test("without Dolby Vision support the HEVC rule keeps covering every container") {
		val general = profile(dolbyVision = false).codecProfiles
			.filter { it.type == CodecType.VIDEO && it.codec == Codec.Video.HEVC }
			.filter { profile -> profile.conditions.any { it.property == ProfileConditionValue.VIDEO_RANGE_TYPE } }

		general.size shouldBe 1
		general.single().container.isNullOrEmpty() shouldBe true
	}
})
