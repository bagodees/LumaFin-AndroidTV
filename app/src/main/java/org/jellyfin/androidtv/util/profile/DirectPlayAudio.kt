@file:JvmName("DirectPlayAudio")

package org.jellyfin.androidtv.util.profile

import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DlnaProfileType

/**
 * Whether the video direct play profile lets the player play an audio track in [codec] itself.
 *
 * Switching tracks inside the player skips the server, so a track the profile leaves out (such as TrueHD on a TV
 * that only passes Dolby Digital through) would be decoded on the device to stereo. Those switches have to go
 * through the server instead, the same way playback starts on that track. An unknown codec or profile keeps the
 * in-player switch.
 */
fun DeviceProfile?.directPlaysVideoAudio(codec: String?): Boolean {
	if (this == null || codec.isNullOrBlank()) return true
	val videoProfiles = directPlayProfiles.filter { it.type == DlnaProfileType.VIDEO }
	if (videoProfiles.isEmpty()) return true
	return videoProfiles.any { profile ->
		val codecs = profile.audioCodec
			?.split(',')
			?.map { it.trim() }
			?.filter { it.isNotEmpty() }
			.orEmpty()
		codecs.isEmpty() || codecs.any { it.equals(codec, ignoreCase = true) }
	}
}
