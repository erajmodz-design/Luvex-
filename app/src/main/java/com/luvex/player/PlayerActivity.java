package com.luvex.player;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.RenderEffect;
import android.view.TextureView;
import android.view.ViewGroup;
import android.media.AudioManager;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PlayerActivity extends Activity {

    private static final String PREFS = "luvex_prefs";

    private VLCVideoLayout vlcVideoLayout;
    private View filterOverlay;
    private LibVLC libVLC;
    private MediaPlayer mediaPlayer;
    private ParcelFileDescriptor activePfd = null;
    private int currentFilterPreset = 0;
    private float hslHue = 0f, hslSat = 0f, hslLight = 0f;
    private float curveRGB = 0f, curveR = 0f, curveG = 0f, curveB = 0f;
    private boolean isPrepared = false;
    private boolean isPlayingState = false;
    private boolean didRestorePos = false;
    private boolean wasPlayingBeforePause = false;
    private boolean isSurfaceDetached = false;
    private CurvesView curvesView;
    private int activePanelTab = 1; // 0 = filters, 1 = adjust

    private FrameLayout controlsOverlay;
    private ImageButton btnPlayPause, btnUnlock;
    private SeekBar seekBar;
    private TextView txtCurrentTime, txtTotalTime, txtGestureInfo, btnSpeed, txtTitle;

    private LinearLayout adjustPanel, adjustStandardBox, adjustCurvesBox;
    private View adjustHslBox;
    private CurvesView hslCurvesView;
    private LinearLayout hslCurveChannelsRow;
    private final float[] hslCurve = {0f, 0f, 0f};
    private int selectedHslCurve = 0;
    private final List<TextView> hslCurveChips = new ArrayList<TextView>();
    private float curveContrast = 1f;
    private boolean compareHold = false;
    private boolean bgAudioActive = false;
    private boolean keepSharedOnExit = true;
    private final android.content.BroadcastReceiver bgReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (mediaPlayer == null || i == null) return;
            String a = i.getAction();
            try {
                if (PlaybackService.ACTION_TOGGLE.equals(a)) {
                    if (isPlayingState) {
                        mediaPlayer.pause();
                        isPlayingState = false;
                        wasPlayingBeforePause = false;
                    } else {
                        if (!replayIfEnded()) mediaPlayer.play();
                        isPlayingState = true;
                        wasPlayingBeforePause = true;
                    }
                    btnPlayPause.setImageResource(isPlayingState ? R.drawable.ic_pause : R.drawable.ic_play);
                    if (bgAudioActive) updatePlaybackService(isPlayingState);
                } else if (PlaybackService.ACTION_STOP.equals(a)) {
                    mediaPlayer.pause();
                    isPlayingState = false;
                    wasPlayingBeforePause = false;
                    bgAudioActive = false;
                    stopService(new Intent(PlayerActivity.this, PlaybackService.class));
                }
            } catch (Throwable ignored) { }
        }
    };

    private void updatePlaybackService(boolean playing) {
        try {
            Intent si = new Intent(this, PlaybackService.class);
            si.putExtra("title", txtTitle != null ? txtTitle.getText().toString() : "Luvex");
            si.putExtra("playing", playing);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(si); else startService(si);
        } catch (Throwable ignored) { }
    }
    private long spuDelayMs = 0, audioDelayMs = 0;
    private ScrollView filtersBox;
    private LinearLayout adjustItemsContainer, filtersContainer, curveChannelsRow;
    private TextView tabFilters, tabAdjust, txtAdjustName, txtAdjustVal;
    private SeekBar seekAdjust, seekHslHue, seekHslSat, seekHslLight;

    private final Handler handler = new Handler();
    private boolean isDragging = false;
    private boolean isLandscape = false;
    private boolean isLocked = false;
    private String videoUriStr = null;

    private ArrayList<String> playlistUris = null;
    private ArrayList<String> playlistTitles = null;
    private int playlistIndex = -1;

    private int seekStepSec = 10;
    private boolean rememberPos = true;
    private boolean gesturesEnabled = true;
    private boolean pipEnabled = true;
    private int aspectMode = 0;

    private float zoomScale = 1.0f;
    private final float[] speeds = MainActivity.SPEEDS;
    private int speedIndex = 0;

    private AudioManager audioManager;
    private int maxVolume;

    private final String[] adjNames = {
            "Автокорр.", "Цветокорр.", "Яркость", "Контраст", "Насыщ.",
            "Тени", "Белый", "Чёрный", "Темпер.", "Тон",
            "Выцветан.", "Виньетка", "Зернист.", "Чистота", "Резкость",
            "Чёткость", "HSL", "Кривые"
    };
    private final boolean[] adjUnipolar = {
            true, true, false, false, false,
            false, false, false, false, false,
            true, true, true, false, true,
            true, false, false
    };
    private final float[] adjValues = new float[18];
    private final List<FrameLayout> adjCircles = new ArrayList<FrameLayout>();
    private final List<TextView> adjLabels = new ArrayList<TextView>();
    private final List<View> adjDots = new ArrayList<View>();
    private int selectedAdj = 2;

    private final String[] filterNames = {
            "Оригинал", "Морозная ночь", "Оранж-синий", "Синий час", "Чёрный лёд",
            "2077", "Оппенгеймер", "Дюна", "Тёплый", "Солнечный",
            "Вишнёвый", "Холодный", "Серебряный", "Снежный", "Мальдивы",
            "Дух 70-х", "Готика", "Бургунди", "ЧБ 1", "Фарфор",
            "4K Ультра", "HD Яркий"
    };
    private final boolean[] filterIsNight = {
            false, true, true, true, true,
            true, false, false, false, false,
            false, true, true, false, false,
            false, true, true, true, false,
            false, false
    };
    private final List<FrameLayout> filterCards = new ArrayList<FrameLayout>();

    private int selectedCurveChannel = 0;
    private final float[] curveValues = {0f, 0f, 0f, 0f};
    private final List<TextView> curveChips = new ArrayList<TextView>();

    private final Runnable updateProgress = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && isPrepared && isPlayingState && !isDragging) {
                try {
                    int pos = (int) mediaPlayer.getTime();
                    int dur = (int) mediaPlayer.getLength();
                    if (dur > 0 && seekBar.getMax() != dur) {
                        seekBar.setMax(dur);
                        txtTotalTime.setText(formatTime(dur));
                    }
                    if (pos >= 0) {
                        seekBar.setProgress(pos);
                        txtCurrentTime.setText(formatTime(pos));
                    }
                    updateNextButton(pos, dur);
                    if (sleepAtEnd && dur > 0 && dur - pos <= 1000) {
                        sleepAtEnd = false;
                        startSleepFade();
                    }
                } catch (Exception ignored) {}
            }
            handler.postDelayed(this, 500);
        }
    };

    private final Runnable hideControls = new Runnable() {
        @Override
        public void run() {
            controlsOverlay.animate().alpha(0f).scaleX(0.98f).scaleY(0.98f).setDuration(220)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            controlsOverlay.setVisibility(View.GONE);
                            controlsOverlay.setAlpha(1f);
                            controlsOverlay.setScaleX(1f);
                            controlsOverlay.setScaleY(1f);
                        }
                    }).start();
        }
    };

    private final Runnable hideGestureInfo = new Runnable() {
        @Override
        public void run() {
            animOut(txtGestureInfo);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }

        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        seekStepSec = sp.getInt("pref_seek_step", 10);
        rememberPos = sp.getBoolean("pref_remember_pos", true);
        if (getIntent().getBooleanExtra("private", false)) {
            rememberPos = false;
            keepSharedOnExit = false;
        }
        gesturesEnabled = sp.getBoolean("pref_gestures", true);
        pipEnabled = sp.getBoolean("pref_pip", true);
        aspectMode = sp.getInt("pref_aspect", 0);
        speedIndex = sp.getInt("pref_speed_idx", 0) % speeds.length;

        int autoRotate = sp.getInt("pref_autorotate", 0);
        if (autoRotate == 0) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        } else if (autoRotate == 1) {
            isLandscape = true;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }

        setContentView(R.layout.activity_player);
        stopService(new Intent(this, PlaybackService.class));
        IntentFilter bgf = new IntentFilter();
        bgf.addAction(PlaybackService.ACTION_TOGGLE);
        bgf.addAction(PlaybackService.ACTION_STOP);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(bgReceiver, bgf, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(bgReceiver, bgf);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("asked_notif", false)) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 77);
        }
        hideSystemUI();

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);

        vlcVideoLayout = (VLCVideoLayout) findViewById(R.id.vlcVideoLayout);
        filterOverlay = findViewById(R.id.filterOverlay);
        if (filterOverlay != null) filterOverlay.setVisibility(View.GONE);

        controlsOverlay = (FrameLayout) findViewById(R.id.controlsOverlay);
        btnPlayPause = (ImageButton) findViewById(R.id.btnPlayPause);
        btnUnlock = (ImageButton) findViewById(R.id.btnUnlock);
        seekBar = (SeekBar) findViewById(R.id.seekBar);
        txtCurrentTime = (TextView) findViewById(R.id.txtCurrentTime);
        txtTotalTime = (TextView) findViewById(R.id.txtTotalTime);
        txtGestureInfo = (TextView) findViewById(R.id.txtGestureInfo);
        btnSpeed = (TextView) findViewById(R.id.btnSpeed);

        btnSpeed.setText(speeds[speedIndex] + "x");

        txtTitle = (TextView) findViewById(R.id.txtVideoTitle);
        String title = getIntent().getStringExtra("video_title");
        if (title != null) txtTitle.setText(title);

        playlistUris = getIntent().getStringArrayListExtra("playlist_uris");
        playlistTitles = getIntent().getStringArrayListExtra("playlist_titles");
        playlistIndex = getIntent().getIntExtra("playlist_index", -1);

        setupAdjustPanel();
        applySpringPress(btnPlayPause);
        applySpringPress(findViewById(R.id.btnPrev));
        applySpringPress(findViewById(R.id.btnNext));
        applySpringPress(findViewById(R.id.btnBack));
        applySpringPress(findViewById(R.id.btnAudioTrack));
        applySpringPress(findViewById(R.id.btnAdjust));
        applySpringPress(btnSpeed);
        applySpringPress(findViewById(R.id.btnZoom));
        applySpringPress(findViewById(R.id.btnLock));
        applySpringPress(findViewById(R.id.btnRotate));
        applySpringPress(btnUnlock);

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                savePosition();
                finish();
                overridePendingTransition(R.anim.frost_pop_enter, R.anim.frost_exit);
            }
        });

        findViewById(R.id.btnAudioTrack).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showSoundPanel();
            }
        });

        findViewById(R.id.btnShot).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                takeScreenshot();
                resetHideTimer();
            }
        });

        findViewById(R.id.btnAdjust).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (adjustPanel.getVisibility() == View.VISIBLE) {
                    hideAdjustPanelSmooth();
                } else {
                    handler.removeCallbacks(hideControls);
                    controlsOverlay.setVisibility(View.GONE);
                    hideSoundPanel();
                    showAdjustPanelSmooth();
                }
            }
        });

        findViewById(R.id.btnRotate).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                isLandscape = !isLandscape;
                setRequestedOrientation(isLandscape
                        ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                resetHideTimer();
            }
        });

        findViewById(R.id.btnZoom).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                aspectMode = (aspectMode + 1) % 4;
                applyAspectMode();
                String[] names = {"Оригинал", "Во весь экран", "16:9", "21:9"};
                showGestureText(names[aspectMode]);
                resetHideTimer();
            }
        });

        findViewById(R.id.btnLock).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                isLocked = true;
                controlsOverlay.setVisibility(View.GONE);
                adjustPanel.setVisibility(View.GONE);
                vlcVideoLayout.setTranslationY(0f);
                btnUnlock.setVisibility(View.VISIBLE);
                showGestureText("Экран заблокирован");
            }
        });

        btnUnlock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                isLocked = false;
                btnUnlock.setVisibility(View.GONE);
                controlsOverlay.setVisibility(View.VISIBLE);
                resetHideTimer();
                showGestureText("Разблокировано");
            }
        });

        btnSpeed.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final Integer[] order = MainActivity.speedOrder();
                String[] names = new String[order.length];
                int cur = 0;
                for (int i = 0; i < order.length; i++) {
                    names[i] = speeds[order[i]] + "x";
                    if (order[i] == speedIndex) cur = i;
                }
                UiPopup.show(btnSpeed, "Скорость", names, cur, true, new UiPopup.OnPick() {
                    @Override public void onPick(int i) {
                        speedIndex = order[i];
                        float spd = speeds[speedIndex];
                        btnSpeed.setText(spd + "x");
                        if (mediaPlayer != null && isPrepared) {
                            try {
                                mediaPlayer.setRate(spd);
                                resyncAudio();
                            } catch (Exception ignored) {}
                        }
                        showGestureText("Скорость " + spd + "x");
                    }
                });
                resetHideTimer();
            }
        });

        btnPlayPause.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (mediaPlayer == null || !isPrepared) return;
                if (isPlayingState) {
                    mediaPlayer.pause();
                    isPlayingState = false;
                    btnPlayPause.setImageResource(R.drawable.ic_play);
                } else {
                    if (!replayIfEnded()) mediaPlayer.play();
                    isPlayingState = true;
                    btnPlayPause.setImageResource(R.drawable.ic_pause);
                }
                resetHideTimer();
            }
        });

        findViewById(R.id.btnPrev).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                switchVideo(-1);
                resetHideTimer();
            }
        });

        findViewById(R.id.btnNext).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                switchVideo(1);
                resetHideTimer();
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) txtCurrentTime.setText(formatTime(progress));
            }
            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                isDragging = true;
                handler.removeCallbacks(hideControls);
            }
            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                isDragging = false;
                if (mediaPlayer != null && isPrepared) {
                    seekTo(bar.getProgress());
                }
                resetHideTimer();
            }
        });

        final ScaleGestureDetector scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (isLocked) return false;
                zoomScale *= detector.getScaleFactor();
                if (zoomScale < 0.75f) zoomScale = 0.75f;
                if (zoomScale > 3.0f) zoomScale = 3.0f;
                vlcVideoLayout.setScaleX(zoomScale);
                vlcVideoLayout.setScaleY(zoomScale);
                showGestureText(String.format(Locale.US, "Масштаб: %d%%", Math.round(zoomScale * 100)));
                return true;
            }
        });

        final GestureDetector gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (isLocked) {
                    btnUnlock.setVisibility(btnUnlock.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                    return true;
                }
                if (soundPanelOpen()) {
                    hideSoundPanel();
                    return true;
                }
                if (adjustPanel.getVisibility() == View.VISIBLE) {
                    hideAdjustPanelSmooth();
                    return true;
                }
                if (controlsOverlay.getVisibility() == View.VISIBLE) {
                    handler.removeCallbacks(hideControls);
                    hideControls.run();
                } else {
                    controlsOverlay.setAlpha(0f);
                    controlsOverlay.setScaleX(0.98f);
                    controlsOverlay.setScaleY(0.98f);
                    controlsOverlay.setVisibility(View.VISIBLE);
                    controlsOverlay.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240)
                            .setInterpolator(new DecelerateInterpolator(1.8f)).start();
                    resetHideTimer();
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (isLocked) return false;
                int w = findViewById(R.id.playerRoot).getWidth();
                if (e.getX() < w / 2.0f) {
                    skipBy(-seekStepSec * 1000);
                    showTapFeedback(true);
                } else {
                    skipBy(seekStepSec * 1000);
                    showTapFeedback(false);
                }
                return true;
            }
        });
        gestureDetector.setIsLongpressEnabled(false);

        seekCapsule = findViewById(R.id.seekCapsule);
        txtSeekTime = (TextView) findViewById(R.id.txtSeekTime);
        txtSeekDelta = (TextView) findViewById(R.id.txtSeekDelta);
        progSeek = (android.widget.ProgressBar) findViewById(R.id.progSeek);
        speedBadge = findViewById(R.id.speedBadge);
        speedChevs = new View[]{findViewById(R.id.sp1), findViewById(R.id.sp2), findViewById(R.id.sp3)};
        levelPill = findViewById(R.id.levelPill);
        levelIcon = (ImageView) findViewById(R.id.levelIcon);
        levelBar = (android.widget.ProgressBar) findViewById(R.id.levelBar);
        levelText = (TextView) findViewById(R.id.levelText);
        tapLeft = findViewById(R.id.tapLeft);
        tapRight = findViewById(R.id.tapRight);
        txtTapLeft = (TextView) findViewById(R.id.txtTapLeft);
        txtTapRight = (TextView) findViewById(R.id.txtTapRight);
        tapLeftChevs = new View[]{findViewById(R.id.tl1), findViewById(R.id.tl2), findViewById(R.id.tl3)};
        tapRightChevs = new View[]{findViewById(R.id.tr1), findViewById(R.id.tr2), findViewById(R.id.tr3)};
        btnNextEpisode = (TextView) findViewById(R.id.btnNextEpisode);
        btnNextEpisode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                switchVideo(1);
            }
        });

        findViewById(R.id.playerRoot).setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                scaleDetector.onTouchEvent(event);
                boolean consumed = handleGestureTouch(v, event, scaleDetector.isInProgress());
                if (!scaleDetector.isInProgress()) {
                    int act = event.getActionMasked();
                    if (consumed && act == MotionEvent.ACTION_UP) {
                        // жест (перемотка / яркость / громкость / 2x) не должен считаться тапом
                        MotionEvent c = MotionEvent.obtain(event);
                        c.setAction(MotionEvent.ACTION_CANCEL);
                        gestureDetector.onTouchEvent(c);
                        c.recycle();
                    } else {
                        gestureDetector.onTouchEvent(event);
                    }
                }
                return true;
            }
        });

        videoUriStr = getIntent().getStringExtra("video_uri");
        initMediaPlayer();
    }

    /** Позиция, на которую перейти после перезапуска (-1: не нужно). */
    private long pendingSeek = -1;

    /** Если видео досмотрено до конца, запускает его заново. */
    private boolean replayIfEnded() {
        if (!PlayerHolder.ended || mediaPlayer == null) return false;
        handler.removeCallbacks(updateProgress);
        didRestorePos = false;
        isPrepared = false;
        if (!PlayerHolder.restart(this)) return false;
        activePfd = PlayerHolder.pfd;
        isPlayingState = true;
        btnPlayPause.setImageResource(R.drawable.ic_pause);
        return true;
    }

    private void switchVideo(int dir) {
        if (playlistUris == null || playlistUris.isEmpty() || playlistIndex < 0) {
            Toast.makeText(this, "Нет других видео в списке", Toast.LENGTH_SHORT).show();
            return;
        }
        savePosition();
        playlistIndex = (playlistIndex + dir + playlistUris.size()) % playlistUris.size();
        if (btnNextEpisode != null) btnNextEpisode.setVisibility(View.GONE);
        videoUriStr = playlistUris.get(playlistIndex);
        String newTitle = (playlistTitles != null && playlistIndex < playlistTitles.size())
                ? playlistTitles.get(playlistIndex) : "Видео";
        txtTitle.setText(newTitle);
        isPrepared = false;
        isPlayingState = false;
        seekBar.setProgress(0);
        txtCurrentTime.setText("00:00");
        initMediaPlayer();
    }

    private void releaseVlcPlayer() {
        if (mediaPlayer == null && PlayerHolder.mp != null) {
            mediaPlayer = PlayerHolder.mp;
            libVLC = PlayerHolder.libVLC;
            activePfd = PlayerHolder.pfd;
        }
        PlayerHolder.mp = null; PlayerHolder.pfd = null;
        PlayerHolder.uri = null; PlayerHolder.activityOwns = false; PlayerHolder.ended = false;
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
                mediaPlayer.detachViews();
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }
        libVLC = null; // общий LibVLC живёт в PlayerHolder
        if (activePfd != null) {
            try {
                activePfd.close();
            } catch (Exception ignored) {}
            activePfd = null;
        }
    }

    private void applyAspectMode() {
        if (mediaPlayer == null) return;
        try {
            if (aspectMode == 0) {
                mediaPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_BEST_FIT);
            } else if (aspectMode == 1) {
                mediaPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_FILL);
            } else if (aspectMode == 2) {
                mediaPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_16_9);
            } else {
                mediaPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN);
            }
        } catch (Exception ignored) {}
    }

    private final MediaPlayer.EventListener playerListener = new MediaPlayer.EventListener() {
                @Override
                public void onEvent(MediaPlayer.Event event) {
                    if (event.type == MediaPlayer.Event.Playing) {
                        isPrepared = true;
                        isPlayingState = true;
                        btnPlayPause.setImageResource(R.drawable.ic_pause);
                        updateFilterOverlay();
                        int dur = (int) mediaPlayer.getLength();
                        if (dur > 0) {
                            seekBar.setMax(dur);
                            txtTotalTime.setText(formatTime(dur));
                        }
                        if (!didRestorePos) {
                            didRestorePos = true;
                            if (rememberPos && dur > 0) {
                                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                                int savedPos = sp.getInt("pos_" + videoUriStr, 0);
                                if (savedPos > 2000 && savedPos < dur - 3000) {
                                    mediaPlayer.setTime(savedPos);
                                    seekBar.setProgress(savedPos);
                                    txtCurrentTime.setText(formatTime(savedPos));
                                }
                            }
                            if (speedIndex != 0) {
                                mediaPlayer.setRate(speeds[speedIndex]);
                            }
                            applySavedProfile();
                            if (boostPct != 100) {
                                mediaPlayer.setVolume(boostPct);
                            }
                            if (pendingSeek >= 0) {
                                mediaPlayer.setTime(pendingSeek);
                                pendingSeek = -1;
                            }
                            handler.removeCallbacks(updateProgress);
                            handler.post(updateProgress);
                            resetHideTimer();
                        }
                    } else if (event.type == MediaPlayer.Event.EndReached) {
                        PlayerHolder.ended = true;
                        isPlayingState = false;
                        if (videoUriStr != null) {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove("pos_" + videoUriStr).apply();
                        }
                        btnPlayPause.setImageResource(R.drawable.ic_play);
                        controlsOverlay.setVisibility(View.VISIBLE);
                    } else if (event.type == MediaPlayer.Event.EncounteredError) {
                        Toast.makeText(PlayerActivity.this, "Ошибка воспроизведения файла", Toast.LENGTH_SHORT).show();
                    }
                }
            };

    private void reattachSharedPlayer() {
        libVLC = PlayerHolder.libVLC;
        mediaPlayer = PlayerHolder.mp;
        activePfd = PlayerHolder.pfd;
        PlayerHolder.activityOwns = true;
        didRestorePos = true;
        isPrepared = true;
        isSurfaceDetached = false;
        try {
            mediaPlayer.setEventListener(playerListener);
            mediaPlayer.attachViews(vlcVideoLayout, null, false, true);
            applyAspectMode();
            boostPct = PlayerHolder.boost;
            if (speeds[speedIndex] != 1.0f) mediaPlayer.setRate(speeds[speedIndex]);
            int dur = (int) mediaPlayer.getLength();
            if (dur > 0) {
                seekBar.setMax(dur);
                txtTotalTime.setText(formatTime(dur));
            }
            applySavedProfile();
            isPlayingState = mediaPlayer.isPlaying();
            btnPlayPause.setImageResource(isPlayingState ? R.drawable.ic_pause : R.drawable.ic_play);
            if (!isPlayingState) {
                forceRedrawFrame(250);
                forceRedrawFrame(900);
            }
            vlcVideoLayout.post(new Runnable() {
                @Override public void run() { updateFilterOverlay(); }
            });
        } catch (Throwable ignored) {
        }
        handler.post(updateProgress);
        resetHideTimer();
    }

    private void initMediaPlayer() {
        if (videoUriStr == null) return;
        pendingSeek = -1;
        if (PlayerHolder.alive() && videoUriStr.equals(PlayerHolder.uri) && !PlayerHolder.ended) {
            reattachSharedPlayer();
            return;
        }
        try {
            releaseVlcPlayer();
            didRestorePos = false;
            isPrepared = false;

            libVLC = PlayerHolder.lib(this);
            mediaPlayer = new MediaPlayer(libVLC);
            mediaPlayer.attachViews(vlcVideoLayout, null, false, true);
            applyAspectMode();

            Uri uri = Uri.parse(videoUriStr);
            Media media = null;
            try {
                activePfd = getContentResolver().openFileDescriptor(uri, "r");
                if (activePfd != null) {
                    media = new Media(libVLC, activePfd.getFileDescriptor());
                }
            } catch (Exception ignored) {}
            if (media == null) {
                media = new Media(libVLC, uri);
            }
            media.setHWDecoderEnabled(true, false);
            mediaPlayer.setMedia(media);
            media.release();

            mediaPlayer.setEventListener(playerListener);
                        PlayerHolder.mp = mediaPlayer;
            PlayerHolder.pfd = activePfd;
            PlayerHolder.uri = videoUriStr;
            PlayerHolder.title = txtTitle != null ? txtTitle.getText().toString() : "Видео";
            PlayerHolder.plUris = playlistUris;
            PlayerHolder.plTitles = playlistTitles;
            PlayerHolder.plIndex = playlistIndex;
            PlayerHolder.boost = 100;
            PlayerHolder.ended = false;
            PlayerHolder.activityOwns = true;

            mediaPlayer.play();
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка открытия видео", Toast.LENGTH_SHORT).show();
        }
    }

    private void takeScreenshot() {
        TextureView tv = findVideoTextureView(vlcVideoLayout);
        if (tv == null || mediaPlayer == null || !isPrepared) {
            Toast.makeText(this, "Скриншот недоступен", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            android.graphics.Bitmap raw = tv.getBitmap();
            if (raw == null) throw new Exception("no frame");
            int bw = raw.getWidth(), bh = raw.getHeight();
            int cx = 0, cy = 0, cw = bw, ch = bh;
            try {
                org.videolan.libvlc.interfaces.IMedia.VideoTrack vt = mediaPlayer.getCurrentVideoTrack();
                if (aspectMode == 0 && vt != null && vt.width > 0 && vt.height > 0) {
                    float vw = vt.width, vh = vt.height;
                    if (vt.sarNum > 0 && vt.sarDen > 0) vw = vw * vt.sarNum / vt.sarDen;
                    float ar = vw / vh;
                    if ((float) bw / bh > ar) {
                        cw = Math.round(bh * ar);
                        cx = (bw - cw) / 2;
                    } else {
                        ch = Math.round(bw / ar);
                        cy = (bh - ch) / 2;
                    }
                }
            } catch (Throwable ignored) { }
            android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(out);
            android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            pt.setColorFilter(new ColorMatrixColorFilter(buildCombinedColorMatrix()));
            cv.drawBitmap(raw, new android.graphics.Rect(cx, cy, cx + cw, cy + ch),
                    new android.graphics.Rect(0, 0, cw, ch), pt);
            raw.recycle();
            saveScreenshot(out);
        } catch (Throwable e) {
            Toast.makeText(this, "Не удалось сделать скриншот", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveScreenshot(final android.graphics.Bitmap bmp) {
        final String name = "Luvex_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(new java.util.Date()) + ".jpg";
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    android.content.ContentValues cvs = new android.content.ContentValues();
                    cvs.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                    cvs.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                    java.io.File legacy = null;
                    if (Build.VERSION.SDK_INT >= 29) {
                        cvs.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Luvex");
                        cvs.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1);
                    } else {
                        java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_PICTURES), "Luvex");
                        dir.mkdirs();
                        legacy = new java.io.File(dir, name);
                        cvs.put(android.provider.MediaStore.Images.Media.DATA, legacy.getAbsolutePath());
                    }
                    android.net.Uri u = getContentResolver().insert(
                            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cvs);
                    if (u != null) {
                        java.io.OutputStream os = getContentResolver().openOutputStream(u);
                        ok = bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, os);
                        os.close();
                        if (Build.VERSION.SDK_INT >= 29) {
                            android.content.ContentValues done = new android.content.ContentValues();
                            done.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0);
                            getContentResolver().update(u, done, null, null);
                        }
                    }
                } catch (Throwable ignored) { }
                bmp.recycle();
                final boolean fok = ok;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        showGestureText(fok ? "Скриншот сохранён: Pictures/Luvex" : "Не удалось сохранить");
                    }
                });
            }
        }).start();
    }

    private boolean adjustAsSheet() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm.heightPixels > dm.widthPixels;
    }

    private void showAdjustPanelSmooth() {
        adjustPanel.animate().cancel();
        float d = getResources().getDisplayMetrics().density;
        boolean sheet = adjustAsSheet();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) adjustPanel.getLayoutParams();
        int screenH = getResources().getDisplayMetrics().heightPixels;
        if (sheet) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = Math.round(screenH * 0.42f);
            lp.gravity = Gravity.BOTTOM;
            lp.setMargins(Math.round(8 * d), 0, Math.round(8 * d), Math.round(8 * d));
        } else {
            lp.width = Math.round(290 * d);
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.gravity = Gravity.END;
            lp.setMargins(0, Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));
        }
        adjustPanel.setLayoutParams(lp);
        switchAdjustTab(activePanelTab);
        adjustPanel.setVisibility(View.VISIBLE);
        adjustPanel.bringToFront();
        adjustPanel.requestLayout();
        adjustPanel.setAlpha(0f);
        if (sheet) {
            adjustPanel.setTranslationX(0f);
            adjustPanel.setTranslationY(screenH * 0.42f);
            adjustPanel.animate().translationY(0f).alpha(1f).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(2.0f)).start();
            vlcVideoLayout.animate().translationY(-screenH * 0.16f).setDuration(260).start();
        } else {
            adjustPanel.setTranslationY(0f);
            adjustPanel.setTranslationX(300f * d);
            adjustPanel.animate().translationX(0f).alpha(1f).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(2.0f)).start();
        }
    }

    private void hideAdjustPanelSmooth() {
        adjustPanel.animate().cancel();
        vlcVideoLayout.animate().translationY(0f).setDuration(200).start();
        boolean sheet = adjustPanel.getTranslationY() == 0f && adjustPanel.getLayoutParams().width == ViewGroup.LayoutParams.MATCH_PARENT;
        android.view.ViewPropertyAnimator an = adjustPanel.animate().alpha(0f).setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.5f));
        if (sheet) an.translationY(adjustPanel.getHeight());
        else an.translationX(300f * getResources().getDisplayMetrics().density);
        an.withEndAction(new Runnable() {
                    @Override public void run() {
                        adjustPanel.setVisibility(View.GONE);
                        vlcVideoLayout.setTranslationY(0f);
                        adjustPanel.setTranslationX(0f);
                        adjustPanel.setTranslationY(0f);
                        adjustPanel.setAlpha(1f);
                    }
                }).start();
    }

    private void switchAdjustTab(int tab) {
        activePanelTab = tab;
        if (tab == 0) {
            tabFilters.setTextColor(0xFFE59A38);
            tabAdjust.setTextColor(0xFF8E8E93);
            filtersBox.setVisibility(View.VISIBLE);
            adjustStandardBox.setVisibility(View.GONE);
            adjustHslBox.setVisibility(View.GONE);
            adjustCurvesBox.setVisibility(View.GONE);
        } else {
            tabAdjust.setTextColor(0xFFE59A38);
            tabFilters.setTextColor(0xFF8E8E93);
            filtersBox.setVisibility(View.GONE);
            adjustHslBox.setVisibility(View.GONE);
            adjustCurvesBox.setVisibility(View.GONE);
            adjustStandardBox.setVisibility(View.VISIBLE);
        }
    }

    private void applySpringPress(final View v) {
        if (v == null) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(85)
                            .setInterpolator(new DecelerateInterpolator()).start();
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(200)
                            .setInterpolator(new OvershootInterpolator(2.0f)).start();
                }
                return false;
            }
        });
    }

    private void setupAdjustPanel() {
        adjustPanel = (LinearLayout) findViewById(R.id.adjustPanel);
        filtersBox = (ScrollView) findViewById(R.id.filtersBox);
        adjustStandardBox = (LinearLayout) findViewById(R.id.adjustStandardBox);
        adjustHslBox = findViewById(R.id.adjustHslBox);
        adjustCurvesBox = (LinearLayout) findViewById(R.id.adjustCurvesBox);
        adjustItemsContainer = (LinearLayout) findViewById(R.id.adjustItemsContainer);
        filtersContainer = (LinearLayout) findViewById(R.id.filtersContainer);
        curveChannelsRow = (LinearLayout) findViewById(R.id.curveChannelsRow);

        tabFilters = (TextView) findViewById(R.id.tabFilters);
        tabAdjust = (TextView) findViewById(R.id.tabAdjust);
        txtAdjustName = (TextView) findViewById(R.id.txtAdjustName);
        txtAdjustVal = (TextView) findViewById(R.id.txtAdjustVal);

        seekAdjust = (SeekBar) findViewById(R.id.seekAdjust);
        seekHslHue = (SeekBar) findViewById(R.id.seekHslHue);
        seekHslSat = (SeekBar) findViewById(R.id.seekHslSat);
        seekHslLight = (SeekBar) findViewById(R.id.seekHslLight);
        curvesView = (CurvesView) findViewById(R.id.curvesView);
        if (curvesView != null) {
            curvesView.setOnCurveChangeListener(new CurvesView.OnCurveChangeListener() {
                @Override
                public void onCurveChanged(int channel) {
                    recomputeCurves();
                    updateAdjDots();
                    updateFilterOverlay();
                }
            });
        }
        hslCurvesView = (CurvesView) findViewById(R.id.hslCurvesView);
        hslCurveChannelsRow = (LinearLayout) findViewById(R.id.hslCurveChannelsRow);
        hslCurvesView.setChannels(new int[]{0xFFE59A38, 0xFFFF2D95, 0xFFFFFFFF});
        hslCurvesView.setOnCurveChangeListener(new CurvesView.OnCurveChangeListener() {
            @Override
            public void onCurveChanged(int channel) {
                recomputeCurves();
                updateAdjDots();
                updateFilterOverlay();
            }
        });

        findViewById(R.id.btnCloseAdjust).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideAdjustPanelSmooth(); }
        });

        findViewById(R.id.btnCompare).setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    compareHold = true;
                    v.setPressed(true);
                    updateFilterOverlay();
                    return true;
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    compareHold = false;
                    v.setPressed(false);
                    updateFilterOverlay();
                    return true;
                }
                return true;
            }
        });

        findViewById(R.id.btnSaveProfile).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveProfile();
                showGestureText("Сохранено для всех видео");
            }
        });

        findViewById(R.id.btnResetAdjust).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (int i = 0; i < adjValues.length; i++) adjValues[i] = 0f;
                for (int i = 0; i < curveValues.length; i++) curveValues[i] = 0f;
                seekHslHue.setProgress(100);
                seekHslSat.setProgress(100);
                seekHslLight.setProgress(100);
                if (curvesView != null) curvesView.resetAll();
                if (hslCurvesView != null) hslCurvesView.resetAll();
                recomputeCurves();
                currentFilterPreset = 0;
                hslHue = 0f;
                hslSat = 0f;
                hslLight = 0f;
                curveRGB = 0f;
                curveR = 0f;
                curveG = 0f;
                curveB = 0f;
                updateFilterOverlay();
                updateAdjDots();
                selectAdjItem(selectedAdj);
                selectFilterCard(0);
            }
        });

        tabFilters.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchAdjustTab(0); }
        });

        tabAdjust.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchAdjustTab(1); }
        });

        float d = getResources().getDisplayMetrics().density;
        int cardH = Math.round(86 * d);
        int gap = Math.round(4 * d);
        LinearLayout filterRow = null;
        for (int i = 0; i < filterNames.length; i++) {
            if (i % 3 == 0) {
                filterRow = new LinearLayout(this);
                filterRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = gap * 2;
                filterRow.setLayoutParams(rlp);
                filtersContainer.addView(filterRow);
            }
            final int idx = i;
            FrameLayout card = new FrameLayout(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, cardH, 1f);
            clp.leftMargin = gap;
            clp.rightMargin = gap;
            card.setLayoutParams(clp);
            card.setPadding(3, 3, 3, 3);
            if (Build.VERSION.SDK_INT >= 21) card.setClipToOutline(true);

            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageResource(filterIsNight[i] ? R.drawable.filter_prev_night : R.drawable.filter_prev_day);
            iv.setColorFilter(buildFilterPreviewColorFilter(i));
            card.addView(iv);

            TextView label = new TextView(this);
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            label.setLayoutParams(llp);
            label.setBackgroundColor(0xB3000000);
            label.setGravity(Gravity.CENTER);
            label.setPadding(4, 5, 4, 5);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setText(filterNames[i]);
            label.setTextColor(0xFFFFFFFF);
            label.setTextSize(10);
            card.addView(label);

            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    currentFilterPreset = idx;
                    updateFilterOverlay();
                    selectFilterCard(idx);
                }
            });

            filterCards.add(card);
            filterRow.addView(card);
        }
        int remF = filterNames.length % 3;
        if (remF != 0 && filterRow != null) {
            for (int k = 0; k < 3 - remF; k++) {
                View sp = new View(this);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, cardH, 1f);
                slp.leftMargin = gap;
                slp.rightMargin = gap;
                sp.setLayoutParams(slp);
                filterRow.addView(sp);
            }
        }
        selectFilterCard(0);

        int[] adjIcons = {
                R.drawable.ic_adj_auto, R.drawable.ic_adj_color, R.drawable.ic_adj_bright,
                R.drawable.ic_adj_contrast, R.drawable.ic_adj_sat, R.drawable.ic_adj_shadows,
                R.drawable.ic_adj_shadows, R.drawable.ic_adj_shadows, R.drawable.ic_adj_temp,
                R.drawable.ic_adj_color, R.drawable.ic_adj_vignette, R.drawable.ic_adj_vignette,
                R.drawable.ic_adj_grain, R.drawable.ic_adj_sat, R.drawable.ic_adj_sharp,
                R.drawable.ic_adj_sharp, R.drawable.ic_sliders, R.drawable.ic_adj_curves
        };
        int circleSize = Math.round(44 * d);
        int dotSize = Math.round(7 * d);
        LinearLayout adjRow = null;
        for (int i = 0; i < adjNames.length; i++) {
            if (i % 3 == 0) {
                adjRow = new LinearLayout(this);
                adjRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(10 * d);
                adjRow.setLayoutParams(rlp);
                adjustItemsContainer.addView(adjRow);
            }
            final int idx = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout circleWrap = new FrameLayout(this);
            LinearLayout.LayoutParams cwlp = new LinearLayout.LayoutParams(circleSize, circleSize);
            circleWrap.setLayoutParams(cwlp);
            circleWrap.setBackgroundResource(R.drawable.bg_adj_circle);

            ImageView icon = new ImageView(this);
            int iconPad = Math.round(11 * d);
            icon.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            icon.setPadding(iconPad, iconPad, iconPad, iconPad);
            icon.setImageResource(adjIcons[i]);
            circleWrap.addView(icon);

            View dot = new View(this);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dotSize, dotSize, Gravity.TOP | Gravity.END);
            dlp.topMargin = Math.round(2 * d);
            dlp.rightMargin = Math.round(2 * d);
            dot.setLayoutParams(dlp);
            dot.setBackgroundResource(R.drawable.bg_dot_orange);
            dot.setVisibility(View.GONE);
            circleWrap.addView(dot);

            TextView lbl = new TextView(this);
            lbl.setText(adjNames[i]);
            lbl.setTextSize(10);
            lbl.setTextColor(0xFFC7C7CC);
            lbl.setGravity(Gravity.CENTER);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            lbl.setPadding(2, Math.round(4 * d), 2, 0);

            cell.addView(circleWrap);
            cell.addView(lbl);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (idx == 16) {
                        adjustStandardBox.setVisibility(View.GONE);
                        adjustHslBox.setVisibility(View.VISIBLE);
                    } else if (idx == 17) {
                        adjustStandardBox.setVisibility(View.GONE);
                        adjustCurvesBox.setVisibility(View.VISIBLE);
                    } else {
                        selectAdjItem(idx);
                    }
                }
            });

            adjCircles.add(circleWrap);
            adjLabels.add(lbl);
            adjDots.add(dot);
            adjRow.addView(cell);
        }
        selectAdjItem(2);

        seekAdjust.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                boolean uni = adjUnipolar[selectedAdj];
                float val = uni ? (progress / 100f) : ((progress - 100) / 100f);
                adjValues[selectedAdj] = val;
                int disp = uni ? progress : (progress - 100);
                txtAdjustVal.setText(disp > 0 ? ("+" + disp) : String.valueOf(disp));
                updateAdjDots();
                applyAdjToShader(selectedAdj, val);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        findViewById(R.id.btnHslBack).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                adjustHslBox.setVisibility(View.GONE);
                adjustStandardBox.setVisibility(View.VISIBLE);
            }
        });

        SeekBar.OnSeekBarChangeListener hslListener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float v = (progress - 100) / 100f;
                if (bar == seekHslHue) hslHue = v;
                else if (bar == seekHslSat) hslSat = v;
                else hslLight = v;
                updateAdjDots();
                updateFilterOverlay();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        };
        seekHslHue.setOnSeekBarChangeListener(hslListener);
        seekHslSat.setOnSeekBarChangeListener(hslListener);
        seekHslLight.setOnSeekBarChangeListener(hslListener);

        findViewById(R.id.btnCurvesBack).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                adjustCurvesBox.setVisibility(View.GONE);
                adjustStandardBox.setVisibility(View.VISIBLE);
            }
        });

        int[] dotColors = {0xFFFFFFFF, 0xFFFF453A, 0xFF32D74B, 0xFF0A84FF};
        for (int i = 0; i < dotColors.length; i++) {
            final int ch = i;
            curveChips.add(makeDotChip(curveChannelsRow, dotColors[i], new View.OnClickListener() {
                @Override public void onClick(View v) { selectCurveChannel(ch); }
            }));
        }
        selectCurveChannel(0);
        int[] hslDots = {0xFFE59A38, 0xFFFF2D95, 0xFFFFFFFF};
        for (int i = 0; i < hslDots.length; i++) {
            final int ch = i;
            hslCurveChips.add(makeDotChip(hslCurveChannelsRow, hslDots[i], new View.OnClickListener() {
                @Override public void onClick(View v) { selectHslCurve(ch); }
            }));
        }
        selectHslCurve(0);
    }

    private ColorMatrixColorFilter buildFilterPreviewColorFilter(int p) {
        ColorMatrix cm = new ColorMatrix();
        if (p == 18) cm.setSaturation(0f);
        else if (p == 4 || p == 12 || p == 16) cm.setSaturation(0.38f);
        else if (p == 14) cm.setSaturation(1.35f);
        else if (p == 7) cm.setSaturation(0.75f);

        ColorMatrix tint = new ColorMatrix();
        float[] m = tint.getArray();
        if (p == 1 || p == 3 || p == 11) { m[0] = 0.88f; m[12] = 1.18f; }
        else if (p == 2) { m[0] = 1.15f; m[6] = 0.95f; m[12] = 1.12f; }
        else if (p == 5) { m[0] = 1.18f; m[6] = 0.9f; m[12] = 1.25f; }
        else if (p == 6 || p == 8 || p == 9) { m[0] = 1.16f; m[6] = 1.04f; m[12] = 0.85f; }
        else if (p == 10 || p == 17) { m[0] = 1.22f; m[6] = 0.90f; m[12] = 1.08f; }
        else if (p == 15) { m[0] = 1.05f; m[6] = 1.08f; m[12] = 0.88f; }
        cm.postConcat(tint);
        return new ColorMatrixColorFilter(cm);
    }

    private void selectFilterCard(int idx) {
        for (int i = 0; i < filterCards.size(); i++) {
            filterCards.get(i).setBackgroundResource(i == idx ? R.drawable.bg_chip_active : R.drawable.bg_thumb);
        }
    }

    private void selectCurveChannel(int ch) {
        selectedCurveChannel = ch;
        for (int i = 0; i < curveChips.size(); i++) {
            TextView c = curveChips.get(i);
            c.setBackgroundResource(i == ch ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            c.setTextColor(i == ch ? 0xFFE59A38 : 0xFFC7C7CC);
        }
        if (curvesView != null) curvesView.setActiveChannel(ch);
    }

    private TextView makeDotChip(LinearLayout row, int color, View.OnClickListener l) {
        TextView c = new TextView(this);
        c.setText("●");
        c.setTextColor(color);
        c.setTextSize(18);
        c.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(34));
        lp.rightMargin = dp(8);
        c.setLayoutParams(lp);
        c.setOnClickListener(l);
        row.addView(c);
        return c;
    }

    private void selectHslCurve(int ch) {
        selectedHslCurve = ch;
        for (int i = 0; i < hslCurveChips.size(); i++) {
            hslCurveChips.get(i).setBackgroundResource(i == ch ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        }
        if (hslCurvesView != null) hslCurvesView.setActiveChannel(ch);
    }

    /** Пересчитывает эквивалентные значения из кривых (ColorMatrix не умеет нелинейность). */
    private void recomputeCurves() {
        if (curvesView != null) {
            for (int i = 0; i < 4; i++) curveValues[i] = curvesView.getValue(i);
            curveRGB = curveValues[0]; curveR = curveValues[1];
            curveG = curveValues[2]; curveB = curveValues[3];
            curveContrast = Math.max(0.4f, Math.min(1.8f, curvesView.getSlope(0)));
        }
        if (hslCurvesView != null) {
            for (int i = 0; i < 3; i++) hslCurve[i] = hslCurvesView.getValue(i);
        }
    }

    private void updateAdjDots() {
        for (int i = 0; i < adjDots.size(); i++) {
            boolean modified = false;
            if (i == 16) {
                modified = Math.abs(hslHue) > 0.01f
                        || Math.abs(hslSat) > 0.01f
                        || Math.abs(hslLight) > 0.01f
                        || (hslCurvesView != null && (hslCurvesView.isModified(0) || hslCurvesView.isModified(1) || hslCurvesView.isModified(2)));
            } else if (i == 17) {
                for (int k = 0; k < 4; k++) {
                    if (curvesView != null && curvesView.isModified(k)) { modified = true; break; }
                }
            } else {
                modified = Math.abs(adjValues[i]) > 0.01f;
            }
            adjDots.get(i).setVisibility(modified ? View.VISIBLE : View.GONE);
        }
    }

    private void selectAdjItem(int idx) {
        selectedAdj = idx;
        for (int i = 0; i < adjCircles.size(); i++) {
            adjCircles.get(i).setBackgroundResource(i == idx ? R.drawable.bg_adj_circle_active : R.drawable.bg_adj_circle);
            adjLabels.get(i).setTextColor(i == idx ? 0xFFE59A38 : 0xFFC7C7CC);
        }
        txtAdjustName.setText(adjNames[idx]);
        boolean uni = adjUnipolar[idx];
        seekAdjust.setMax(uni ? 100 : 200);
        int prog = uni ? Math.round(adjValues[idx] * 100f) : (Math.round(adjValues[idx] * 100f) + 100);
        seekAdjust.setProgress(prog);
        int disp = uni ? prog : (prog - 100);
        txtAdjustVal.setText(disp > 0 ? ("+" + disp) : String.valueOf(disp));
    }

    private void applyAdjToShader(int idx, float v) {
        updateFilterOverlay();
    }

    private TextureView findVideoTextureView(View v) {
        if (v instanceof TextureView) return (TextureView) v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                TextureView found = findVideoTextureView(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void updateFilterOverlay() {
        if (filterOverlay != null) filterOverlay.setVisibility(View.GONE);
        if (vlcVideoLayout == null) return;
        TextureView tv = findVideoTextureView(vlcVideoLayout);
        View target = (tv != null) ? tv : vlcVideoLayout;

        boolean hasAny = !compareHold && ((currentFilterPreset != 0)
                || Math.abs(hslHue) > 0.01f
                || Math.abs(hslSat) > 0.01f
                || Math.abs(hslLight) > 0.01f);
        if (!hasAny && !compareHold) {
            for (float v : adjValues) {
                if (Math.abs(v) > 0.01f) { hasAny = true; break; }
            }
        }
        if (!hasAny && !compareHold) {
            for (float v : curveValues) {
                if (Math.abs(v) > 0.01f) { hasAny = true; break; }
            }
            if (Math.abs(curveContrast - 1f) > 0.01f) hasAny = true;
            for (float v : hslCurve) {
                if (Math.abs(v) > 0.01f) hasAny = true;
            }
        }

        if (Build.VERSION.SDK_INT >= 31) {
            if (!hasAny) {
                target.setRenderEffect(null);
                return;
            }
            ColorMatrix cm = buildCombinedColorMatrix();
            target.setRenderEffect(RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm)));
        }
    }

    private ColorMatrix buildCombinedColorMatrix() {
        ColorMatrix cm = new ColorMatrix();

        float sat = 1f;
        float contrast = 1f;
        float brightOffset = 0f;
        float rScale = 1f, gScale = 1f, bScale = 1f;

        int pr = currentFilterPreset;
        if (pr == 1) { rScale = 0.85f; gScale = 0.96f; bScale = 1.22f; contrast = 1.08f; } // Морозная ночь
        else if (pr == 2) { rScale = 1.18f; gScale = 0.96f; bScale = 1.18f; sat = 1.15f; contrast = 1.12f; } // Оранж-синий
        else if (pr == 3) { rScale = 0.82f; gScale = 0.95f; bScale = 1.28f; brightOffset = -8f; } // Синий час
        else if (pr == 4) { sat = 0.45f; rScale = 0.90f; gScale = 0.98f; bScale = 1.14f; contrast = 1.20f; brightOffset = -10f; } // Чёрный лёд
        else if (pr == 5) { rScale = 1.22f; gScale = 0.85f; bScale = 1.32f; sat = 1.25f; contrast = 1.18f; } // 2077
        else if (pr == 6) { rScale = 1.18f; gScale = 1.02f; bScale = 0.82f; contrast = 1.22f; sat = 0.92f; } // Оппенгеймер
        else if (pr == 7) { rScale = 1.20f; gScale = 1.06f; bScale = 0.78f; sat = 0.78f; } // Дюна
        else if (pr == 8) { rScale = 1.16f; gScale = 1.04f; bScale = 0.86f; } // Тёплый
        else if (pr == 9) { rScale = 1.18f; gScale = 1.10f; bScale = 0.86f; brightOffset = 12f; } // Солнечный
        else if (pr == 10) { rScale = 1.24f; gScale = 0.88f; bScale = 1.05f; sat = 1.12f; } // Вишнёвый
        else if (pr == 11) { rScale = 0.86f; gScale = 0.98f; bScale = 1.22f; } // Холодный
        else if (pr == 12) { sat = 0.35f; contrast = 1.15f; brightOffset = 6f; } // Серебряный
        else if (pr == 13) { sat = 0.85f; brightOffset = 18f; bScale = 1.08f; } // Снежный
        else if (pr == 14) { rScale = 0.90f; gScale = 1.14f; bScale = 1.20f; sat = 1.35f; } // Мальдивы
        else if (pr == 15) { rScale = 1.12f; gScale = 1.06f; bScale = 0.82f; sat = 0.85f; brightOffset = 10f; contrast = 0.92f; } // Дух 70-х
        else if (pr == 16) { sat = 0.38f; contrast = 1.28f; brightOffset = -14f; } // Готика
        else if (pr == 17) { rScale = 1.22f; gScale = 0.82f; bScale = 0.95f; contrast = 1.16f; brightOffset = -6f; } // Бургунди
        else if (pr == 18) { sat = 0f; contrast = 1.18f; } // ЧБ 1
        else if (pr == 19) { sat = 0.82f; brightOffset = 16f; contrast = 0.95f; } // Фарфор
        else if (pr == 20) { contrast = 1.26f; sat = 1.28f; brightOffset = 8f; } // 4K Ультра
        else if (pr == 21) { contrast = 1.15f; sat = 1.22f; brightOffset = 22f; } // HD Яркий

        // User adjustments
        float eHue = hslHue + hslCurve[0];
        float eSat = hslSat + hslCurve[1];
        float eLight = hslLight + hslCurve[2];
        float autoC = adjValues[0];
        float colorC = adjValues[1];
        float brightness = adjValues[2];
        float adjContrast = adjValues[3];
        float adjSat = adjValues[4];
        float shadows = adjValues[5];
        float whites = adjValues[6];
        float blacks = adjValues[7];
        float temp = adjValues[8];
        float tint = adjValues[9];
        float fade = adjValues[10];
        float vibrance = adjValues[13];
        float sharpness = adjValues[14];
        float clarity = adjValues[15];

        contrast *= (1f + adjContrast * 0.75f + autoC * 0.25f + clarity * 0.30f + sharpness * 0.20f - fade * 0.25f);
        sat *= (1f + adjSat * 0.90f + eSat * 0.90f + vibrance * 0.55f + colorC * 0.25f);
        contrast *= 1f + (curveContrast - 1f) * 0.9f;
        if (sat < 0f) sat = 0f;
        if (contrast < 0.2f) contrast = 0.2f;

        brightOffset += (brightness * 75f) + (eLight * 60f) + (curveRGB * 65f)
                + (shadows * 32f) + (whites * 36f) - (blacks * 36f) + (fade * 28f);

        // Temperature & Tint
        rScale *= (1f + temp * 0.28f + tint * 0.10f + curveR * 0.32f);
        gScale *= (1f - Math.abs(tint) * 0.08f + tint * 0.14f + curveG * 0.32f);
        bScale *= (1f - temp * 0.28f - tint * 0.08f + curveB * 0.32f);

        // 1. Saturation
        ColorMatrix satMat = new ColorMatrix();
        satMat.setSaturation(sat);
        cm.postConcat(satMat);

        // 2. Hue rotation (HSL)
        if (Math.abs(eHue) > 0.01f) {
            float angle = eHue * 180f;
            float rad = (float) Math.toRadians(angle);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            float lumR = 0.213f, lumG = 0.715f, lumB = 0.072f;
            ColorMatrix hueMat = new ColorMatrix(new float[]{
                    lumR + cos * (1 - lumR) + sin * (-lumR), lumG + cos * (-lumG) + sin * (-lumG), lumB + cos * (-lumB) + sin * (1 - lumB), 0, 0,
                    lumR + cos * (-lumR) + sin * 0.143f, lumG + cos * (1 - lumG) + sin * 0.140f, lumB + cos * (-lumB) + sin * (-0.283f), 0, 0,
                    lumR + cos * (-lumR) + sin * (-(1 - lumR)), lumG + cos * (-lumG) + sin * lumG, lumB + cos * (1 - lumB) + sin * lumB, 0, 0,
                    0, 0, 0, 1, 0
            });
            cm.postConcat(hueMat);
        }

        // 3. Contrast + RGB scale + Brightness offset
        float t = (1f - contrast) * 127.5f + brightOffset;
        ColorMatrix cbMat = new ColorMatrix(new float[]{
                contrast * rScale, 0, 0, 0, t,
                0, contrast * gScale, 0, 0, t,
                0, 0, contrast * bScale, 0, t,
                0, 0, 0, 1, 0
        });
        cm.postConcat(cbMat);
        return cm;
    }

    // ---------- Меню плеера: звук/субтитры, усиление, таймер сна ----------
    private int boostPct = 100;
    private boolean sleepAtEnd = false;
    private TextView btnNextEpisode;
    private final Runnable sleepRun = new Runnable() {
        @Override public void run() {
            startSleepFade();
        }
    };
    private int fadeStep = 0;
    private final Runnable fadeRun = new Runnable() {
        @Override public void run() {
            if (mediaPlayer == null) return;
            fadeStep++;
            int steps = 20;
            try {
                if (fadeStep >= steps) {
                    mediaPlayer.pause();
                    mediaPlayer.setVolume(boostPct);
                    isPlayingState = false;
                    btnPlayPause.setImageResource(R.drawable.ic_play);
                    showGestureText("Таймер сна: пауза");
                    return;
                }
                mediaPlayer.setVolume(Math.max(0, boostPct * (steps - fadeStep) / steps));
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, 150);
        }
    };

    private void startSleepFade() {
        handler.removeCallbacks(fadeRun);
        fadeStep = 0;
        handler.post(fadeRun);
    }

    // ---------- Сохранённый профиль видео ----------
    private static String csv(float[] a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) b.append(',');
            b.append(a[i]);
        }
        return b.toString();
    }

    private static void parseCsv(String s, float[] out) {
        if (s == null || s.length() == 0) return;
        String[] p = s.split(",");
        for (int i = 0; i < out.length && i < p.length; i++) {
            try { out[i] = Float.parseFloat(p[i]); } catch (Exception ignored) { }
        }
    }

    private void saveProfile() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("profile_saved", true)
                .putInt("profile_preset", currentFilterPreset)
                .putString("profile_adj", csv(adjValues))
                .putString("profile_curves", csv(curveValues))
                .putString("profile_hsl", hslHue + "," + hslSat + "," + hslLight)
                .putString("profile_pts", curvesView != null ? curvesView.serialize() : "")
                .putString("profile_hslpts", hslCurvesView != null ? hslCurvesView.serialize() : "")
                .putInt("profile_boost", boostPct)
                .apply();
    }

    private void applySavedProfile() {
        try {
            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (!sp.getBoolean("profile_saved", false) || !sp.getBoolean("pref_profile_auto", true)) return;
            parseCsv(sp.getString("profile_adj", null), adjValues);
            if (curvesView != null) curvesView.deserialize(sp.getString("profile_pts", null));
            if (hslCurvesView != null) hslCurvesView.deserialize(sp.getString("profile_hslpts", null));
            recomputeCurves();
            float[] hsl = new float[3];
            parseCsv(sp.getString("profile_hsl", null), hsl);
            hslHue = hsl[0]; hslSat = hsl[1]; hslLight = hsl[2];
            currentFilterPreset = sp.getInt("profile_preset", 0);
            boostPct = sp.getInt("profile_boost", 100);
            seekHslHue.setProgress(Math.round(hslHue * 100f) + 100);
            seekHslSat.setProgress(Math.round(hslSat * 100f) + 100);
            seekHslLight.setProgress(Math.round(hslLight * 100f) + 100);
            updateFilterOverlay();
            updateAdjDots();
            selectAdjItem(selectedAdj);
            selectFilterCard(currentFilterPreset);
        } catch (Throwable ignored) {
        }
    }

    // ---------- Боковая панель: аудио, субтитры, усиление, таймер сна ----------
    private LinearLayout soundPanel;

    private boolean soundPanelOpen() {
        return soundPanel != null && soundPanel.getVisibility() == View.VISIBLE;
    }

    private void hideSoundPanel() {
        if (soundPanel == null || soundPanel.getVisibility() != View.VISIBLE) return;
        final LinearLayout p = soundPanel;
        p.animate().cancel();
        p.animate().translationX(300f * getResources().getDisplayMetrics().density).alpha(0f).setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        p.setVisibility(View.GONE);
                        p.setTranslationX(0f);
                        p.setAlpha(1f);
                    }
                }).start();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView panelHeader(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFF8E8E93);
        t.setTextSize(12);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(4), dp(12), 0, dp(4));
        return t;
    }

    private TextView panelRow(String text, boolean checked, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText((checked ? "✓  " : "      ") + text);
        t.setTextColor(checked ? 0xFFE59A38 : 0xFFFFFFFF);
        t.setTextSize(14);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        if (checked) t.setBackgroundResource(R.drawable.bg_chip_active);
        t.setOnClickListener(l);
        return t;
    }

    private void showSoundPanel() {
        if (mediaPlayer == null || !isPrepared) {
            Toast.makeText(this, "Видео ещё загружается", Toast.LENGTH_SHORT).show();
            return;
        }
        ViewGroup root = (ViewGroup) adjustPanel.getParent();
        if (soundPanel == null) {
            soundPanel = new LinearLayout(this);
            soundPanel.setOrientation(LinearLayout.VERTICAL);
            soundPanel.setBackgroundResource(R.drawable.bg_ios_dock);
            soundPanel.setClickable(true);
            soundPanel.setFocusable(true);
            soundPanel.setElevation(dp(14));
            soundPanel.setPadding(dp(12), dp(12), dp(12), dp(12));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(290), ViewGroup.LayoutParams.MATCH_PARENT);
            lp.gravity = Gravity.END;
            lp.setMargins(0, dp(12), dp(12), dp(12));
            root.addView(soundPanel, lp);
        }
        fillSoundPanel();
        soundPanel.animate().cancel();
        handler.removeCallbacks(hideControls);
        controlsOverlay.setVisibility(View.GONE);
        if (adjustPanel.getVisibility() == View.VISIBLE) { adjustPanel.setVisibility(View.GONE); vlcVideoLayout.setTranslationY(0f); }
        soundPanel.setTranslationX(dp(300));
        soundPanel.setAlpha(0f);
        soundPanel.setVisibility(View.VISIBLE);
        soundPanel.bringToFront();
        soundPanel.animate().translationX(0f).alpha(1f).setDuration(260)
                .setInterpolator(new DecelerateInterpolator(2.0f)).start();
    }

    private void fillSoundPanel() {
        soundPanel.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Звук и субтитры");
        title.setTextColor(0xFFE59A38);
        title.setTextSize(14);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("✓");
        close.setGravity(Gravity.CENTER);
        close.setTextColor(0xFFFFFFFF);
        close.setTextSize(15);
        close.setTypeface(null, android.graphics.Typeface.BOLD);
        close.setBackgroundResource(R.drawable.bg_adj_circle);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideSoundPanel(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(dp(28), dp(28)));
        soundPanel.addView(head);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        sv.addView(box);
        soundPanel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        try {
            // Аудио
            box.addView(panelHeader("АУДИО"));
            MediaPlayer.TrackDescription[] aTracks = mediaPlayer.getAudioTracks();
            int curA = mediaPlayer.getAudioTrack();
            boolean anyA = false;
            if (aTracks != null) {
                int n = 0;
                for (final MediaPlayer.TrackDescription t : aTracks) {
                    if (t.id == -1) continue;
                    n++;
                    anyA = true;
                    box.addView(panelRow(t.name != null ? t.name : ("Дорожка " + n), t.id == curA, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            try { mediaPlayer.setAudioTrack(t.id); } catch (Throwable ignored) { }
                            fillSoundPanel();
                        }
                    }));
                }
            }
            if (!anyA) box.addView(panelRow("Нет дорожек", false, null));

            // Субтитры
            box.addView(panelHeader("СУБТИТРЫ"));
            MediaPlayer.TrackDescription[] sTracks = mediaPlayer.getSpuTracks();
            int curS = mediaPlayer.getSpuTrack();
            if (sTracks != null && sTracks.length > 0) {
                for (final MediaPlayer.TrackDescription t : sTracks) {
                    String name = t.id == -1 ? "Выкл" : (t.name != null ? t.name : "Дорожка");
                    box.addView(panelRow(name, t.id == curS, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            try { mediaPlayer.setSpuTrack(t.id); } catch (Throwable ignored) { }
                            fillSoundPanel();
                        }
                    }));
                }
            } else {
                box.addView(panelRow("Нет субтитров", false, null));
            }
        } catch (Throwable e) {
            box.addView(panelRow("Не удалось получить дорожки", false, null));
        }

        // Усиление
        box.addView(panelHeader("УСИЛЕНИЕ ЗВУКА"));
        LinearLayout boostRow = new LinearLayout(this);
        boostRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] vals = {100, 125, 150, 175, 200};
        for (final int val : vals) {
            TextView c = new TextView(this);
            c.setText(val + "%");
            c.setGravity(Gravity.CENTER);
            c.setTextSize(12);
            c.setTextColor(val == boostPct ? 0xFFE59A38 : 0xFFC7C7CC);
            c.setBackgroundResource(val == boostPct ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            c.setPadding(0, dp(8), 0, dp(8));
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    boostPct = val;
                    try { mediaPlayer.setVolume(boostPct); } catch (Throwable ignored) { }
                    fillSoundPanel();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            boostRow.addView(c, lp);
        }
        box.addView(boostRow);

        // Синхронизация
        box.addView(panelHeader("СИНХРОНИЗАЦИЯ"));
        box.addView(delayRow("Субтитры", true));
        box.addView(delayRow("Звук", false));

        // Таймер сна
        box.addView(panelHeader("ТАЙМЕР СНА"));
        final String[] labels = {"Выкл", "15 минут", "30 минут", "45 минут", "60 минут", "До конца видео"};
        final int[] mins = {0, 15, 30, 45, 60, -1};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean checked = (i == 0 && !sleepActive && !sleepAtEnd) || (i == 5 && sleepAtEnd)
                    || (i > 0 && i < 5 && sleepActive && sleepMinutesSel == mins[i]);
            box.addView(panelRow(labels[i], checked, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    handler.removeCallbacks(sleepRun);
                    handler.removeCallbacks(fadeRun);
                    try { mediaPlayer.setVolume(boostPct); } catch (Throwable ignored) { }
                    sleepAtEnd = false;
                    sleepActive = false;
                    sleepMinutesSel = 0;
                    if (mins[idx] > 0) {
                        sleepActive = true;
                        sleepMinutesSel = mins[idx];
                        handler.postDelayed(sleepRun, mins[idx] * 60000L);
                    } else if (mins[idx] < 0) {
                        sleepAtEnd = true;
                    }
                    showGestureText(idx == 0 ? "Таймер сна выключен" : "Таймер сна: " + labels[idx]);
                    fillSoundPanel();
                }
            }));
        }
    }

    private int sleepMinutesSel = 0;

    private View delayRow(String name, final boolean subs) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        TextView label = new TextView(this);
        label.setText(name);
        label.setTextColor(0xFFFFFFFF);
        label.setTextSize(14);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView val = new TextView(this);
        val.setTextColor(0xFFE59A38);
        val.setTextSize(13);
        val.setGravity(Gravity.CENTER);
        val.setMinWidth(dp(58));
        final long cur = subs ? spuDelayMs : audioDelayMs;
        val.setText((cur > 0 ? "+" : "") + String.format(java.util.Locale.US, "%.1f", cur / 1000f) + " с");
        for (int k = 0; k < 2; k++) {
            final int dir = k == 0 ? -1 : 1;
            TextView b = new TextView(this);
            b.setText(k == 0 ? "−" : "+");
            b.setTextColor(0xFFFFFFFF);
            b.setTextSize(18);
            b.setGravity(Gravity.CENTER);
            b.setBackgroundResource(R.drawable.bg_chip);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (subs) {
                        spuDelayMs += dir * 100;
                        try { mediaPlayer.setSpuDelay(spuDelayMs * 1000L); } catch (Throwable ignored) { }
                    } else {
                        audioDelayMs += dir * 100;
                        try { mediaPlayer.setAudioDelay(audioDelayMs * 1000L); } catch (Throwable ignored) { }
                    }
                    long c = subs ? spuDelayMs : audioDelayMs;
                    val.setText((c > 0 ? "+" : "") + String.format(java.util.Locale.US, "%.1f", c / 1000f) + " с");
                }
            });
            if (k == 1) row.addView(val);
            row.addView(b, new LinearLayout.LayoutParams(dp(40), dp(34)));
            if (k == 0) { /* val добавится перед "+" */ }
        }
        return row;
    }

    private void showPlayerMenu() {
        String sleepState = sleepAtEnd ? "до конца видео" : (sleepActive ? "включён" : "выкл");
        final String[] items = {
                "🔊 Аудио и субтитры",
                "🔉 Усиление звука: " + boostPct + "%",
                "😴 Таймер сна: " + sleepState
        };
        new UiDialog.Builder(this)
                .setTitle("Меню плеера")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 0) showAudioTrackDialog();
                        else if (which == 1) showBoostDialog();
                        else showSleepDialog();
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showBoostDialog() {
        final int[] vals = {100, 125, 150, 175, 200};
        String[] labels = new String[vals.length];
        int checked = 0;
        for (int i = 0; i < vals.length; i++) {
            labels[i] = vals[i] + "%" + (vals[i] > 100 ? "  (может искажать звук)" : "");
            if (vals[i] == boostPct) checked = i;
        }
        new UiDialog.Builder(this)
                .setTitle("Усиление звука")
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        boostPct = vals[which];
                        try {
                            if (mediaPlayer != null) mediaPlayer.setVolume(boostPct);
                        } catch (Throwable ignored) {
                        }
                        showGestureText("Усиление звука: " + boostPct + "%");
                        d.dismiss();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private boolean sleepActive = false;

    private void showSleepDialog() {
        final String[] labels = {"Выкл", "15 минут", "30 минут", "45 минут", "60 минут", "До конца видео"};
        final int[] mins = {0, 15, 30, 45, 60, -1};
        new UiDialog.Builder(this)
                .setTitle("Таймер сна")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        handler.removeCallbacks(sleepRun);
                        handler.removeCallbacks(fadeRun);
                        try {
                            if (mediaPlayer != null) mediaPlayer.setVolume(boostPct);
                        } catch (Throwable ignored) {
                        }
                        sleepAtEnd = false;
                        sleepActive = false;
                        if (mins[which] > 0) {
                            sleepActive = true;
                            handler.postDelayed(sleepRun, mins[which] * 60000L);
                        } else if (mins[which] < 0) {
                            sleepAtEnd = true;
                        }
                        showGestureText(which == 0 ? "Таймер сна выключен" : "Таймер сна: " + labels[which]);
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** За 15 секунд до конца показываем кнопку следующего видео (если оно есть в списке). */
    private void updateNextButton(int pos, int dur) {
        if (btnNextEpisode == null) return;
        if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("pref_next_button", true)) {
            if (btnNextEpisode.getVisibility() != View.GONE) btnNextEpisode.setVisibility(View.GONE);
            return;
        }
        boolean hasNext = playlistUris != null && playlistIndex >= 0 && playlistIndex < playlistUris.size() - 1;
        int left = dur - pos;
        boolean show = hasNext && !isLocked && dur > 0 && left > 0 && left <= 15000;
        int vis = show ? View.VISIBLE : View.GONE;
        if (show) placeNextButton();
        if (btnNextEpisode.getVisibility() != vis) btnNextEpisode.setVisibility(vis);
    }

    /** Правый нижний угол над полосой перемотки, с учётом выреза экрана. */
    private void placeNextButton() {
        int right = 0, bottom = 0;
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.view.WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            android.view.DisplayCutout cut = insets != null ? insets.getDisplayCutout() : null;
            if (cut != null) {
                right = cut.getSafeInsetRight();
                bottom = cut.getSafeInsetBottom();
            }
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) btnNextEpisode.getLayoutParams();
        if (lp.rightMargin != dp(16) + right || lp.bottomMargin != dp(76) + bottom) {
            lp.rightMargin = dp(16) + right;
            lp.bottomMargin = dp(76) + bottom;
            btnNextEpisode.setLayoutParams(lp);
        }
    }

    private void showAudioTrackDialog() {
        if (mediaPlayer == null || !isPrepared) {
            Toast.makeText(this, "Видео ещё загружается", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            MediaPlayer.TrackDescription[] aTracks = mediaPlayer.getAudioTracks();
            MediaPlayer.TrackDescription[] sTracks = mediaPlayer.getSpuTracks();
            final List<Integer> ids = new ArrayList<Integer>();
            final List<Boolean> isSub = new ArrayList<Boolean>();
            final List<String> labels = new ArrayList<String>();

            if (aTracks != null) {
                for (MediaPlayer.TrackDescription t : aTracks) {
                    if (t.id == -1) continue;
                    ids.add(t.id);
                    isSub.add(false);
                    labels.add("🔊 " + (t.name != null ? t.name : ("Аудио " + ids.size())));
                }
            }
            if (sTracks != null) {
                for (MediaPlayer.TrackDescription t : sTracks) {
                    ids.add(t.id);
                    isSub.add(true);
                    labels.add("💬 Субтитры: " + (t.name != null ? t.name : "Дорожка"));
                }
            }
            if (ids.isEmpty()) {
                Toast.makeText(this, "Дорожки не найдены", Toast.LENGTH_SHORT).show();
                return;
            }
            new UiDialog.Builder(this)
                    .setTitle("Аудио и субтитры")
                    .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            try {
                                if (isSub.get(which)) {
                                    mediaPlayer.setSpuTrack(ids.get(which));
                                } else {
                                    mediaPlayer.setAudioTrack(ids.get(which));
                                }
                                showGestureText(labels.get(which));
                            } catch (Exception e) {
                                Toast.makeText(PlayerActivity.this, "Не удалось переключить", Toast.LENGTH_SHORT).show();
                            }
                        }
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось получить список дорожек", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (pipEnabled && Build.VERSION.SDK_INT >= 26 && mediaPlayer != null && isPrepared && isPlayingState) {
            try {
                enterPictureInPictureMode(new PictureInPictureParams.Builder().build());
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            controlsOverlay.setVisibility(View.GONE);
            adjustPanel.setVisibility(View.GONE);
            vlcVideoLayout.setTranslationY(0f);
            btnUnlock.setVisibility(View.GONE);
        } else {
            controlsOverlay.setVisibility(View.VISIBLE);
            resetHideTimer();
        }
    }

    private void showGestureText(String text) {
        txtGestureInfo.setText(text);
        animOut(levelPill);
        animIn(txtGestureInfo, -dpPx(10));
        handler.removeCallbacks(hideGestureInfo);
        handler.postDelayed(hideGestureInfo, 1000);
    }

    private void savePosition() {
        if (rememberPos && mediaPlayer != null && isPrepared && videoUriStr != null) {
            try {
                int pos = (int) mediaPlayer.getTime();
                if (pos > 0) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putInt("pos_" + videoUriStr, pos)
                            .apply();
                }
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUI();
        if (bgAudioActive) {
            bgAudioActive = false;
            stopService(new Intent(this, PlaybackService.class));
        }
        if (mediaPlayer != null && isSurfaceDetached) {
            try {
                isSurfaceDetached = false;
                mediaPlayer.attachViews(vlcVideoLayout, null, false, true);
                applyAspectMode();
                vlcVideoLayout.post(new Runnable() {
                    @Override public void run() { updateFilterOverlay(); }
                });
                if (wasPlayingBeforePause) {
                    mediaPlayer.play();
                    isPlayingState = true;
                    btnPlayPause.setImageResource(R.drawable.ic_pause);
                } else {
                    // на паузе новый экран видео остаётся чёрным - перерисовываем кадр перемоткой на то же место
                    forceRedrawFrame(250);
                    forceRedrawFrame(900);
                }
            } catch (Exception ignored) {}
        }
    }

    private void forceRedrawFrame(long delayMs) {
        vlcVideoLayout.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (mediaPlayer == null || isSurfaceDetached || isPlayingState) return;
                try {
                    long t = mediaPlayer.getTime();
                    if (t >= 0) mediaPlayer.setTime(t);
                } catch (Throwable ignored) {
                }
            }
        }, delayMs);
    }

    @Override
    protected void onPause() {
        savePosition();
        boolean keepAudio = mediaPlayer != null && !isSurfaceDetached && isPlayingState && !isFinishing()
                && getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("pref_bg_audio", true)
                && !(Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode());
        if (keepAudio) {
            try {
                wasPlayingBeforePause = true;
                mediaPlayer.detachViews();
                isSurfaceDetached = true;
                bgAudioActive = true;
                updatePlaybackService(true);
            } catch (Exception ignored) {}
        } else if (mediaPlayer != null && !isSurfaceDetached) {
            try {
                wasPlayingBeforePause = isPlayingState;
                if (isPlayingState) {
                    mediaPlayer.pause();
                }
                mediaPlayer.detachViews();
                isSurfaceDetached = true;
            } catch (Exception ignored) {}
        }
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (isLocked) return;
        if (soundPanelOpen()) {
            hideSoundPanel();
            return;
        }
        if (adjustPanel.getVisibility() == View.VISIBLE) {
            hideAdjustPanelSmooth();
            return;
        }
        savePosition();
        super.onBackPressed();
        overridePendingTransition(R.anim.frost_pop_enter, R.anim.frost_exit);
    }

    // ---------- Анимации жестов ----------
    private int dpPx(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void animIn(View v, float fromY) {
        if (v == null) return;
        v.animate().cancel();
        if (v.getVisibility() != View.VISIBLE) {
            v.setAlpha(0f);
            v.setTranslationY(fromY);
            v.setScaleX(0.88f);
            v.setScaleY(0.88f);
            v.setVisibility(View.VISIBLE);
        }
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(new OvershootInterpolator(1.3f)).start();
    }

    private void animOut(final View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        v.animate().cancel();
        v.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        v.setVisibility(View.GONE);
                    }
                }).start();
    }

    private void showSpeedBadge() {
        animIn(speedBadge, -dpPx(16));
        for (int i = 0; i < chevLoops.size(); i++) chevLoops.get(i).cancel();
        chevLoops.clear();
        for (int i = 0; i < speedChevs.length; i++) {
            speedChevs[i].setAlpha(0.25f);
            android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(speedChevs[i], "alpha", 0.25f, 1f);
            a.setDuration(420);
            a.setStartDelay(i * 140L);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            a.start();
            chevLoops.add(a);
        }
    }

    private void hideSpeedBadge() {
        for (int i = 0; i < chevLoops.size(); i++) chevLoops.get(i).cancel();
        chevLoops.clear();
        animOut(speedBadge);
    }

    private void hideSeekCapsule() {
        animOut(seekCapsule);
    }

    private final Runnable hideLevelRun = new Runnable() {
        @Override
        public void run() {
            animOut(levelPill);
        }
    };

    private void showLevel(int iconRes, int pct) {
        if (pct < 0) pct = 0;
        if (pct > 100) pct = 100;
        levelIcon.setImageResource(iconRes);
        levelBar.setProgress(pct);
        levelText.setText(pct + "%");
        animOut(txtGestureInfo);
        animIn(levelPill, -dpPx(12));
        handler.removeCallbacks(hideLevelRun);
        handler.postDelayed(hideLevelRun, 900);
    }

    private final Runnable hideTapRun = new Runnable() {
        @Override
        public void run() {
            animOut(tapLeft);
            animOut(tapRight);
            tapAccumSec = 0;
        }
    };

    /** Реальная область картинки на экране (без чёрных полос), с учётом режима масштаба и зума. */
    private android.graphics.Rect videoRect() {
        View root = findViewById(R.id.playerRoot);
        int rw = root.getWidth(), rh = root.getHeight();
        android.graphics.Rect full = new android.graphics.Rect(0, 0, rw, rh);
        if (rw <= 0 || rh <= 0 || mediaPlayer == null || !isPrepared) return full;
        if (aspectMode == 1 || aspectMode == 3) return full;
        try {
            org.videolan.libvlc.interfaces.IMedia.VideoTrack vt = mediaPlayer.getCurrentVideoTrack();
            float vw, vh, ar;
            if (aspectMode == 2) {
                ar = 16f / 9f;
            } else {
                if (vt == null || vt.width <= 0 || vt.height <= 0) return full;
                vw = vt.width;
                vh = vt.height;
                if (vt.sarNum > 0 && vt.sarDen > 0) vw = vw * vt.sarNum / vt.sarDen;
                if (vt.orientation == 5 || vt.orientation == 6 || vt.orientation == 7 || vt.orientation == 8) {
                    float tmp = vw;
                    vw = vh;
                    vh = tmp;
                }
                ar = vw / vh;
            }
            float w, h;
            if ((float) rw / rh > ar) {
                h = rh;
                w = rh * ar;
            } else {
                w = rw;
                h = rw / ar;
            }
            w *= zoomScale;
            h *= zoomScale;
            int l = Math.round((rw - w) / 2f), t = Math.round((rh - h) / 2f);
            android.graphics.Rect r = new android.graphics.Rect(l, t, Math.round(l + w), Math.round(t + h));
            if (!r.intersect(full)) return full;
            return r;
        } catch (Throwable ignored) {
            return full;
        }
    }

    /** Всплеск у края экрана при двойном тапе: волна, бегущие стрелки и накопленные секунды. */
    private void showTapFeedback(boolean left) {
        View v = left ? tapLeft : tapRight;
        View other = left ? tapRight : tapLeft;
        TextView label = left ? txtTapLeft : txtTapRight;
        View[] chevs = left ? tapLeftChevs : tapRightChevs;

        if (other.getVisibility() == View.VISIBLE) {
            other.animate().cancel();
            other.setVisibility(View.GONE);
            tapAccumSec = 0;
        }
        if (v.getVisibility() == View.VISIBLE && tapAccumLeft == left) tapAccumSec += seekStepSec;
        else tapAccumSec = seekStepSec;
        tapAccumLeft = left;

        // волна строго внутри картинки видео, а не в чёрных полосах
        android.graphics.Rect vr = videoRect();
        int rootW = findViewById(R.id.playerRoot).getWidth();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
        lp.width = Math.max(dpPx(110), (int) (vr.width() * 0.45f));
        lp.height = vr.height();
        lp.topMargin = vr.top;
        lp.leftMargin = left ? vr.left : 0;
        lp.rightMargin = left ? 0 : Math.max(0, rootW - vr.right);
        v.setLayoutParams(lp);
        v.setPivotX(left ? 0f : lp.width);
        v.setPivotY(lp.height / 2f);
        label.animate().cancel();
        label.setScaleX(1.25f);
        label.setScaleY(1.25f);
        label.animate().scaleX(1f).scaleY(1f).setDuration(220).start();

        label.setText(tapAccumSec + " сек");

        v.animate().cancel();
        if (v.getVisibility() != View.VISIBLE) {
            v.setAlpha(0f);
            v.setScaleX(0.85f);
            v.setScaleY(0.85f);
            v.setVisibility(View.VISIBLE);
        }
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();

        for (int i = 0; i < chevs.length; i++) {
            final View c = chevs[i];
            int order = left ? (chevs.length - 1 - i) : i;
            c.animate().cancel();
            c.setAlpha(0.2f);
            c.animate().alpha(1f).setStartDelay(order * 90L).setDuration(140)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            c.animate().alpha(0.4f).setStartDelay(0).setDuration(260).start();
                        }
                    }).start();
        }

        handler.removeCallbacks(hideTapRun);
        handler.postDelayed(hideTapRun, 700);
    }

    // ---------- Жесты: перемотка, яркость/громкость, удержание 2.0x ----------
    private static final int G_NONE = 0, G_SEEK = 1, G_VOL = 2, G_BRIGHT = 3, G_LONG = 4, G_IGNORE = 5;
    private static final float G_DECIDE_PX = 18f;
    private static final float G_LONG_SLOP_PX = 20f;
    private static final long G_LONG_MS = 350L;
    private int gMode = G_NONE;
    private boolean gUsed = false;
    private float gDownX, gDownY;
    private long gStartTime, gSeekTarget;
    private int gStartVol;
    private float gStartBr, gPrevRate = 1.0f;
    private View seekCapsule, speedBadge, levelPill, tapLeft, tapRight;
    private TextView txtSeekTime, txtSeekDelta, levelText, txtTapLeft, txtTapRight;
    private android.widget.ProgressBar progSeek, levelBar;
    private ImageView levelIcon;
    private View[] speedChevs, tapLeftChevs, tapRightChevs;
    private final List<android.animation.ObjectAnimator> chevLoops = new ArrayList<android.animation.ObjectAnimator>();
    private int tapAccumSec = 0;
    private boolean tapAccumLeft = false;

    private final Runnable longPressRun = new Runnable() {
        @Override
        public void run() {
            if (gMode != G_NONE || isLocked || !gesturesEnabled || mediaPlayer == null || !isPrepared) return;
            gMode = G_LONG;
            gUsed = true;
            gPrevRate = speeds[speedIndex];
            try {
                mediaPlayer.setRate(2.0f);
            } catch (Throwable ignored) {
            }
            View root = findViewById(R.id.playerRoot);
            root.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            handler.removeCallbacks(hideGestureInfo);
            animOut(txtGestureInfo);
            showSpeedBadge();
        }
    };

    /** После смены скорости звук может пропасть: переход на то же место сбрасывает аудиобуфер. */
    private void resyncAudio() {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (mediaPlayer == null || !isPrepared || PlayerHolder.ended) return;
                try {
                    long t = mediaPlayer.getTime();
                    if (t > 0) mediaPlayer.setTime(t);
                } catch (Throwable ignored) { }
            }
        }, 150);
    }

    private void endLongSpeed() {
        if (gMode != G_LONG) return;
        try {
            if (mediaPlayer != null) {
                mediaPlayer.setRate(gPrevRate);
                resyncAudio();
            }
        } catch (Throwable ignored) {
        }
        hideSpeedBadge();
    }

    private void abortGesture() {
        handler.removeCallbacks(longPressRun);
        endLongSpeed();
        hideSeekCapsule();
        gMode = G_IGNORE;
    }

    private String formatDelta(long ms) {
        long sec = Math.abs(ms) / 1000;
        String sign = ms < 0 ? "-" : "+";
        long h = sec / 3600, m = (sec % 3600) / 60, ss = sec % 60;
        if (h > 0) return String.format(Locale.US, "%s%d:%02d:%02d", sign, h, m, ss);
        return String.format(Locale.US, "%s%02d:%02d", sign, m, ss);
    }

    /** Возвращает true, если касание превратилось в жест (тогда это не тап). */
    private boolean handleGestureTouch(View root, MotionEvent e, boolean scaling) {
        int act = e.getActionMasked();
        int w = root.getWidth(), h = root.getHeight();

        if (act == MotionEvent.ACTION_DOWN) {
            handler.removeCallbacks(longPressRun);
            gUsed = false;
            gDownX = e.getX();
            gDownY = e.getY();
            if (isLocked || !gesturesEnabled || mediaPlayer == null || !isPrepared) {
                gMode = G_IGNORE;
            } else {
                gMode = G_NONE;
                handler.postDelayed(longPressRun, G_LONG_MS);
            }
            return false;
        }

        if (act == MotionEvent.ACTION_POINTER_DOWN || scaling) {
            if (gMode != G_IGNORE) abortGesture();
            return gUsed;
        }

        if (gMode == G_IGNORE) return false;

        if (act == MotionEvent.ACTION_MOVE) {
            float dx = e.getX() - gDownX, dy = e.getY() - gDownY;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (gMode == G_NONE) {
                if (dist > G_LONG_SLOP_PX) handler.removeCallbacks(longPressRun);
                if (dist > G_DECIDE_PX && w > 0 && h > 0) {
                    handler.removeCallbacks(longPressRun);
                    if (Math.abs(dx) > Math.abs(dy) * 0.75f) {
                        gMode = G_SEEK;
                        gStartTime = mediaPlayer.getTime();
                    } else if (gDownX > w / 2.0f) {
                        gMode = G_VOL;
                        gStartVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                    } else {
                        gMode = G_BRIGHT;
                        float cur = getWindow().getAttributes().screenBrightness;
                        gStartBr = cur < 0 ? 0.5f : cur;
                    }
                    gUsed = true;
                }
            }
            if (gMode == G_SEEK) {
                long dur = mediaPlayer.getLength();
                float span = dur > 0 ? Math.min((float) dur, Math.min(240000f, Math.max(20000f, dur / 3f))) : 120000f;
                float effDx = dx - Math.signum(dx) * G_DECIDE_PX;
                long target = gStartTime + (long) (effDx / Math.max(1, w) * span);
                if (target < 0) target = 0;
                if (dur > 0 && target > dur) target = dur;
                gSeekTarget = target;
                txtSeekTime.setText(formatTime((int) target));
                long dlt = target - gStartTime;
                txtSeekDelta.setText((dlt < 0 ? "‹‹  " : "››  ") + formatDelta(dlt));
                progSeek.setProgress(dur > 0 ? (int) (target * 1000L / dur) : 0);
                animOut(txtGestureInfo);
                animOut(levelPill);
                animIn(seekCapsule, 0);
                long nowMs = System.currentTimeMillis();
                if (nowMs - lastScrubAt > 140) {
                    lastScrubAt = nowMs;
                    seekTo(target); // живой предпросмотр кадра во время движения пальца
                }
            } else if (gMode == G_VOL) {
                int next = Math.round(gStartVol - (dy - Math.signum(dy) * G_DECIDE_PX) / h * maxVolume * 1.3f);
                if (next < 0) next = 0;
                if (next > maxVolume) next = maxVolume;
                if (next != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
                }
                showLevel(R.drawable.ic_audio, next * 100 / Math.max(1, maxVolume));
            } else if (gMode == G_BRIGHT) {
                float br = gStartBr - (dy - Math.signum(dy) * G_DECIDE_PX) / h * 1.2f;
                if (br < 0.05f) br = 0.05f;
                if (br > 1.0f) br = 1.0f;
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = br;
                getWindow().setAttributes(lp);
                showLevel(R.drawable.ic_adj_bright, Math.round(br * 100));
            }
            return gUsed;
        }

        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            handler.removeCallbacks(longPressRun);
            boolean used = gUsed;
            if (gMode == G_SEEK && act == MotionEvent.ACTION_UP) {
                seekTo(gSeekTarget);
                seekBar.setProgress((int) gSeekTarget);
                txtCurrentTime.setText(formatTime((int) gSeekTarget));
            }
            if (gMode == G_LONG) endLongSpeed();
            hideSeekCapsule();
            gMode = G_NONE;
            gUsed = false;
            return used;
        }
        return gUsed;
    }

    private java.lang.reflect.Method fastSeekMethod;
    private boolean fastSeekLooked = false;
    private long lastScrubAt = 0;

    /** Быстрая перемотка (по ключевым кадрам): без зависаний; если метода нет - обычная. */
    private void seekTo(long ms) {
        if (mediaPlayer == null) return;
        // перемотка после конца: сначала перезапуск, позиция применится при старте
        if (pendingSeek >= 0 || replayIfEnded()) {
            pendingSeek = ms;
            return;
        }
        if (!fastSeekLooked) {
            fastSeekLooked = true;
            try { fastSeekMethod = MediaPlayer.class.getMethod("setTime", long.class, boolean.class); }
            catch (Throwable ignored) { fastSeekMethod = null; }
        }
        try {
            if (fastSeekMethod != null) { fastSeekMethod.invoke(mediaPlayer, ms, true); return; }
        } catch (Throwable ignored) { }
        mediaPlayer.setTime(ms);
    }

    private void skipBy(int deltaMs) {
        if (mediaPlayer == null || !isPrepared) return;
        long target = mediaPlayer.getTime() + deltaMs;
        long dur = mediaPlayer.getLength();
        if (target < 0) target = 0;
        if (dur > 0 && target > dur) target = dur;
        seekTo(target);
        seekBar.setProgress((int) target);
        txtCurrentTime.setText(formatTime((int) target));
    }

    private void resetHideTimer() {
        handler.removeCallbacks(hideControls);
        handler.postDelayed(hideControls, 3500);
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        );
    }

    private String formatTime(int ms) {
        int sec = ms / 1000;
        int h = sec / 3600;
        int m = (sec % 3600) / 60;
        int s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    @Override
    protected void onDestroy() {
        savePosition();
        super.onDestroy();
        try { unregisterReceiver(bgReceiver); } catch (Throwable ignored) { }
        stopService(new Intent(this, PlaybackService.class));
        handler.removeCallbacks(updateProgress);
        handler.removeCallbacks(hideControls);
        handler.removeCallbacks(sleepRun);
        handler.removeCallbacks(fadeRun);
        handler.removeCallbacks(longPressRun);
        handler.removeCallbacks(hideGestureInfo);
        boolean keep = isFinishing() && mediaPlayer != null && isPrepared && !PlayerHolder.ended
                && mediaPlayer == PlayerHolder.mp && keepSharedOnExit;
        if (keep) {
            try {
                if (mediaPlayer.isPlaying()) mediaPlayer.pause();
                mediaPlayer.setEventListener(PlayerHolder.idleListener);
                mediaPlayer.detachViews();
            } catch (Throwable ignored) { }
            PlayerHolder.boost = boostPct;
            PlayerHolder.plIndex = playlistIndex;
            PlayerHolder.title = txtTitle != null ? txtTitle.getText().toString() : PlayerHolder.title;
            PlayerHolder.activityOwns = false;
            mediaPlayer = null; libVLC = null; activePfd = null;
        } else {
            releaseVlcPlayer();
        }
    }
}
