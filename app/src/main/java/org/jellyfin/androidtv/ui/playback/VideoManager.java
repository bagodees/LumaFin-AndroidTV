package org.jellyfin.androidtv.ui.playback;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;

import android.net.Uri;
import android.os.Handler;
import android.util.Pair;
import android.util.TypedValue;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.core.graphics.TypefaceCompat;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.trackselection.MappingTrackSelector;
import androidx.media3.exoplayer.util.EventLogger;
import org.jellyfin.androidtv.util.DeviceMemoryKt;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.ts.TsExtractor;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.PlayerView;

import org.jellyfin.androidtv.R;
import org.jellyfin.androidtv.data.compat.StreamInfo;
import org.jellyfin.androidtv.preference.UserPreferences;
import org.jellyfin.androidtv.preference.constant.BufferLength;
import org.jellyfin.androidtv.preference.constant.ZoomMode;
import org.jellyfin.sdk.api.client.ApiClient;
import org.jellyfin.sdk.model.api.MediaStream;
import org.jellyfin.sdk.model.api.MediaStreamType;
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod;
import org.koin.java.KoinJavaComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import io.github.peerless2012.ass.media.AssHandler;
import io.github.peerless2012.ass.media.AssHandlerConfig;
import io.github.peerless2012.ass.media.factory.AssRenderersFactory;
import io.github.peerless2012.ass.media.kt.AssPlayerKt;
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory;
import io.github.peerless2012.ass.media.type.AssRenderType;
import io.github.peerless2012.ass.media.widget.AssSubtitleView;
import timber.log.Timber;

@OptIn(markerClass = UnstableApi.class)
public class VideoManager {
    private ZoomMode mZoomMode;
    private Activity mActivity;
    private final AudioNightModeEffect nightModeEffect = new AudioNightModeEffect();
    // libass keeps fonts and its renderer in native memory until released
    private AssHandler mAssHandler;

    private PlaybackControllerNotifiable mPlaybackControllerNotifiable;
    private PlaybackOverlayFragmentHelper _helper;
    public ExoPlayer mExoPlayer;
    public BufferLength configuredBufferLength = BufferLength.AUTO;
    private PlayerView mExoPlayerView;
    private Handler mHandler = new Handler();

    private long mMetaDuration = -1;
    private long lastExoPlayerPosition = -1;
    private boolean nightModeEnabled;
    private volatile long subtitleDelayMs;
    private volatile long audioDelayMs;
    private java.util.UUID subtitleTimingItem;

    public void setSubtitleTimingItem(java.util.UUID itemId) {
        if (!java.util.Objects.equals(itemId, subtitleTimingItem)) { subtitleDelayMs = 0; audioDelayMs = 0; }
        subtitleTimingItem = itemId;
    }

    public long getAudioDelayMs() { return audioDelayMs; }
    public void setAudioDelayMs(long delayMs) { audioDelayMs = Math.max(-2000, Math.min(2000, delayMs)); }
    public boolean isAudioTimingAvailable() {
        return mExoPlayer != null && !(mExoPlayer.getTrackSelector() instanceof DefaultTrackSelector
                && ((DefaultTrackSelector) mExoPlayer.getTrackSelector()).getParameters().tunnelingEnabled)
                && mExoPlayer.getCurrentTracks().getGroups().stream().anyMatch(group -> group.getType() == C.TRACK_TYPE_VIDEO && group.isSelected());
    }

    public long getSubtitleDelayMs() { return subtitleDelayMs; }

    public void setSubtitleDelayMs(long delayMs) {
        subtitleDelayMs = Math.max(-30000, Math.min(30000, delayMs));
        // Reload cues discarded at the previous timing position, including when moving earlier.
        if (mExoPlayer != null && mExoPlayer.isCurrentMediaItemSeekable())
            mExoPlayer.seekTo(mExoPlayer.getCurrentPosition());
    }

    public boolean isContracted = false;

    private final UserPreferences userPreferences = KoinJavaComponent.get(UserPreferences.class);
    private final HttpDataSource.Factory exoPlayerHttpDataSourceFactory = KoinJavaComponent.get(HttpDataSource.Factory.class);

