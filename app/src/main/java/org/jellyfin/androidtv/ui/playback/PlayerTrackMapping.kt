package org.jellyfin.androidtv.ui.playback

import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/**
 * Matches the player's tracks to the server's media streams.
 *
 * The player numbers a file's tracks by their position among the tracks it reads, while the server
 * numbers every stream in the file. Streams the player skips, like the data or timecode track in
 * many MP4 files, shift the two apart, so the player's audio track 1 can be the server's stream 2.
 * When the player has as many tracks of a type as the file has embedded streams of that type, the
 * n-th of each are matched. Otherwise the old numbering is kept: the player's number, moved past
 * the external streams listed first.
 *
 * The player lists its tracks grouped by the decoder that plays them, not in file order: on a TV
 * that passes Dolby Digital through, the AC3 tracks come first and a TrueHD track decoded in
 * software comes after them. Its track ids still follow the file, so they are sorted before
 * matching.
 */
object PlayerTrackMapping {
	data class Stream(val index: Int, val type: MediaStreamType, val isExternal: Boolean)

	/** The server's stream index for the player's track [playerId], or -1. */
	fun streamIndexForPlayerTrack(playerId: Int, type: MediaStreamType, playerIds: List<Int>, streams: List<Stream>): Int {
		if (playerId < 0) return -1
		val playerIds = fileOrder(playerIds)
		val embedded = embedded(type, streams)
		if (embedded.isNotEmpty() && embedded.size == playerIds.size) {
			val position = playerIds.indexOf(playerId)
			return if (position >= 0) embedded[position] else -1
		}
		return offset(playerId, +leadingExternal(streams), streams.size)
	}

	/** The player's track id for the server's stream [streamIndex], or -1. */
	fun playerTrackForStreamIndex(streamIndex: Int, type: MediaStreamType, playerIds: List<Int>, streams: List<Stream>): Int {
		if (streamIndex < 0) return -1
		val playerIds = fileOrder(playerIds)
		val embedded = embedded(type, streams)
		if (embedded.isNotEmpty() && embedded.size == playerIds.size) {
			val position = embedded.indexOf(streamIndex)
			return if (position >= 0) playerIds[position] else -1
		}
		return offset(streamIndex, -leadingExternal(streams), streams.size)
	}

	/**
	 * The track id in a player group id from the file itself, like "2", or "0:2" when external
	 * subtitles are added next to it. Groups from those added subtitle sources ("1:…", "2:…") and
	 * ids that aren't numbers give null, so they can't be mistaken for a track of the file.
	 */
	@JvmStatic
	fun fileTrackId(groupId: String?): Int? {
		if (groupId == null) return null
		val parts = groupId.split(":")
		if (parts.size == 1) return parts[0].toIntOrNull()
		val source = parts[0].toIntOrNull()
		if (source != null && source != 0) return null
		return parts[1].toIntOrNull()
	}

	@JvmStatic
	fun streams(streams: List<MediaStream>?): List<Stream> =
		streams.orEmpty().map { Stream(it.index, it.type, it.isExternal) }

	private fun fileOrder(playerIds: List<Int>) = playerIds.distinct().sorted()

	private fun embedded(type: MediaStreamType, streams: List<Stream>) =
		streams.filter { it.type == type && !it.isExternal }.map { it.index }

	private fun leadingExternal(streams: List<Stream>) = streams.takeWhile { it.isExternal }.size

	private fun offset(index: Int, by: Int, size: Int): Int {
		val moved = index + by
		return if (moved < 0 || moved > size) -1 else moved
	}
}
