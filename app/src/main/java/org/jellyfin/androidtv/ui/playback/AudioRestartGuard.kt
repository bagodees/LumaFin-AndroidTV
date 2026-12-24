package org.jellyfin.androidtv.ui.playback

import java.util.UUID

/**
 * Limits the stream restarts made on their own when playback starts and the player can't select
 * the wanted audio track. Some files number their tracks differently from the server (an MP4 with
 * a data track, for example), so the player never reports the wanted track and every restart would
 * ask again. Each title gets one automatic restart per track; after that it plays on with the
 * track the player chose. Switches the viewer asks for are not limited.
 */
class AudioRestartGuard {
	private var itemId: UUID? = null
	private val restarted = mutableSetOf<Int>()

	fun allowAutomaticRestart(itemId: UUID?, audioIndex: Int): Boolean {
		if (itemId != this.itemId) {
			this.itemId = itemId
			restarted.clear()
		}
		return restarted.add(audioIndex)
	}
}
