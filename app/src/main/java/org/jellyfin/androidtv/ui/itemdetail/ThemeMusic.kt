package org.jellyfin.androidtv.ui.itemdetail

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID

/**
 * Which theme song a details page plays (#99): a movie's or show's own, and a season's or episode's show's,
 * so moving around one show keeps the same song going. Other pages have none.
 */
fun themeMusicKey(item: BaseItemDto): UUID? = when (item.type) {
	BaseItemKind.MOVIE, BaseItemKind.SERIES -> item.id
	BaseItemKind.SEASON, BaseItemKind.EPISODE -> item.seriesId
	else -> null
}

/**
 * Quietly plays the server's theme song on details pages (#99). One small audio-only player exists only while a
 * song plays. It streams the file and never reports playback, so nothing changes on the account.
 */
class ThemeMusic(
	private val context: Context,
	private val api: ApiClient,
	private val userPreferences: UserPreferences,
) {
	companion object {
		private const val FADE_IN_MS = 1000L
		private const val FADE_OUT_MS = 500L
		/** Long enough for the next details page of the same show to pick the song up. */
		private const val LEAVE_GRACE_MS = 800L
	}

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
	private var player: ExoPlayer? = null
	/** The show or movie whose song is playing or has played, until the user leaves it. */
	private var currentKey: UUID? = null
	/** The show that was just played; coming back to its page after watching stays quiet. */
	private var playedKey: UUID? = null
	private var loadJob: Job? = null
	private var fadeJob: Job? = null
	private var leaveJob: Job? = null
	/** The details page showing now, so the song can come back when something covering it closes. */
	private var detailsItem: BaseItemDto? = null
	/** Settings or the profile picker open over the page; they don't pause it, so they say so here. */
	private val overlays = mutableSetOf<String>()

	/** A details page for [item] is showing. */
	fun onDetails(item: BaseItemDto) {
		leaveJob?.cancel()
		detailsItem = item
		if (overlays.isNotEmpty()) return
		val volume = userPreferences[UserPreferences.themeMusic].volume
		val key = themeMusicKey(item)
		if (volume <= 0f || key == null) {
			stop()
			return
		}
		// Same show: keep the song going (or stay quiet if it already finished or was just watched)
		if (key == currentKey || key == playedKey) return
		playedKey = null
		stop()
		currentKey = key
		loadJob = scope.launch {
			val song = try {
				withContext(Dispatchers.IO) {
					api.libraryApi.getThemeSongs(itemId = key, inheritFromParent = true).content.items
						.also { Timber.d("Theme music: %d song(s) for %s", it.size, key) }
						.firstOrNull()
				}
			} catch (err: Exception) {
				Timber.w(err, "Couldn't look up theme music")
				null
			} ?: return@launch
			if (currentKey != key) return@launch
			play(api.audioApi.getAudioStreamUrl(itemId = song.id, static = true), volume)
		}
	}

	/** The details page went away; stop unless another page of the same show takes over. */
	fun onLeave() {
		detailsItem = null
		leaveJob?.cancel()
		leaveJob = scope.launch {
			delay(LEAVE_GRACE_MS)
			stop()
		}
	}

	/**
	 * Something that covers the details page without pausing it ([name]: Settings, the profile picker) opened or
	 * closed. The song stops under it and starts again when the page is back in view, with any new setting.
	 */
	fun setOverlay(name: String, shown: Boolean) {
		if (shown) {
			if (overlays.add(name)) stop()
		} else if (overlays.remove(name) && overlays.isEmpty()) {
			detailsItem?.let(::onDetails)
		}
	}

	/** Playback is starting: fade out now, and don't start again on this show's page when playback ends. */
	fun stopForPlayback() {
		playedKey = currentKey
		stop()
	}

	/** Fade out now. */
	fun stop() {
		leaveJob?.cancel()
		loadJob?.cancel()
		currentKey = null
		val playing = player ?: return
		player = null
		// Stop the fade-in; the fade-out runs on its own so a new song can't cut it short and leak this player
		fadeJob?.cancel()
		scope.launch {
			fade(playing, playing.volume, 0f, FADE_OUT_MS)
			playing.release()
		}
	}

	private fun play(url: String, volume: Float) {
		val exo = ExoPlayer.Builder(context)
			// Audio only, with a small buffer: a theme song needs a few MB, not the 13 MB default (Fire TV memory)
			.setRenderersFactory { handler, _, audioListener, _, _ ->
				arrayOf(MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, handler, audioListener))
			}
			.setLoadControl(
				DefaultLoadControl.Builder()
					.setBufferDurationsMs(5_000, 15_000, 1_000, 2_000)
					.setTargetBufferBytes(2 * 1024 * 1024)
					.build()
			)
			.build().apply {
			// Theme music never takes audio focus from anything else
			setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
			this.volume = 0f
			repeatMode = Player.REPEAT_MODE_OFF
			addListener(object : Player.Listener {
				override fun onPlaybackStateChanged(state: Int) {
					// Played once: let the player go, but remember the show so it doesn't start over
					if (state == Player.STATE_ENDED && player === this@apply) {
						player = null
						release()
					}
				}

				override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
					Timber.w(error, "Theme music couldn't play")
					if (player === this@apply) player = null
					release()
				}
			})
			setMediaItem(MediaItem.fromUri(url))
			prepare()
			play()
		}
		player = exo
		fadeJob?.cancel()
		fadeJob = scope.launch { fade(exo, 0f, volume, FADE_IN_MS) }
	}

	private suspend fun fade(player: ExoPlayer, from: Float, to: Float, durationMs: Long) {
		val steps = 10
		for (step in 1..steps) {
			delay(durationMs / steps)
			player.volume = from + (to - from) * step / steps
		}
	}
}