    public VideoManager(@NonNull Activity activity, @NonNull View view, @NonNull PlaybackOverlayFragmentHelper helper) {
        mActivity = activity;
        _helper = helper;
        nightModeEnabled = userPreferences.get(UserPreferences.Companion.getAudioNightMode());

        boolean assDirectPlay = userPreferences.get(UserPreferences.Companion.getAssDirectPlay());
        AssHandler assHandler = assDirectPlay ? new AssHandler(AssRenderType.OVERLAY_OPEN_GL, new AssHandlerConfig()) : null;
        mAssHandler = assHandler;

        mExoPlayer = configureExoplayerBuilder(activity, assHandler).build();

        // Test builds always log player events, so a problem a tester hits can be read from the log
        if (userPreferences.get(UserPreferences.Companion.getDebuggingEnabled()) || org.jellyfin.androidtv.BuildConfig.VERSION_NAME.contains("-test")) {
            mExoPlayer.addAnalyticsListener(new EventLogger());
        }

        // Volume normalisation (audio night mode).
        if (nightModeEnabled) {
            mExoPlayer.addAnalyticsListener(new AnalyticsListener() {
                @Override
                public void onAudioSessionIdChanged(AnalyticsListener.EventTime eventTime, int audioSessionId) {
                    nightModeEffect.attach(audioSessionId);
                }
            });
        }

        mExoPlayerView = view.findViewById(R.id.exoPlayerView);
        mExoPlayerView.setPlayer(mExoPlayer);
        int strokeColor = userPreferences.get(UserPreferences.Companion.getSubtitleTextStrokeColor()).intValue();
        int textWeight = userPreferences.get(UserPreferences.Companion.getSubtitlesTextWeight());
        CaptionStyleCompat subtitleStyle = new CaptionStyleCompat(
                userPreferences.get(UserPreferences.Companion.getSubtitlesTextColor()).intValue(),
                userPreferences.get(UserPreferences.Companion.getSubtitlesBackgroundColor()).intValue(),
                Color.TRANSPARENT,
                Color.alpha(strokeColor) == 0 ? CaptionStyleCompat.EDGE_TYPE_NONE : CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                strokeColor,
                TypefaceCompat.create(activity, Typeface.DEFAULT, textWeight, false)
        );
        mExoPlayerView.getSubtitleView().setFixedTextSize(TypedValue.COMPLEX_UNIT_DIP, userPreferences.get(UserPreferences.Companion.getSubtitlesTextSize()));
        mExoPlayerView.getSubtitleView().setBottomPaddingFraction(userPreferences.get(UserPreferences.Companion.getSubtitlesOffsetPosition()));
        mExoPlayerView.getSubtitleView().setStyle(subtitleStyle);
        mExoPlayerView.getSubtitleView().setAlpha(Math.max(25, Math.min(100, userPreferences.get(UserPreferences.Companion.getSubtitleBrightness()))) / 100f);

        if (assHandler != null) {
            assHandler.init(mExoPlayer);
            mExoPlayerView.getSubtitleView().addView(new AssSubtitleView(mActivity, assHandler));
        }

        mExoPlayer.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                Timber.e("***** Got error from player");
                if (mPlaybackControllerNotifiable != null) mPlaybackControllerNotifiable.onError();
                stopProgressLoop();
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (isPlaying) {
                    if (mPlaybackControllerNotifiable != null) mPlaybackControllerNotifiable.onPrepared();
                    startProgressLoop();
                    _helper.setScreensaverLock(true);
                } else {
                    stopProgressLoop();
                    _helper.setScreensaverLock(false);
                }
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    Timber.d("Player is buffering");
                }

