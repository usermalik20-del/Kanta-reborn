package ph.kanta.reborn;

import android.content.Context;
import android.graphics.*;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import ph.kanta.reborn.StageMediaSource;
import ph.kanta.reborn.stage.ScoreOverlay;
import ph.kanta.reborn.ui.components.UpNextTicker;

/** Lifecycle-bound visual output. Karaoke state and its clock stay in SessionController. */
// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class StageSurface extends FrameLayout implements TextureView.SurfaceTextureListener {
  private final SessionController session;
  private final TextureView video;
  private final StageView lyrics;
  private final ph.kanta.reborn.stage.StageSongBadge songBadge;
  private MediaPlayer player;
  private Surface surface;
  private StageMediaSource attempted;
  private long generation = -1;
  private boolean active = true, prepared, mediaLive, cameraLive;
  private final ph.kanta.reborn.stage.StagePresenceOverlay presence;
  private final ph.kanta.reborn.stage.InterludeVideoHost interludeVideoHost;
  private final UpNextTicker upNextTicker;
  private int topOverlayInset, bottomOverlayInset;
  private final ScoreOverlay scoreOverlay;
  private final android.os.Handler scoreHandler = new android.os.Handler(android.os.Looper.getMainLooper());
  private Runnable pendingScoreReveal;

  StageSurface(Context context, SessionController session) { this(context, session, null); }

  StageSurface(Context context, SessionController session, UpNextTicker suppliedTicker) {
    super(context);
    this.session = session;
    video = new TextureView(context);
    video.setOpaque(false);
    video.setSurfaceTextureListener(this);
    video.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    addView(video, new FrameLayout.LayoutParams(-1, -1));
    interludeVideoHost = new ph.kanta.reborn.stage.InterludeVideoHost(context, session);
    addView(interludeVideoHost.view(), 1, new FrameLayout.LayoutParams(-1, -1));
    lyrics = new StageView(context, session);
    lyrics.setTag("kanta.fullscreen.lyrics");
    addView(lyrics, new FrameLayout.LayoutParams(-1, -1));
    songBadge = new ph.kanta.reborn.stage.StageSongBadge(context);
    songBadge.setTag("kanta.fullscreen.song-badge");
    // Fullscreen karaoke standby: the same code prompt the main stage shows when no song
    // is up, plus a live frame counter that proves the background video is really playing.
    presence = new ph.kanta.reborn.stage.StagePresenceOverlay(context);
    presence.setTag("kanta.fullscreen.presence");
    presence.setInteractive(false);
    addView(presence, new FrameLayout.LayoutParams(-1, -1));
    // Score overlay for fullscreen score reveal.
    scoreOverlay = new ScoreOverlay(context);
    addView(scoreOverlay, new FrameLayout.LayoutParams(-1, -1));
    scoreOverlay.setVisibility(GONE);
    // Fullscreen places the ticker below its transport, while the normal Stage keeps its inset.
    upNextTicker = suppliedTicker == null ? new UpNextTicker(context) : suppliedTicker;
    FrameLayout.LayoutParams tickerParams = new FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
    tickerParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    if (suppliedTicker == null) addView(upNextTicker, tickerParams);
    upNextTicker.addOnLayoutChangeListener((v, l, t, right, bottom, oldL, oldT, oldR, oldB) -> updateTickerInsets());
    // The song badge sits above every stage overlay; its anchor insets are applied on the
    // first window-insets pass after attach.
    addView(songBadge, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

    setMinimumHeight((int) (220 * getResources().getDisplayMetrics().density));
  }

  ph.kanta.reborn.stage.StageSongBadge songBadge() { return songBadge; }

  void setEnteredCode(String entry) {
    presence.setEnteredCode(entry);
  }

  void setFullscreenMode(boolean value) {
    lyrics.setFullscreenMode(value);
  }

  void setVisualActive(boolean value) {
    active = value;
    upNextTicker.setVisualActive(value && session.foreground);
    if (!value) {
      closeVideo();
      attempted = null;
    } else refresh();
  }

  /** Shows the score reveal on the fullscreen surface. */
  void showScore(ph.kanta.reborn.stage.StagePresenter.ScoreResult score) {
    scoreHandler.removeCallbacks(pendingScoreReveal);
    scoreOverlay.setBandVideo(session.scoreVideoFor(score.tier), session.scoreVideoDurationMs(score.tier));
    long celebration = ph.kanta.reborn.core.score.ScoreCelebrationPlan.durationFor(score.tier);
    scoreOverlay.show(score, celebration, () -> {
      // Score dismissed - the celebration has its own bounded duration.
    });
    presence.setVisibility(GONE);
  }

  /** Font selection lives in FontStore, outside the style snapshot: redraw so the
   *  draw-path typeface diff applies the new face to an idle stage. */
  void fontChanged() {
    if (lyrics != null) lyrics.invalidate();
  }

  void refresh() {
    // The interlude clip sits behind the text and only follows the session here.
    interludeVideoHost.sync();
    // Fullscreen standby: shown while no song is on the stage. It sits above the rendered
    // video, so the moving background stays the evidence of a live stage.
    boolean standby = session.current == null && !session.isPlaying();
    songBadge.bind(session.currentSong());
    if (presence != null) {
      presence.setVisibility(standby ? VISIBLE : GONE);
      if (standby) presence.bind(null);
    }
    lyrics.setStandbyMode(standby);
    StageMediaSource wanted =
        active && session.foreground && !session.cameraPreviewEnabled ? session.stageVideo() : null;
    if (generation != session.visualGeneration
        || (attempted != null && !attempted.equals(wanted))
        || wanted == null) {
      closeVideo();
      attempted = null;
      generation = session.visualGeneration;
    }
    if (wanted != null && attempted == null && video.isAvailable() && isAttachedToWindow())
      prepare(wanted);
    lyrics.mediaVisible(mediaLive || cameraLive);
    lyrics.refresh();

    java.util.List<ph.kanta.reborn.core.ReservationQueue.Entry> next = session.queue.snapshot();
    presence.bindQueueSnapshot(next);
    if (session.preSongInterludeActive() && !session.interludeShowUpNext())
      next = java.util.Collections.emptyList();
    upNextTicker.updateFromSnapshot(next);
    upNextTicker.setVisualActive(active && session.foreground);
    updateTickerInsets();
  }

  void setOverlayInsets(int top, int bottom) {
    top = Math.max(0, top);
    bottom = Math.max(0, bottom);
    if (topOverlayInset == top && bottomOverlayInset == bottom) return;
    topOverlayInset = top;
    bottomOverlayInset = bottom;
    if (upNextTicker.getParent() == this) setVerticalMargins(upNextTicker, 0, bottom);
    songBadge.noteTopObstruction(top);
    songBadge.setBottomObstruction(bottom);
    updateTickerInsets();
  }

  private void updateTickerInsets() {
    int ticker = upNextTicker.getParent() == this && upNextTicker.getVisibility() == VISIBLE
        ? upNextTicker.getMeasuredHeight() : 0;
    lyrics.setContentInsets(topOverlayInset, bottomOverlayInset + ticker);
    setVerticalMargins(presence, topOverlayInset, bottomOverlayInset + ticker);
  }

  private void setVerticalMargins(android.view.View view, int top, int bottom) {
    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
    if (params.topMargin != top || params.bottomMargin != bottom) {
      params.topMargin = top;
      params.bottomMargin = bottom;
      view.setLayoutParams(params);
    }
  }

  void mountCamera(android.view.View preview) {
    closeVideo();
    attempted = null;
    // The feed sits above the (closed) video texture but below the lyrics, so the
    // karaoke text stays readable over the camera exactly like on the embedded stage.
    addView(preview, 1, new FrameLayout.LayoutParams(-1, -1));
  }

  void cameraFrame(boolean visible) {
    cameraLive = visible;
    lyrics.mediaVisible(cameraLive || mediaLive);
  }

  void unmountCamera(android.view.View preview) {
    cameraFrame(false);
    removeView(preview);
  }

  boolean isCameraVisible() {
    return cameraLive;
  }

  private void prepare(StageMediaSource file) {
    attempted = file;
    long token = generation;
    MediaPlayer candidate = new MediaPlayer();
    player = candidate;
    try {
      surface = new Surface(video.getSurfaceTexture());
      candidate.setSurface(surface);
      candidate.setDataSource(getContext(), file.uri);
      candidate.setVolume(0, 0);
      candidate.setLooping(true);
      candidate.setOnVideoSizeChangedListener(
          (p, width, height) -> {
            if (player == p) crop(width, height);
          });
      candidate.setOnPreparedListener(
          p -> {
            if (player != p || token != session.visualGeneration || !active || !session.foreground)
              return;
            try {
              int duration = p.getDuration();
              if (duration > 0)
                p.seekTo((int) ((SystemClock.elapsedRealtime() - session.visualEpoch) % duration));
              p.start();
              prepared = true;
              crop(p.getVideoWidth(), p.getVideoHeight());

            } catch (RuntimeException failure) {
              fail(p);
            }
          });
      candidate.setOnInfoListener(
          (p, what, extra) -> {
            if (player == p
                && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START
                && active
                && session.foreground) {
              mediaLive = true;
              lyrics.mediaVisible(true);
            }
            return false;
          });
      candidate.setOnErrorListener(
          (p, what, extra) -> {
            fail(p);
            return true;
          });
      candidate.prepareAsync();
    } catch (Exception failure) {
      fail(candidate);
    }
  }

  private void fail(MediaPlayer failed) {
    if (player != failed) return;
    closeVideo();
    session.message =
        "This background video cannot be displayed here. Choose another or use Scenic.";
    session.publish();
  }

  private void crop(int width, int height) {
    if (width <= 0 || height <= 0 || video.getWidth() <= 0 || video.getHeight() <= 0) return;
    float scale = Math.max(video.getWidth() / (float) width, video.getHeight() / (float) height);
    Matrix transform = new Matrix();
    transform.setScale(
        width * scale / video.getWidth(),
        height * scale / video.getHeight(),
        video.getWidth() / 2f,
        video.getHeight() / 2f);
    video.setTransform(transform);
  }

  boolean isVideoVisible() {
    return mediaLive;
  }

  private void closeVideo() {
    prepared = false;
    mediaLive = false;
    lyrics.mediaVisible(cameraLive);
    if (player != null) {
      player.release();
      player = null;
    }
    if (surface != null) {
      surface.release();
      surface = null;
    }
  }

  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    refresh();
  }

  @Override
  protected void onDetachedFromWindow() {
    interludeVideoHost.release();
    closeVideo();
    attempted = null;
    super.onDetachedFromWindow();
  }

  @Override
  public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
    attempted = null;
    refresh();
  }

  @Override
  public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
    if (player != null && prepared) crop(player.getVideoWidth(), player.getVideoHeight());
  }

  @Override
  public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
    closeVideo();
    attempted = null;
    return true;
  }

  @Override
  public void onSurfaceTextureUpdated(SurfaceTexture texture) {
    if (active && session.foreground && prepared && player != null
        && presence.getVisibility() == VISIBLE) {
      presence.recordLiveFrame();
      presence.invalidate();
    }
  }
}