                if (playbackState == Player.STATE_ENDED) {
                    if (mPlaybackControllerNotifiable != null) mPlaybackControllerNotifiable.onCompletion();
                    stopProgressLoop();
                }
            }

            @Override
            public void onPlaybackParametersChanged(@NonNull PlaybackParameters playbackParameters) {
                if (mPlaybackControllerNotifiable != null) {
                    mPlaybackControllerNotifiable.onPlaybackSpeedChange(playbackParameters.speed);
                }
            }

            @Override
            public void onPositionDiscontinuity(@NonNull Player.PositionInfo oldPosition, @NonNull Player.PositionInfo newPosition, int reason) {
                // discontinuity for reason internal usually indicates an error, and that the player will reset to its default timestamp
                if (reason == Player.DISCONTINUITY_REASON_INTERNAL) {
                    Timber.i("Caught player discontinuity (reason internal) - oldPos: %s newPos: %s", oldPosition.positionMs, newPosition.positionMs);
                }
            }

            @Override
            public void onTimelineChanged(@NonNull Timeline timeline, int reason) {
                Timber.d("Caught player timeline change - reason: %s", reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED ? "PLAYLIST_CHANGED" : "SOURCE_UPDATE");
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                Timber.d("Tracks changed");
                preferOriginalVideoVariant(tracks);
                applyStartingAudioTrack(tracks);
            }
        });
    }

    /**
     * When Jellyfin copies HDR video it also offers SDR re-encoded variants at the same bitrate,
     * listed after the original. ExoPlayer can rank a Dolby Vision original below them, turning an
     * audio-only conversion into a full SDR video re-encode, so keep the original when the device
     * can attempt it. The profile only declares formats the device reported support for.
     */
    private void preferOriginalVideoVariant(Tracks tracks) {
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO || group.length < 2 || !group.isSelected()) continue;
            if (group.isTrackSelected(0) || !group.isTrackSupported(0, true)) return;
            if (mExoPlayer.getTrackSelectionParameters().overrides.containsKey(group.getMediaTrackGroup())) return;

            Timber.i("Selecting the original video variant (%s)", group.getTrackFormat(0).codecs);
            mExoPlayer.setTrackSelectionParameters(mExoPlayer.getTrackSelectionParameters().buildUpon()
                    .setOverrideForType(new TrackSelectionOverride(group.getMediaTrackGroup(), 0))
                    .build());
            return;
        }
    }

    // Without this the player starts on the track the file marks as default (often TrueHD) and
    // the chosen track, such as Dolby Digital for a soundbar, was never selected
    private int startingAudioIndex = -1;
    @Nullable private volatile List<MediaStream> startingAudioStreams = null;
    // Read by the track selector on the playback thread
    private volatile int startingAudioStreamIndex = -1;

    /** Selects this audio track as soon as the next stream's tracks are known, before playback starts. */
    public void setStartingAudioTrack(int index, @Nullable List<MediaStream> allStreams) {
        startingAudioIndex = index;
        startingAudioStreams = allStreams;
        startingAudioStreamIndex = index;
    }

    /**
     * Picks the chosen audio track in the player's first selection. Switching to it right after
     * meant the new track's audio buffered from scratch, which kept a Dolby Digital start waiting
     * about a second after the picture was ready. A later choice made in the player still wins.
     */
    @Nullable
    private Pair<ExoTrackSelection.Definition, Integer> startingAudioSelection(MappingTrackSelector.MappedTrackInfo info, int[][][] formatSupports) {
        int streamIndex = startingAudioStreamIndex;
        if (streamIndex < 0) return null;

        List<Integer> audioIds = new ArrayList<>();
        for (int renderer = 0; renderer < info.getRendererCount(); renderer++) {
            if (info.getRendererType(renderer) != C.TRACK_TYPE_AUDIO) continue;
            TrackGroupArray groups = info.getTrackGroups(renderer);
            for (int g = 0; g < groups.length; g++) {
                Integer id = parseGroupId(groups.get(g).id);
                if (id != null && !audioIds.contains(id)) audioIds.add(id);
            }
        }
        int trackId = PlayerTrackMapping.INSTANCE.playerTrackForStreamIndex(streamIndex, MediaStreamType.AUDIO, audioIds, PlayerTrackMapping.streams(startingAudioStreams));
        if (trackId < 0) return null;

        for (int renderer = 0; renderer < info.getRendererCount(); renderer++) {
            if (info.getRendererType(renderer) != C.TRACK_TYPE_AUDIO) continue;
            TrackGroupArray groups = info.getTrackGroups(renderer);
            for (int g = 0; g < groups.length; g++) {
                TrackGroup group = groups.get(g);
                Integer id = parseGroupId(group.id);
                if (id == null || id != trackId) continue;
                if (RendererCapabilities.getFormatSupport(formatSupports[renderer][g][0]) != C.FORMAT_HANDLED) continue;
                return Pair.create(new ExoTrackSelection.Definition(group, 0), renderer);
            }
        }
        return null;
    }

    private void applyStartingAudioTrack(Tracks tracks) {
        if (startingAudioIndex < 0 || !tracks.containsType(C.TRACK_TYPE_AUDIO)) return;

        int index = startingAudioIndex;
        startingAudioIndex = -1;
        if (getExoPlayerTrack(MediaStreamType.AUDIO, startingAudioStreams) == index) return;

        Timber.i("Starting on audio stream %s", index);
        if (!setExoPlayerTrack(index, MediaStreamType.AUDIO, startingAudioStreams)) {
            Timber.w("Couldn't start on audio stream %s", index);
        }
    }

    public void subscribe(@NonNull PlaybackControllerNotifiable notifier) {
        mPlaybackControllerNotifiable = notifier;
    }

    private int determineExoPlayerExtensionRendererMode() {
        if (userPreferences.get(UserPreferences.Companion.getPreferExoPlayerFfmpeg())) {
            return DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER;
        }

        return DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON;
    }

    /**
     * Configures Exoplayer for video playback. Initially we try with core decoders, but allow
     * ExoPlayer to silently fallback to software renderers.
     *
     * @param context The associated context
     * @return A configured builder for Exoplayer
     */
    private static final int LOW_MEMORY_BUFFER_BYTES = 128 * 1024 * 1024;

    private ExoPlayer.Builder configureExoplayerBuilder(Context context, AssHandler assHandler) {
        ExoPlayer.Builder exoPlayerBuilder = new ExoPlayer.Builder(context);
        DefaultRenderersFactory defaultRendererFactory = new DefaultRenderersFactory(context) {
            @Override
            protected androidx.media3.exoplayer.audio.AudioSink buildAudioSink(Context context, boolean enableFloatOutput, boolean enableAudioOutputPlaybackParams) {
                return new PassthroughAwareAudioSink(new androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                        .setAudioTrackProvider(new GuardedAudioTrackProvider())
                        .build());
            }
        };
        defaultRendererFactory.setEnableDecoderFallback(true);
        defaultRendererFactory.setExtensionRendererMode(determineExoPlayerExtensionRendererMode());

        DefaultTrackSelector trackSelector = new DefaultTrackSelector(context) {
            @Nullable
            @Override
            protected Pair<ExoTrackSelection.Definition, Integer> selectAudioTrack(
                    MappingTrackSelector.MappedTrackInfo mappedTrackInfo,
                    int[][][] rendererFormatSupports,
                    int[] rendererMixedMimeTypeAdaptationSupports,
                    Parameters params) throws ExoPlaybackException {
                Pair<ExoTrackSelection.Definition, Integer> starting = startingAudioSelection(mappedTrackInfo, rendererFormatSupports);
                if (starting != null) return starting;
                return super.selectAudioTrack(mappedTrackInfo, rendererFormatSupports, rendererMixedMimeTypeAdaptationSupports, params);
            }
        };
        trackSelector.setParameters(trackSelector.buildUponParameters()
                .setAudioOffloadPreferences(new TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                        .build()
                )
                .setAllowInvalidateSelectionsOnRendererCapabilitiesChange(true)
                .build()
        );
        exoPlayerBuilder.setTrackSelector(trackSelector);

        DefaultExtractorsFactory extractorsFactory = new DefaultExtractorsFactory().setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 3);
        extractorsFactory.setConstantBitrateSeekingEnabled(true);
        extractorsFactory.setConstantBitrateSeekingAlwaysEnabled(true);
        DefaultDataSource.Factory dataSourceFactory = new DefaultDataSource.Factory(context, exoPlayerHttpDataSourceFactory);
        if (assHandler != null) {
            AssSubtitleParserFactory assSubtitleParserFactory = new AssSubtitleParserFactory(assHandler);
            ExtractorsFactory assExtractorsFactory = AssPlayerKt.withAssMkvSupport(extractorsFactory, assSubtitleParserFactory, assHandler);
            DefaultMediaSourceFactory mediaSourceFactory = new DefaultMediaSourceFactory(dataSourceFactory, assExtractorsFactory);
            mediaSourceFactory.setSubtitleParserFactory(assSubtitleParserFactory);
            exoPlayerBuilder.setMediaSourceFactory(mediaSourceFactory);
        } else {
            exoPlayerBuilder.setMediaSourceFactory(new DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory));
        }

        androidx.media3.exoplayer.RenderersFactory subtitleFactory = assHandler != null
                ? new AssRenderersFactory(assHandler, defaultRendererFactory) : defaultRendererFactory;
        exoPlayerBuilder.setRenderersFactory((handler, videoListener, audioListener, textOutput, metadataOutput) -> {
            androidx.media3.exoplayer.Renderer[] renderers = subtitleFactory.createRenderers(handler, videoListener, audioListener, textOutput, metadataOutput);
            for (int i = 0; i < renderers.length; i++) {
                if (renderers[i].getTrackType() == C.TRACK_TYPE_TEXT || renderers[i] instanceof io.github.peerless2012.ass.media.render.AssRenderer)
                    renderers[i] = new SubtitleTimingRenderer(renderers[i], () -> subtitleDelayMs - audioDelayMs);
                if (renderers[i].getTrackType() == C.TRACK_TYPE_VIDEO)
                    renderers[i] = new AudioTimingRenderer(renderers[i], () -> audioDelayMs);
            }
            return renderers;
        });

        BufferLength bufferLength = userPreferences.get(UserPreferences.Companion.getBufferLength());
        configuredBufferLength = bufferLength;
        DefaultLoadControl.Builder loadControl = new DefaultLoadControl.Builder();
        if (bufferLength == BufferLength.LARGE) {
            loadControl.setBufferDurationsMs(50_000, 120_000, 2_500, 5_000);
        } else if (bufferLength == BufferLength.EXTRA_LARGE) {
            loadControl.setBufferDurationsMs(80_000, 240_000, 5_000, 10_000);
        }
        // On 2 GB devices like the Fire TV Stick 4K Max, a full buffer of a high-bitrate 4K title
        // plus the decoder's own memory got the app closed for low memory after long seeks.
        // The cap still keeps about 38 seconds of a 27 Mbps stream the server converts; 64 MB
        // (19 seconds) stalled over the internet whenever the connection slowed for a moment.
        // The buffer lives in the app's own heap, so it also stays within a third of the heap limit
        if (DeviceMemoryKt.isLowMemoryDevice(context)) {
            int bufferBytes = (int) Math.min(LOW_MEMORY_BUFFER_BYTES, Runtime.getRuntime().maxMemory() / 3);
            loadControl.setTargetBufferBytes(bufferBytes).setPrioritizeTimeOverSizeThresholds(false);
            Timber.i("Low-memory device: video buffer capped at %d MB", bufferBytes / (1024 * 1024));
        }
        exoPlayerBuilder.setLoadControl(loadControl.build());

        exoPlayerBuilder.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(), true);

        return exoPlayerBuilder;
    }

    public boolean isInitialized() {
        return mExoPlayer != null;
    }

    public @NonNull ZoomMode getZoomMode() {
        return mZoomMode;
    }

    public void setZoom(@NonNull ZoomMode mode) {
        mZoomMode = mode;
        switch (mode) {
            case FIT:
                mExoPlayerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                break;
            case AUTO_CROP:
                mExoPlayerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
                break;
            case STRETCH:
                mExoPlayerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
                break;
        }
    }

    public void setMetaDuration(long duration) {
        mMetaDuration = duration;
    }

    public long getDuration() {
        return isInitialized() && mExoPlayer.getDuration() > 0 ? mExoPlayer.getDuration() : mMetaDuration;
    }

    public long getBufferedPosition() {
        if (!isInitialized())
            return -1;

        long bufferedPosition = mExoPlayer.getBufferedPosition();

        if (bufferedPosition > -1 && bufferedPosition < getDuration()) {
            return bufferedPosition;
        }
        return -1;
    }

    public long getCurrentPosition() {
        if (mExoPlayer == null || !isPlaying()) {
            return lastExoPlayerPosition == -1 ? 0 : lastExoPlayerPosition;
        } else {
            long mExoPlayerCurrentPosition = mExoPlayer.getCurrentPosition();
            lastExoPlayerPosition = mExoPlayerCurrentPosition;
            return mExoPlayerCurrentPosition;
        }
    }

    public boolean isPlaying() {
        return mExoPlayer.isPlaying();
    }

    public void start() {
        if (mExoPlayer == null) {
            Timber.e("mExoPlayer should not be null!!");
            _helper.getFragment().closePlayer();
            return;
        }
        mExoPlayer.setPlayWhenReady(true);
        normalWidth = mExoPlayerView.getLayoutParams().width;
        normalHeight = mExoPlayerView.getLayoutParams().height;
    }

    public void play() {
        mExoPlayer.setPlayWhenReady(true);
    }

    public void pause() {
        mExoPlayer.setPlayWhenReady(false);
    }

    public void stopPlayback() {
        if (mExoPlayer != null) {
            mExoPlayer.stop();

            mExoPlayer.setTrackSelectionParameters(mExoPlayer.getTrackSelectionParameters()
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .build());
        }

        stopProgressLoop();
    }

    public boolean isSeekable() {
        if (!isInitialized())
            return false;

        boolean canSeek = mExoPlayer.isCurrentMediaItemSeekable();
        Timber.d("current media item is%s seekable", canSeek ? "" : " not");
        return canSeek;
    }

    public long seekTo(long pos) {
        if (!isInitialized())
            return -1;

        Timber.i("Exo length in seek is: %d", getDuration());
        mExoPlayer.seekTo(pos);
        return pos;
    }

    private int getSubtitleSelectionFlags(MediaStream mediaStream) {
        int flags = 0;
        if (mediaStream.isDefault()) flags &= C.SELECTION_FLAG_DEFAULT;
        if (mediaStream.isForced()) flags &= C.SELECTION_FLAG_FORCED;
        return flags;
    }

    public void setMediaStreamInfo(ApiClient api, StreamInfo streamInfo) {
        setMediaStreamInfo(api, streamInfo, 0);
    }

    /** Turns embedded and external subtitle tracks off or back on, before the next stream loads. */
    public void setTextTracksDisabled(boolean disabled) {
        if (mExoPlayer == null) return;
        mExoPlayer.setTrackSelectionParameters(mExoPlayer.getTrackSelectionParameters()
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
                .build());
    }

    /** Loads the stream, starting at [startPositionMs] when it's above zero. */
    public void setMediaStreamInfo(ApiClient api, StreamInfo streamInfo, long startPositionMs) {
        String path = streamInfo.getMediaUrl();
        if (path == null) {
            Timber.w("Video path is null cannot continue");
            return;
        }
        Timber.i("Video path set to: %s", path);

        try {
            // Add external subtitles
            List<MediaItem.SubtitleConfiguration> subtitleConfigurations = new ArrayList<>();
            for (MediaStream mediaStream : streamInfo.getMediaSource().getMediaStreams()) {
                if (mediaStream.getType() != MediaStreamType.SUBTITLE) continue;

                if (mediaStream.getDeliveryMethod() == SubtitleDeliveryMethod.EXTERNAL) {
                    Uri subtitleUri = Uri.parse(api.createUrl(mediaStream.getDeliveryUrl(), Collections.emptyMap(), Collections.emptyMap(), true));
                    MediaItem.SubtitleConfiguration subtitleConfiguration = new MediaItem.SubtitleConfiguration.Builder(subtitleUri)
                            .setId("JF_EXTERNAL:" + String.valueOf(mediaStream.getIndex()))
                            .setMimeType(VideoManagerHelperKt.getSubtitleMediaStreamCodec(mediaStream))
                            .setLanguage(mediaStream.getLanguage())
                            .setLabel(mediaStream.getDisplayTitle())
                            .setSelectionFlags(getSubtitleSelectionFlags(mediaStream))
                            .build();
                    Timber.i("Adding subtitle track %s of type %s", subtitleConfiguration.uri, subtitleConfiguration.mimeType);
                    subtitleConfigurations.add(subtitleConfiguration);
                }
            }

            MediaItem mediaItem = new MediaItem.Builder()
                    .setUri(Uri.parse(path))
                    .setSubtitleConfigurations(subtitleConfigurations)
                    .build();

            if (startPositionMs > 0) mExoPlayer.setMediaItem(mediaItem, startPositionMs);
            else mExoPlayer.setMediaItem(mediaItem);
            mExoPlayer.prepare();
        } catch (IllegalStateException e) {
            Timber.e(e, "Unable to set video path.  Probably backing out.");
        }
    }

    @Nullable
    private static Integer parseGroupId(String groupId) {
        try {
            return Integer.parseInt(groupId.contains(":") ? groupId.split(":")[1] : groupId);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The player's group ids for one track type, in the player's order. */
    private List<Integer> playerTrackIds(@C.TrackType int trackType) {
        List<Integer> ids = new ArrayList<>();
        for (Tracks.Group groupInfo : mExoPlayer.getCurrentTracks().getGroups()) {
            if (groupInfo.getType() != trackType) continue;
            Integer id = parseGroupId(groupInfo.getMediaTrackGroup().id);
            if (id != null && !ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    public int getExoPlayerTrack(@Nullable org.jellyfin.sdk.model.api.MediaStreamType streamType, @Nullable List<org.jellyfin.sdk.model.api.MediaStream> allStreams) {
        if (!isInitialized() || streamType == null || allStreams == null)
            return -1;
        if (streamType != org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE && streamType != org.jellyfin.sdk.model.api.MediaStreamType.AUDIO)
            return -1;

        int chosenTrackType = streamType == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE ? C.TRACK_TYPE_TEXT : C.TRACK_TYPE_AUDIO;

        int matchedIndex = -2;
        Tracks exoTracks = mExoPlayer.getCurrentTracks();
        for (Tracks.Group groupInfo : exoTracks.getGroups()) {
            if (matchedIndex > -2)
                break;
            // Group level information.
            @C.TrackType int trackType = groupInfo.getType();
            TrackGroup group = groupInfo.getMediaTrackGroup();
            for (int i = 0; i < group.length; i++) {
                if (trackType == chosenTrackType) {
                    if (groupInfo.isTrackSelected(i)) {
                        // we found the track, set to -1 first to handle failed int parsing
                        matchedIndex = -1;
                        int id;
                        try {
                            if (group.id.contains(":")) {
                                id = Integer.parseInt(group.id.split(":")[1]);
                            } else {
                                id = Integer.parseInt(group.id);
                            }
                        } catch (NumberFormatException e) {
                            Timber.w("failed to parse group ID [%s]", group.id);
                            break;
                        }
                        matchedIndex = id;
                        break;
                    }
                }
            }
        }

        // the player's track numbers skip streams it doesn't read, such as an MP4 data track
        int exoTrackID = PlayerTrackMapping.INSTANCE.streamIndexForPlayerTrack(matchedIndex, streamType, playerTrackIds(chosenTrackType), PlayerTrackMapping.streams(allStreams));
        if (exoTrackID < 0)
            return -1;

        Timber.d("re-retrieved exoplayer track index %s", exoTrackID);
        return exoTrackID;
    }

    public boolean setExoPlayerTrack(int index, @Nullable org.jellyfin.sdk.model.api.MediaStreamType streamType, @Nullable List<org.jellyfin.sdk.model.api.MediaStream> allStreams) {
        if (!isInitialized() || allStreams == null || allStreams.isEmpty() || streamType != org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE && streamType != org.jellyfin.sdk.model.api.MediaStreamType.AUDIO)
            return false;

        int chosenTrackType = streamType == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE ? C.TRACK_TYPE_TEXT : C.TRACK_TYPE_AUDIO;

        // Make sure the index is present
        Optional<MediaStream> candidateOptional = allStreams.stream().filter(stream -> stream.getIndex() == index && !stream.isExternal() && stream.getType() == streamType).findFirst();
        if (!candidateOptional.isPresent()) return false;

        int exoTrackID = PlayerTrackMapping.INSTANCE.playerTrackForStreamIndex(index, streamType, playerTrackIds(chosenTrackType), PlayerTrackMapping.streams(allStreams));
        if (exoTrackID < 0)
            return false;

        // print the streams for debugging
        for (MediaStream stream : allStreams) {
            Timber.d("MediaStream track %s type %s label %s codec %s isExternal %s", stream.getIndex(), stream.getType(), stream.getTitle(), stream.getCodec(), stream.isExternal());
        }

        // design choices for exoplayer track selection overrides:
        // * build upon the prior parameters so we can mix overrides of different track types without erasing priors
        //
        // * for subtitles (not currently used) - use setDisabledTrackTypes to disable or enable exoplayer handing subtitles
        //   if we want most formats to be handled by the external subtitle handler (which has adjustable size, background), we leave sub track selection disabled
        //   if we decide to use exoplayer to render a specific subtitle format, allow subtitle track selection and restrict selection to the chosen group

        Tracks exoTracks = mExoPlayer.getCurrentTracks();
        TrackGroup matchedGroup = null;
        for (Tracks.Group groupInfo : exoTracks.getGroups()) {
            // Group level information.
            @C.TrackType int trackType = groupInfo.getType();
            TrackGroup group = groupInfo.getMediaTrackGroup();
            for (int i = 0; i < group.length; i++) {
                // Individual track information.
                boolean isSupported = groupInfo.isTrackSupported(i);
                boolean isSelected = groupInfo.isTrackSelected(i);
                Format trackFormat = group.getFormat(i);

                Timber.i("track %s group %s/%s trackType %s label %s mime %s isSelected %s isSupported %s",
                        trackFormat.id, i + 1, group.length, trackType, trackFormat.label, trackFormat.sampleMimeType, isSelected, isSupported);

                if (trackType != chosenTrackType)
                    continue;

                int id;
                try {
                    if (group.id.contains(":")) {
                        id = Integer.parseInt(group.id.split(":")[1]);
                    } else {
                        id = Integer.parseInt(group.id);
                    }
                    if (id != exoTrackID)
                        continue;
                } catch (NumberFormatException e) {
                    Timber.w("failed to parse group ID [%s]", group.id);
                    continue;
                }

                if (!groupInfo.isTrackSupported(i)) {
                    Timber.d("track is not compatible");
                    return false;
                }

                if (groupInfo.isTrackSelected(i)) {
                    Timber.d("track is already selected");
                    return true;
                }

                Timber.i("matched exoplayer track %s to mediaStream track %s", trackFormat.id, index);
                matchedGroup = group;
            }
        }

        if (matchedGroup == null)
            return false;

        try {
            TrackSelectionParameters.Builder mExoPlayerSelectionParams = mExoPlayer.getTrackSelectionParameters().buildUpon();
            mExoPlayerSelectionParams.setOverrideForType(new TrackSelectionOverride(matchedGroup, 0));
            mExoPlayer.setTrackSelectionParameters(mExoPlayerSelectionParams.build());
        } catch (Exception e) {
            Timber.w("Error setting track selection");
            return false;
        }
        return true;
    }

    public float getPlaybackSpeed() {
        if (!isInitialized()) {
            return 1.0f;
        } else {
            return mExoPlayer.getPlaybackParameters().speed;
        }
    }

    public void setPlaybackSpeed(float speed) {
        if (speed < 0.25) {
            Timber.w("Invalid playback speed requested: %f", speed);
            return;
        }
        Timber.d("Setting playback speed: %f", speed);

        mExoPlayer.setPlaybackParameters(new PlaybackParameters(speed));
    }

    public void destroy() {
        mPlaybackControllerNotifiable = null;
        stopPlayback();
        releasePlayer();
        if (mAssHandler != null) {
            mAssHandler.release();
            mAssHandler = null;
        }
    }

    private void releasePlayer() {
        nightModeEffect.close();
        _helper.setScreensaverLock(false);
        if (mExoPlayer != null) {
            mExoPlayerView.setPlayer(null);
            mExoPlayer.release();
            mExoPlayer = null;
        }
    }

    int normalWidth;
    int normalHeight;

    // Share of the screen height covered by the player controls band
    private static final float CONTROLS_BAND_FRACTION = 0.24f;

    /** Moves subtitles above the player controls while they are open, and back afterwards. */
    public void setSubtitlesRaised(boolean raised) {
        if (mExoPlayerView == null || mExoPlayerView.getSubtitleView() == null) return;
        View subtitles = mExoPlayerView.getSubtitleView();
        float offset = userPreferences.get(UserPreferences.Companion.getSubtitlesOffsetPosition());
        float lift = raised ? Math.max(0f, CONTROLS_BAND_FRACTION - offset) * subtitles.getHeight() : 0f;
        subtitles.animate().translationY(-lift).setDuration(200).start();
    }

    public void contractVideo(int height) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mExoPlayerView.getLayoutParams();
        if (isContracted) return;

        int sw = mActivity.getWindow().getDecorView().getWidth();
        int sh = mActivity.getWindow().getDecorView().getHeight();
        float ar = (float) sw / sh;
        lp.height = height;
        lp.width = (int) Math.ceil(height * ar);
        lp.rightMargin = ((lp.width - normalWidth) / 2) - 110;
        lp.bottomMargin = ((lp.height - normalHeight) / 2) - 50;

        mExoPlayerView.setLayoutParams(lp);
        mExoPlayerView.invalidate();

        isContracted = true;
    }

    public void setVideoFullSize(boolean force) {
        if (normalHeight == 0) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mExoPlayerView.getLayoutParams();
        if (force) {
            lp.height = -1;
            lp.width = -1;
        } else {
            lp.height = normalHeight;
            lp.width = normalWidth;
        }

        lp.rightMargin = 0;
        lp.bottomMargin = 0;
        mExoPlayerView.setLayoutParams(lp);
        mExoPlayerView.invalidate();

        isContracted = false;
    }

    private Runnable progressLoop;

    private void startProgressLoop() {
        stopProgressLoop();
        progressLoop = new Runnable() {
            @Override
            public void run() {
                if (mPlaybackControllerNotifiable != null) mPlaybackControllerNotifiable.onProgress();
                mHandler.postDelayed(this, 500);
            }
        };
        mHandler.post(progressLoop);
    }

    private void stopProgressLoop() {
        if (progressLoop != null) {
            mHandler.removeCallbacks(progressLoop);
        }
    }
}
