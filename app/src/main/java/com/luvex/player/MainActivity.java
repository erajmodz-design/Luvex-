package com.luvex.player;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.RecoverableSecurityException;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.util.LruCache;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_PERM = 100;
    private static final int REQ_PICK = 101;
    private static final int REQ_DELETE = 102;
    private static final int REQ_RENAME = 103;
    private VideoItem pendingActionItem = null;
    private String pendingRenameDisplay = null;
    private static final String PREFS = "luvex_prefs";
    private static final String KEY_FAVS = "favorites_set";

    private static final int TAB_HOME = 0;
    private static final int TAB_FOLDERS = 1;
    private static final int TAB_FAVORITES = 2;
    private static final int TAB_SETTINGS = 3;

    private ListView listVideos, listFolders;
    private EditText editSearch;
    private TextView txtHeaderTitle, chipQuality, chipNew, chipSort;
    private TextView txtEmptyState, txtCurrentFolder;
    private LinearLayout searchAndFilters, layoutFolderHeader, miniPlayer;
    private ScrollView layoutSettings;
    private ImageView imgMiniThumb;
    private TextView txtMiniTitle;

    private ImageView iconTabHome, iconTabFolders, iconTabFavorites, iconTabSettings;
    private TextView txtTabHome, txtTabFolders, txtTabFavorites, txtTabSettings;
    private View dotTabHome, dotTabFolders, dotTabFavorites, dotTabSettings;
    private FrameLayout bottomDockWrap;
    private View tabGlassPill;
    private View[] tabViews;

    private TextView txtAspectVal, txtAutoRotateVal, txtSeekStepVal, txtDefaultSpeedVal;
    private FrameLayout swPipTrack, swResumeTrack, swGesturesTrack;
    private View swPipThumb, swResumeThumb, swGesturesThumb;
    private FrameLayout swProfileAutoTrack, swNextBtnTrack, swBgAudioTrack;
    private View swBgAudioThumb;
    private View swProfileAutoThumb, swNextBtnThumb;

    private final List<VideoItem> allVideos = new ArrayList<VideoItem>();
    private final List<VideoItem> shownVideos = new ArrayList<VideoItem>();
    private final List<FolderItem> folderItems = new ArrayList<FolderItem>();
    private final Set<String> favoriteUris = new HashSet<String>();

    private VideoAdapter adapter;
    private FolderAdapter folderAdapter;

    private int currentTab = TAB_HOME;
    private String selectedFolderPath = null;
    private int qualityFilter = 0;
    private boolean onlyNew = false;
    private boolean sortBySize = false;
    private String searchQuery = "";
    private int lastPlayedIndex = -1;
    private Uri lastPlayedUri = null;

    static class VideoItem {
        long id;
        String title;
        String info;
        String duration;
        String path;
        String folderPath;
        String folderName;
        long durMs;
        long sizeBytes;
        long dateAddedSec;
        long dateModifiedSec;
        String thumbPath;
        int height;
        boolean isNew;
        Uri uri;
    }

    static class FolderItem {
        String path;
        String name;
        int count;
        long totalBytes;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        android.content.IntentFilter mf = new android.content.IntentFilter();
        mf.addAction(PlaybackService.ACTION_TOGGLE);
        mf.addAction(PlaybackService.ACTION_STOP);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(miniReceiver, mf, android.content.Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(miniReceiver, mf);
        setContentView(R.layout.main);

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        }

        txtHeaderTitle = (TextView) findViewById(R.id.txtHeaderTitle);
        searchAndFilters = (LinearLayout) findViewById(R.id.searchAndFilters);
        layoutFolderHeader = (LinearLayout) findViewById(R.id.layoutFolderHeader);
        txtCurrentFolder = (TextView) findViewById(R.id.txtCurrentFolder);
        TextView btnFolderBack = (TextView) findViewById(R.id.btnFolderBack);

        listVideos = (ListView) findViewById(R.id.listVideos);
        listFolders = (ListView) findViewById(R.id.listFolders);
        txtEmptyState = (TextView) findViewById(R.id.txtEmptyState);
        layoutSettings = (ScrollView) findViewById(R.id.layoutSettings);

        editSearch = (EditText) findViewById(R.id.editSearch);
        chipQuality = (TextView) findViewById(R.id.chipQuality);
        chipNew = (TextView) findViewById(R.id.chipNew);
        chipSort = (TextView) findViewById(R.id.chipSort);
        final View chipRefresh = findViewById(R.id.chipRefresh);

        miniPlayer = (LinearLayout) findViewById(R.id.miniPlayer);
        imgMiniThumb = (ImageView) findViewById(R.id.imgMiniThumb);
        txtMiniTitle = (TextView) findViewById(R.id.txtMiniTitle);
        ImageButton btnMiniPlay = (ImageButton) findViewById(R.id.btnMiniPlay);
        ImageButton btnMiniNext = (ImageButton) findViewById(R.id.btnMiniNext);
        ImageButton btnMiniClose = (ImageButton) findViewById(R.id.btnMiniClose);

        final ImageButton btnPick = (ImageButton) findViewById(R.id.btnPickFile);
        final ImageButton btnProfile = (ImageButton) findViewById(R.id.btnProfile);
        headerPick = btnPick;
        headerProfile = btnProfile;

        iconTabHome = (ImageView) findViewById(R.id.iconTabHome);
        iconTabFolders = (ImageView) findViewById(R.id.iconTabFolders);
        iconTabFavorites = (ImageView) findViewById(R.id.iconTabFavorites);
        iconTabSettings = (ImageView) findViewById(R.id.iconTabSettings);

        txtTabHome = (TextView) findViewById(R.id.txtTabHome);
        txtTabFolders = (TextView) findViewById(R.id.txtTabFolders);
        txtTabFavorites = (TextView) findViewById(R.id.txtTabFavorites);
        txtTabSettings = (TextView) findViewById(R.id.txtTabSettings);

        dotTabHome = findViewById(R.id.dotTabHome);
        dotTabFolders = findViewById(R.id.dotTabFolders);
        dotTabFavorites = findViewById(R.id.dotTabFavorites);
        dotTabSettings = findViewById(R.id.dotTabSettings);
        bottomDockWrap = (FrameLayout) findViewById(R.id.bottomDockWrap);
        tabGlassPill = findViewById(R.id.tabGlassPill);
        tabViews = new View[]{
                findViewById(R.id.tabHome),
                findViewById(R.id.tabFolders),
                findViewById(R.id.tabFavorites),
                findViewById(R.id.tabSettings)
        };
        bottomDockWrap.post(new Runnable() {
            @Override public void run() {
                moveTabPill(currentTab, false);
            }
        });

        txtAspectVal = (TextView) findViewById(R.id.txtAspectVal);
        txtAutoRotateVal = (TextView) findViewById(R.id.txtAutoRotateVal);
        txtSeekStepVal = (TextView) findViewById(R.id.txtSeekStepVal);
        txtDefaultSpeedVal = (TextView) findViewById(R.id.txtDefaultSpeedVal);

        swPipTrack = (FrameLayout) findViewById(R.id.swPipTrack);
        swPipThumb = findViewById(R.id.swPipThumb);
        swProfileAutoTrack = (FrameLayout) findViewById(R.id.swProfileAutoTrack);
        swProfileAutoThumb = findViewById(R.id.swProfileAutoThumb);
        swNextBtnTrack = (FrameLayout) findViewById(R.id.swNextBtnTrack);
        swNextBtnThumb = findViewById(R.id.swNextBtnThumb);
        swBgAudioTrack = (FrameLayout) findViewById(R.id.swBgAudioTrack);
        swBgAudioThumb = findViewById(R.id.swBgAudioThumb);
        swResumeTrack = (FrameLayout) findViewById(R.id.swResumeTrack);
        swResumeThumb = findViewById(R.id.swResumeThumb);
        swGesturesTrack = (FrameLayout) findViewById(R.id.swGesturesTrack);
        swGesturesThumb = findViewById(R.id.swGesturesThumb);

        if (Build.VERSION.SDK_INT >= 21) {
            imgMiniThumb.setClipToOutline(true);
        }

        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        Set<String> savedFavs = sp.getStringSet(KEY_FAVS, null);
        if (savedFavs != null) {
            favoriteUris.addAll(savedFavs);
        }

        adapter = new VideoAdapter();
        listVideos.setAdapter(adapter);

        folderAdapter = new FolderAdapter();
        listFolders.setAdapter(folderAdapter);

        String savedUri = sp.getString("last_uri", null);
        String savedTitle = sp.getString("last_title", null);
        long savedId = sp.getLong("last_id", -1);
        if (savedUri != null) {
            lastPlayedUri = Uri.parse(savedUri);
            txtMiniTitle.setText(savedTitle != null ? savedTitle : "Последнее видео");
            miniPlayer.setVisibility(View.VISIBLE);
            loadMiniThumb(savedId);
        }

        findViewById(R.id.tabHome).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_HOME); }
        });
        findViewById(R.id.tabFolders).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_FOLDERS); }
        });
        findViewById(R.id.tabFavorites).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_FAVORITES); }
        });
        findViewById(R.id.tabSettings).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_SETTINGS); }
        });

        btnFolderBack.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                selectedFolderPath = null;
                refreshTabContent(0);
            }
        });

        listFolders.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                FolderItem folder = folderItems.get(position);
                selectedFolderPath = folder.path;
                txtCurrentFolder.setText(folder.name);
                refreshTabContent(0);
            }
        });

        btnPick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("video/*");
                startActivityForResult(i, REQ_PICK);
            }
        });

        btnProfile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showAboutDialog(); }
        });

        editSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().toLowerCase(Locale.getDefault()).trim();
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        chipQuality.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final int[] vals = {0, 2160, 1080, 720, 480};
                final String[] labels = {"Все разрешения", "4K (2160p)", "Full HD (1080p)", "HD (720p)", "SD (480p)"};
                int cur = 0;
                for (int i = 0; i < vals.length; i++) if (vals[i] == qualityFilter) cur = i;
                UiPopup.show(v, "Разрешение", labels, cur, false, new UiPopup.OnPick() {
                    @Override
                    public void onPick(int which) {
                        qualityFilter = vals[which];
                        if (qualityFilter == 0) chipQuality.setText("Все ▾");
                        else if (qualityFilter == 2160) chipQuality.setText("4K ▾");
                        else if (qualityFilter == 720) chipQuality.setText("HD ▾");
                        else chipQuality.setText(qualityFilter + "p ▾");
                        applyFilter();
                    }
                });
            }
        });

        chipNew.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onlyNew = !onlyNew;
                chipNew.setBackgroundResource(onlyNew ? R.drawable.bg_chip_active : R.drawable.bg_chip);
                chipNew.setTextColor(onlyNew ? 0xFFE59A38 : 0xFFC7C7CC);
                applyFilter();
            }
        });

        chipSort.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sortBySize = !sortBySize;
                chipSort.setBackgroundResource(sortBySize ? R.drawable.bg_chip_active : R.drawable.bg_chip);
                chipSort.setTextColor(sortBySize ? 0xFFE59A38 : 0xFFC7C7CC);
                applyFilter();
            }
        });

        chipRefresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.animate().cancel();
                v.setRotation(0f);
                v.animate().rotation(360f).setDuration(600)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                checkPermissionAndLoad();
            }
        });

        miniPlayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (PlayerHolder.alive()) {
                    openSharedPlayer();
                } else if (lastPlayedUri != null) {
                    openPlayer(lastPlayedUri, txtMiniTitle.getText().toString(), -1, lastPlayedIndex);
                }
            }
        });

        btnMiniPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (PlayerHolder.alive()) {
                    toggleSharedPlayback();
                } else if (lastPlayedUri != null) {
                    openPlayer(lastPlayedUri, txtMiniTitle.getText().toString(), -1, lastPlayedIndex);
                }
            }
        });

        btnMiniNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (PlayerHolder.alive()) {
                    if (PlayerHolder.plIndex >= 0) lastPlayedIndex = PlayerHolder.plIndex;
                    PlayerHolder.release();
                    stopService(new Intent(MainActivity.this, PlaybackService.class));
                }
                if (!shownVideos.isEmpty()) {
                    lastPlayedIndex = (lastPlayedIndex + 1) % shownVideos.size();
                    VideoItem next = shownVideos.get(lastPlayedIndex);
                    openPlayer(next.uri, next.title, next.id, lastPlayedIndex);
                }
            }
        });

        btnMiniClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (PlayerHolder.alive()) {
                    PlayerHolder.release();
                    stopService(new Intent(MainActivity.this, PlaybackService.class));
                }
                miniPlayer.animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        miniPlayer.setVisibility(View.GONE);
                        miniPlayer.setAlpha(1f);
                    }
                }).start();
            }
        });

        applySpringPress(findViewById(R.id.tabHome));
        applySpringPress(findViewById(R.id.tabFolders));
        applySpringPress(findViewById(R.id.tabFavorites));
        applySpringPress(findViewById(R.id.tabSettings));
        applySpringPress(btnMiniPlay);
        applySpringPress(btnMiniNext);
        applySpringPress(btnMiniClose);
        applySpringPress(chipQuality);
        applySpringPress(chipNew);
        applySpringPress(chipSort);
        applySpringPress(chipRefresh);
        applySpringPress(btnPick);
        applySpringPress(btnProfile);

        setupSettingsRows();
        switchTab(TAB_HOME);
        checkPermissionAndLoad();
    }

    private void showAboutDialog() {
        long totalBytes = 0;
        for (int i = 0; i < allVideos.size(); i++) {
            totalBytes += allVideos.get(i).sizeBytes;
        }
        String msg = "Видео в библиотеке: " + allVideos.size()
                + "\nВ избранном: " + favoriteUris.size()
                + "\nПапок: " + folderItems.size()
                + "\nОбщий размер: " + formatSize(totalBytes)
                + "\n\nLuvex v1.0";
        new UiDialog.Builder(MainActivity.this)
                .setTitle("О приложении Luvex")
                .setMessage(msg)
                .setPositiveButton("Ок", null)
                .show();
    }

    private void setupSettingsRows() {
        updateSettingsLabels();

        findViewById(R.id.rowAspect).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                String[] names = {"Оригинал", "Во весь экран", "16:9", "21:9"};
                UiPopup.show(txtAspectVal, "Соотношение сторон", names, sp.getInt("pref_aspect", 0) % 4, false,
                        new UiPopup.OnPick() {
                            @Override
                            public void onPick(int i) {
                                sp.edit().putInt("pref_aspect", i).apply();
                                updateSettingsLabels();
                            }
                        });
            }
        });

        findViewById(R.id.rowAutoRotate).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                String[] names = {"По датчику", "Горизонтально", "Как сейчас"};
                UiPopup.show(txtAutoRotateVal, "Автоповорот в плеере", names, sp.getInt("pref_autorotate", 0) % 3, false,
                        new UiPopup.OnPick() {
                            @Override
                            public void onPick(int i) {
                                sp.edit().putInt("pref_autorotate", i).apply();
                                updateSettingsLabels();
                            }
                        });
            }
        });

        findViewById(R.id.rowProfileAuto).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                sp.edit().putBoolean("pref_profile_auto", !sp.getBoolean("pref_profile_auto", true)).apply();
                updateSettingsLabels();
            }
        });
        findViewById(R.id.rowBgAudio).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                sp.edit().putBoolean("pref_bg_audio", !sp.getBoolean("pref_bg_audio", true)).apply();
                updateSettingsLabels();
            }
        });
        findViewById(R.id.rowNextBtn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                sp.edit().putBoolean("pref_next_button", !sp.getBoolean("pref_next_button", true)).apply();
                updateSettingsLabels();
            }
        });
        findViewById(R.id.rowVault).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openVault(); }
        });
        findViewById(R.id.rowProfileReset).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("profile_saved", false).apply();
                updateSettingsLabels();
                Toast.makeText(MainActivity.this, "Сохранённые настройки сброшены", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.rowPip).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                boolean cur = sp.getBoolean("pref_pip", true);
                sp.edit().putBoolean("pref_pip", !cur).apply();
                updateSettingsLabels();
            }
        });

        findViewById(R.id.rowSeekStep).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                final int[] steps = {5, 10, 15, 20, 30};
                String[] names = new String[steps.length];
                int cur = 1, saved = sp.getInt("pref_seek_step", 10);
                for (int i = 0; i < steps.length; i++) {
                    names[i] = steps[i] + " сек";
                    if (steps[i] == saved) cur = i;
                }
                UiPopup.show(txtSeekStepVal, "Шаг перемотки", names, cur, false, new UiPopup.OnPick() {
                    @Override
                    public void onPick(int i) {
                        sp.edit().putInt("pref_seek_step", steps[i]).apply();
                        updateSettingsLabels();
                    }
                });
            }
        });

        findViewById(R.id.rowDefaultSpeed).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                // показываем по возрастанию скорости, в настройках хранится индекс из SPEEDS
                final Integer[] order = speedOrder();
                String[] names = new String[order.length];
                int cur = 0, saved = sp.getInt("pref_speed_idx", 0) % SPEEDS.length;
                for (int i = 0; i < order.length; i++) {
                    names[i] = SPEEDS[order[i]] + "x";
                    if (order[i] == saved) cur = i;
                }
                UiPopup.show(txtDefaultSpeedVal, "Скорость по умолчанию", names, cur, false, new UiPopup.OnPick() {
                    @Override
                    public void onPick(int i) {
                        sp.edit().putInt("pref_speed_idx", order[i]).apply();
                        updateSettingsLabels();
                    }
                });
            }
        });

        findViewById(R.id.rowResume).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                boolean cur = sp.getBoolean("pref_remember_pos", true);
                sp.edit().putBoolean("pref_remember_pos", !cur).apply();
                updateSettingsLabels();
            }
        });

        findViewById(R.id.rowGestures).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                boolean cur = sp.getBoolean("pref_gestures", true);
                sp.edit().putBoolean("pref_gestures", !cur).apply();
                updateSettingsLabels();
            }
        });

        findViewById(R.id.rowClearHistory).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                SharedPreferences.Editor ed = sp.edit();
                Map<String, ?> all = sp.getAll();
                for (String k : all.keySet()) {
                    if (k.startsWith("pos_") || k.startsWith("last_")) {
                        ed.remove(k);
                    }
                }
                ed.apply();
                lastPlayedUri = null;
                miniPlayer.setVisibility(View.GONE);
                adapter.notifyDataSetChanged();
                Toast.makeText(MainActivity.this, "История просмотров очищена", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.rowSupport).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SupportActivity.class));
                overridePendingTransition(R.anim.frost_enter, R.anim.frost_pop_exit);
            }
        });

        findViewById(R.id.rowBugReport).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { SupportActivity.showBugReportDialog(MainActivity.this); }
        });

        findViewById(R.id.rowDonate).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { SupportActivity.showDonateDialog(MainActivity.this); }
        });

        findViewById(R.id.rowTerms).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { SupportActivity.showTermsDialog(MainActivity.this); }
        });

        findViewById(R.id.rowPrivacy).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { SupportActivity.showPrivacyDialog(MainActivity.this); }
        });

        findViewById(R.id.rowAbout).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showAboutDialog(); }
        });
    }

    /** Список скоростей: порядок индексов совпадает с PlayerActivity (старые настройки остаются рабочими). */
    static final float[] SPEEDS = {1.0f, 1.25f, 1.5f, 2.0f, 0.75f, 0.5f, 1.75f, 2.5f};

    static Integer[] speedOrder() {
        Integer[] order = new Integer[SPEEDS.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Float.compare(SPEEDS[a], SPEEDS[b]);
            }
        });
        return order;
    }

    private void updateSettingsLabels() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);

        int aspect = sp.getInt("pref_aspect", 0);
        String[] aspectNames = {"Оригинал ›", "Во весь экран ›", "16:9 ›", "21:9 ›"};
        txtAspectVal.setText(aspectNames[aspect % aspectNames.length]);

        int rot = sp.getInt("pref_autorotate", 0);
        String[] rotNames = {"По датчику ›", "Горизонтально ›", "Как сейчас ›"};
        txtAutoRotateVal.setText(rotNames[rot % rotNames.length]);

        int step = sp.getInt("pref_seek_step", 10);
        txtSeekStepVal.setText(step + " сек ›");

        int speedIdx = sp.getInt("pref_speed_idx", 0);
        txtDefaultSpeedVal.setText(SPEEDS[speedIdx % SPEEDS.length] + "x ›");

        setSwitchState(swPipTrack, swPipThumb, sp.getBoolean("pref_pip", true));
        setSwitchState(swProfileAutoTrack, swProfileAutoThumb, sp.getBoolean("pref_profile_auto", true));
        setSwitchState(swBgAudioTrack, swBgAudioThumb, sp.getBoolean("pref_bg_audio", true));
        setSwitchState(swNextBtnTrack, swNextBtnThumb, sp.getBoolean("pref_next_button", true));
        ((TextView) findViewById(R.id.txtProfileState)).setText(sp.getBoolean("profile_saved", false) ? "есть" : "нет");
        setSwitchState(swResumeTrack, swResumeThumb, sp.getBoolean("pref_remember_pos", true));
        setSwitchState(swGesturesTrack, swGesturesThumb, sp.getBoolean("pref_gestures", true));
    }

    private void setSwitchState(FrameLayout track, View thumb, boolean on) {
        track.setBackgroundResource(on ? R.drawable.bg_switch_on : R.drawable.bg_switch_off);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) thumb.getLayoutParams();
        lp.gravity = (on ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL;
        thumb.setLayoutParams(lp);
    }

    private ImageButton headerPick, headerProfile;

    private void switchTab(int tab) {
        int prevTab = currentTab;
        currentTab = tab;
        int hdrVis = (tab == TAB_SETTINGS) ? View.GONE : View.VISIBLE;
        if (headerPick != null) headerPick.setVisibility(hdrVis);
        if (headerProfile != null) headerProfile.setVisibility(hdrVis);
        selectedFolderPath = null;

        setTabVisual(iconTabHome, txtTabHome, dotTabHome, tab == TAB_HOME);
        setTabVisual(iconTabFolders, txtTabFolders, dotTabFolders, tab == TAB_FOLDERS);
        setTabVisual(iconTabFavorites, txtTabFavorites, dotTabFavorites, tab == TAB_FAVORITES);
        setTabVisual(iconTabSettings, txtTabSettings, dotTabSettings, tab == TAB_SETTINGS);
        moveTabPill(tab, true);

        if (tab == TAB_HOME) txtHeaderTitle.setText("Luvex");
        else if (tab == TAB_FOLDERS) txtHeaderTitle.setText("Папки");
        else if (tab == TAB_FAVORITES) txtHeaderTitle.setText("Избранные");
        else txtHeaderTitle.setText("Настройки");

        // на главной рядом с названием - логотип, на остальных вкладках - акцентная точка
        findViewById(R.id.headerLogo).setVisibility(tab == TAB_HOME ? View.VISIBLE : View.GONE);
        findViewById(R.id.headerDot).setVisibility(tab == TAB_HOME ? View.GONE : View.VISIBLE);

        int dir = (tab > prevTab) ? 1 : (tab < prevTab ? -1 : 0);
        refreshTabContent(dir);
    }

    private void setTabVisual(ImageView icon, TextView txt, View dot, boolean active) {
        int color = active ? 0xFFE59A38 : 0xFF8E8E93;
        icon.setColorFilter(color);
        txt.setTextColor(color);
        txt.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        if (active) {
            if (dot.getVisibility() != View.VISIBLE) {
                dot.setVisibility(View.VISIBLE);
                dot.setScaleX(0f);
                dot.setScaleY(0f);
                dot.animate().scaleX(1f).scaleY(1f).setDuration(240)
                        .setInterpolator(new OvershootInterpolator(2.2f)).start();
            }
        } else {
            dot.setVisibility(View.INVISIBLE);
        }
    }

    private void refreshTabContent(int slideDir) {
        if (currentTab == TAB_SETTINGS) {
            searchAndFilters.setVisibility(View.GONE);
            layoutFolderHeader.setVisibility(View.GONE);
            listVideos.setVisibility(View.GONE);
            listFolders.setVisibility(View.GONE);
            txtEmptyState.setVisibility(View.GONE);
            layoutSettings.setVisibility(View.VISIBLE);
            animateSlideIn(layoutSettings, slideDir);
            return;
        }

        layoutSettings.setVisibility(View.GONE);

        if (currentTab == TAB_FOLDERS && selectedFolderPath == null) {
            searchAndFilters.setVisibility(View.GONE);
            layoutFolderHeader.setVisibility(View.GONE);
            listVideos.setVisibility(View.GONE);
            listFolders.setVisibility(View.VISIBLE);
            animateSlideIn(listFolders, slideDir);
            txtEmptyState.setVisibility(folderItems.isEmpty() ? View.VISIBLE : View.GONE);
            if (folderItems.isEmpty()) txtEmptyState.setText("Папки с видео не найдены");
            folderAdapter.notifyDataSetChanged();
            return;
        }

        listFolders.setVisibility(View.GONE);
        listVideos.setVisibility(View.VISIBLE);
        animateSlideIn(listVideos, slideDir);
        if (currentTab == TAB_FOLDERS && selectedFolderPath != null) {
            searchAndFilters.setVisibility(View.GONE);
            layoutFolderHeader.setVisibility(View.VISIBLE);
        } else {
            layoutFolderHeader.setVisibility(View.GONE);
            searchAndFilters.setVisibility(View.VISIBLE);
        }
        applyFilter();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) adapter.notifyDataSetChanged();
        miniResumed = true;
        miniHandler.removeCallbacks(miniTick);
        miniHandler.post(miniTick);
    }

    @Override
    protected void onPause() {
        miniResumed = false;
        miniHandler.removeCallbacks(miniTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(miniReceiver); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    // ---------- Живой мини-плеер ----------
    private boolean miniResumed = false;
    private long miniShownUriHash = 0;
    private final android.os.Handler miniHandler = new android.os.Handler();
    private final Runnable miniTick = new Runnable() {
        @Override public void run() {
            syncMini();
            if (miniResumed) miniHandler.postDelayed(this, 500);
        }
    };

    private final android.content.BroadcastReceiver miniReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            if (!PlayerHolder.alive() || PlayerHolder.activityOwns || i == null) return;
            if (PlaybackService.ACTION_TOGGLE.equals(i.getAction())) {
                toggleSharedPlayback();
            } else if (PlaybackService.ACTION_STOP.equals(i.getAction())) {
                try { PlayerHolder.mp.pause(); } catch (Throwable ignored) { }
                stopService(new Intent(MainActivity.this, PlaybackService.class));
                syncMini();
            }
        }
    };

    private void syncMini() {
        if (!PlayerHolder.alive() || PlayerHolder.activityOwns) return;
        ImageButton play = (ImageButton) findViewById(R.id.btnMiniPlay);
        try {
            if (miniPlayer.getVisibility() != View.VISIBLE) {
                miniPlayer.setAlpha(0f);
                miniPlayer.setTranslationY(48f);
                miniPlayer.setVisibility(View.VISIBLE);
                miniPlayer.animate().alpha(1f).translationY(0f).setDuration(280)
                        .setInterpolator(new OvershootInterpolator(1.2f)).start();
            }
            long h = PlayerHolder.uri.hashCode();
            if (h != miniShownUriHash) {
                miniShownUriHash = h;
                txtMiniTitle.setText(PlayerHolder.title != null ? PlayerHolder.title : "Видео");
                try {
                    loadMiniThumb(ContentUris.parseId(Uri.parse(PlayerHolder.uri)));
                } catch (Throwable ignored) { }
            }
            boolean playing = PlayerHolder.mp.isPlaying();
            play.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
            long len = PlayerHolder.mp.getLength();
            long t = PlayerHolder.mp.getTime();
            float frac = (len > 0) ? Math.max(0f, Math.min(1f, t / (float) len)) : 0f;
            View fill = findViewById(R.id.miniProgFill);
            View rest = findViewById(R.id.miniProgRest);
            ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = frac;
            ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = 1f - frac;
            fill.requestLayout();
            if (PlayerHolder.ended && playing == false) {
                stopService(new Intent(this, PlaybackService.class));
            }
        } catch (Throwable ignored) { }
    }

    private void toggleSharedPlayback() {
        try {
            if (PlayerHolder.mp.isPlaying()) {
                PlayerHolder.mp.pause();
                stopService(new Intent(this, PlaybackService.class));
            } else {
                if (PlayerHolder.ended) {
                    PlayerHolder.mp.setTime(0);
                    PlayerHolder.ended = false;
                }
                PlayerHolder.mp.play();
                Intent si = new Intent(this, PlaybackService.class);
                si.putExtra("title", PlayerHolder.title);
                si.putExtra("playing", true);
                try {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(si); else startService(si);
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        syncMini();
    }

    private void openSharedPlayer() {
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("video_uri", PlayerHolder.uri);
        intent.putExtra("video_title", PlayerHolder.title);
        if (PlayerHolder.plUris != null && PlayerHolder.plIndex >= 0) {
            intent.putStringArrayListExtra("playlist_uris", PlayerHolder.plUris);
            intent.putStringArrayListExtra("playlist_titles", PlayerHolder.plTitles);
            intent.putExtra("playlist_index", PlayerHolder.plIndex);
        }
        startActivity(intent);
        overridePendingTransition(R.anim.frost_enter, R.anim.frost_pop_exit);
    }

    /** LIFO-очередь: сначала грузятся самые свежие запросы, т.е. строки, видимые на экране сейчас. */
    private final java.util.concurrent.ThreadPoolExecutor thumbPool = new java.util.concurrent.ThreadPoolExecutor(
            3, 3, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            new java.util.concurrent.LinkedBlockingDeque<Runnable>() {
                @Override
                public boolean offer(Runnable r) {
                    return offerFirst(r);
                }
            });
    private final java.util.Set<Long> thumbInFlight = java.util.Collections.newSetFromMap(
            new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
    private final LruCache<Long, Bitmap> thumbCache = new LruCache<Long, Bitmap>(
            (int) (Runtime.getRuntime().maxMemory() / 1024 / 6)) {
        @Override
        protected int sizeOf(Long key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    /** Позиция кадра: короткие ролики - середина, длинные - 25% (не дальше 10 минут). */
    private static long pickFrameMs(long durMs) {
        if (durMs <= 0) return 0;
        if (durMs <= 60000L) return durMs / 2;
        if (durMs <= 600000L) return (long) (durMs * 0.30);
        return Math.min((long) (durMs * 0.25), 600000L);
    }

    private Bitmap scaleDown(Bitmap frame) {
        if (frame == null) return null;
        int w = frame.getWidth(), h = frame.getHeight();
        if (w > 320) {
            return Bitmap.createScaledBitmap(frame, 320, Math.max(1, h * 320 / w), true);
        }
        return frame;
    }

    private VideoItem findItem(long id) {
        for (int i = 0; i < allVideos.size(); i++) {
            if (allVideos.get(i).id == id) return allVideos.get(i);
        }
        return null;
    }

    private Bitmap extractThumb(long videoId) {
        return extractThumb(findItem(videoId), videoId);
    }

    /** Память -> WEBP на диске -> генерация кадра (с сохранением в WEBP и в БД). */
    private Bitmap extractThumb(VideoItem item, long videoId) {
        Bitmap mem = thumbCache.get(videoId);
        if (mem != null) return mem;

        if (item != null && item.thumbPath != null) {
            File f = new File(item.thumbPath);
            if (f.exists()) {
                Bitmap fromDisk = android.graphics.BitmapFactory.decodeFile(item.thumbPath);
                if (fromDisk != null) {
                    thumbCache.put(videoId, fromDisk);
                    return fromDisk;
                }
            }
            item.thumbPath = null;
        }

        Bitmap bmp = generateThumb(videoId);
        if (bmp == null) return null;
        thumbCache.put(videoId, bmp);

        if (item != null) {
            java.io.FileOutputStream out = null;
            try {
                File dir = new File(getCacheDir(), "thumbs");
                if (!dir.exists()) dir.mkdirs();
                File target = new File(dir, videoId + "_" + item.dateModifiedSec + ".webp");
                out = new java.io.FileOutputStream(target);
                Bitmap.CompressFormat fmt = (Build.VERSION.SDK_INT >= 30)
                        ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
                if (bmp.compress(fmt, 80, out)) {
                    item.thumbPath = target.getAbsolutePath();
                    VideoCache.get(this).setThumb(videoId, item.thumbPath);
                }
            } catch (Throwable t) {
                android.util.Log.w("Luvex", "thumb save failed", t);
            } finally {
                try {
                    if (out != null) out.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return bmp;
    }

    private Bitmap generateThumb(long videoId) {
        Bitmap result = null;
        Uri uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videoId);

        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        android.os.ParcelFileDescriptor pfd = null;
        try {
            pfd = getContentResolver().openFileDescriptor(uri, "r");
            if (pfd != null) mmr.setDataSource(pfd.getFileDescriptor());
            else mmr.setDataSource(this, uri);
            long durMs = 0;
            try {
                String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (d != null) durMs = Long.parseLong(d);
            } catch (Exception ignored) {
            }
            long targetUs = pickFrameMs(durMs) * 1000L;
            Bitmap frame = null;
            if (Build.VERSION.SDK_INT >= 27) {
                try {
                    int vw = Integer.parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    int vh = Integer.parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    String rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                    if ("90".equals(rot) || "270".equals(rot)) {
                        int t = vw;
                        vw = vh;
                        vh = t;
                    }
                    if (vw > 0 && vh > 0) {
                        int dw = Math.min(320, vw);
                        int dh = Math.max(1, (int) ((long) vh * dw / vw));
                        // декодируем сразу в маленький размер - заметно быстрее
                        frame = mmr.getScaledFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, dw, dh);
                    }
                } catch (Throwable ignored) {
                }
            }
            if (frame == null) frame = mmr.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) frame = mmr.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST);
            if (frame == null) frame = mmr.getFrameAtTime();
            result = scaleDown(frame);
        } catch (Throwable t) {
            android.util.Log.w("Luvex", "frame extract failed for " + videoId, t);
        } finally {
            try {
                mmr.release();
            } catch (Throwable ignored) {
            }
            try {
                if (pfd != null) pfd.close();
            } catch (Throwable ignored) {
            }
        }

        if (result == null && Build.VERSION.SDK_INT >= 29) {
            try {
                result = getContentResolver().loadThumbnail(uri, new android.util.Size(320, 180), null);
            } catch (Throwable t) {
                android.util.Log.w("Luvex", "loadThumbnail failed for " + videoId, t);
            }
        }
        if (result == null) {
            try {
                result = MediaStore.Video.Thumbnails.getThumbnail(
                        getContentResolver(), videoId, MediaStore.Video.Thumbnails.MINI_KIND, null);
            } catch (Throwable ignored) {
            }
        }
        return result;
    }

    private void loadMiniThumb(final long videoId) {
        if (videoId <= 0) return;
        thumbPool.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = extractThumb(videoId);
                imgMiniThumb.post(new Runnable() {
                    @Override
                    public void run() {
                        if (bmp != null) imgMiniThumb.setImageBitmap(bmp);
                    }
                });
            }
        });
    }

    private void checkPermissionAndLoad() {
        String perm = (Build.VERSION.SDK_INT >= 33)
                ? "android.permission.READ_MEDIA_VIDEO"
                : "android.permission.READ_EXTERNAL_STORAGE";

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{perm}, REQ_PERM);
            return;
        }
        loadVideos();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_PERM && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadVideos();
        } else {
            Toast.makeText(this, "Разрешите доступ к видео или выберите файл значком папки", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null && data.getData() != null) {
            openPlayer(data.getData(), "Выбранное видео", -1, -1);
        } else if (requestCode == REQ_DELETE && resultCode == RESULT_OK) {
            if (pendingActionItem != null) {
                cleanupDeletedItem(pendingActionItem.uri.toString());
                pendingActionItem = null;
            }
            Toast.makeText(this, "Видео удалено", Toast.LENGTH_SHORT).show();
            loadVideos();
        } else if (requestCode == REQ_RENAME && resultCode == RESULT_OK) {
            if (pendingActionItem != null && pendingRenameDisplay != null) {
                executeRename(pendingActionItem, pendingRenameDisplay, false);
                pendingActionItem = null;
                pendingRenameDisplay = null;
            }
        }
    }

    private void openPlayer(Uri uri, String title, long videoId, int pos) {
        lastPlayedUri = uri;
        String safeTitle = (title != null) ? title : "Видео";
        txtMiniTitle.setText(safeTitle);
        if (miniPlayer.getVisibility() != View.VISIBLE) {
            miniPlayer.setAlpha(0f);
            miniPlayer.setTranslationY(48f);
            miniPlayer.setVisibility(View.VISIBLE);
            miniPlayer.animate().alpha(1f).translationY(0f).setDuration(280)
                    .setInterpolator(new OvershootInterpolator(1.2f)).start();
        }
        loadMiniThumb(videoId);

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("last_uri", uri.toString())
                .putString("last_title", safeTitle)
                .putLong("last_id", videoId)
                .apply();

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("video_uri", uri.toString());
        intent.putExtra("video_title", safeTitle);
        if (pos >= 0 && !shownVideos.isEmpty()) {
            ArrayList<String> uris = new ArrayList<String>();
            ArrayList<String> titles = new ArrayList<String>();
            for (int i = 0; i < shownVideos.size(); i++) {
                uris.add(shownVideos.get(i).uri.toString());
                titles.add(shownVideos.get(i).title);
            }
            intent.putStringArrayListExtra("playlist_uris", uris);
            intent.putStringArrayListExtra("playlist_titles", titles);
            intent.putExtra("playlist_index", pos);
        }
        startActivity(intent);
        overridePendingTransition(R.anim.frost_enter, R.anim.frost_pop_exit);
    }

    private int loadGen = 0;

    /** Достраивает вычисляемые поля из сырых (id, путь, длительность, размер, высота). */
    private void finishItem(VideoItem item, long nowSec) {
        if (item.title == null) item.title = "Video";
        if (item.path == null) item.path = "";
        File parent = (item.path.length() > 0) ? new File(item.path).getParentFile() : null;
        item.folderPath = (parent != null) ? parent.getAbsolutePath() : "/Видео";
        item.folderName = (parent != null && parent.getName().length() > 0) ? parent.getName() : "Видео";
        item.isNew = (nowSec - item.dateAddedSec) < (48 * 3600);
        item.duration = formatDuration(item.durMs);
        String res = (item.height > 0) ? (item.height + "p") : "HD";
        item.info = res + " • " + formatSize(item.sizeBytes);
        item.uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, item.id);
    }

    private List<VideoItem> queryMediaStore() {
        List<VideoItem> out = new ArrayList<VideoItem>();
        String[] proj = {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.DATE_MODIFIED
        };
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    proj, null, null,
                    MediaStore.Video.Media.DATE_ADDED + " DESC");
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    VideoItem item = new VideoItem();
                    item.id = cursor.getLong(0);
                    item.title = cursor.getString(1);
                    item.durMs = cursor.getLong(2);
                    item.sizeBytes = cursor.getLong(3);
                    item.height = cursor.getInt(4);
                    item.dateAddedSec = cursor.getLong(5);
                    item.path = cursor.getString(6);
                    item.dateModifiedSec = cursor.getLong(7);
                    out.add(item);
                }
            }
        } catch (Exception e) {
            android.util.Log.w("Luvex", "MediaStore query failed", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return out;
    }

    private static String signature(List<VideoItem> list) {
        StringBuilder sb = new StringBuilder(list.size() * 12);
        for (int i = 0; i < list.size(); i++) {
            VideoItem v = list.get(i);
            sb.append(v.id).append(':').append(v.dateModifiedSec).append(':').append(v.sizeBytes).append(';');
        }
        return sb.toString();
    }

    private List<VideoItem> rawVideos = new ArrayList<VideoItem>();

    private void applyLoaded(List<VideoItem> fullList) {
        rawVideos = fullList;
        Set<String> hidden = vaultSet();
        List<VideoItem> list = new ArrayList<VideoItem>();
        for (int i = 0; i < fullList.size(); i++) {
            if (!hidden.contains(fullList.get(i).uri.toString())) list.add(fullList.get(i));
        }
        allVideos.clear();
        allVideos.addAll(list);
        folderItems.clear();
        Map<String, FolderItem> folderMap = new HashMap<String, FolderItem>();
        for (int i = 0; i < list.size(); i++) {
            VideoItem item = list.get(i);
            FolderItem f = folderMap.get(item.folderPath);
            if (f == null) {
                f = new FolderItem();
                f.path = item.folderPath;
                f.name = item.folderName;
                folderMap.put(item.folderPath, f);
            }
            f.count++;
            f.totalBytes += item.sizeBytes;
        }
        folderItems.addAll(folderMap.values());
        Collections.sort(folderItems, new Comparator<FolderItem>() {
            @Override
            public int compare(FolderItem a, FolderItem b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        shownSignature = signature(fullList);
        refreshTabContent(0);
    }

    private String shownSignature = "";

    /**
     * Сначала мгновенно показывает список из локальной БД, затем в фоне сверяет его с MediaStore
     * и обновляет только то, что реально изменилось.
     */
    private void loadVideos() {
        final int gen = ++loadGen;
        final boolean showCachedFirst = allVideos.isEmpty();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final long nowSec = System.currentTimeMillis() / 1000L;
                VideoCache db = VideoCache.get(MainActivity.this);

                if (showCachedFirst) {
                    final List<VideoItem> cached = db.readAll();
                    if (!cached.isEmpty()) {
                        for (int i = 0; i < cached.size(); i++) finishItem(cached.get(i), nowSec);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (gen == loadGen) applyLoaded(cached);
                            }
                        });
                    }
                }

                final List<VideoItem> fresh = queryMediaStore();
                for (int i = 0; i < fresh.size(); i++) finishItem(fresh.get(i), nowSec);
                db.sync(fresh);
                final String sig = signature(fresh);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != loadGen) return;
                        if (sig.equals(shownSignature) && !allVideos.isEmpty()) return;
                        applyLoaded(fresh);
                    }
                });

                // Фоновая подготовка обложек только для новых/изменённых файлов (по одной, без спешки)
                try {
                    Thread.currentThread().setPriority(Thread.MIN_PRIORITY);
                } catch (Exception ignored) {
                }
                for (int i = 0; i < fresh.size() && gen == loadGen; i++) {
                    VideoItem it = fresh.get(i);
                    if (it.thumbPath != null || thumbCache.get(it.id) != null) continue;
                    if (!thumbInFlight.add(it.id)) continue;
                    // ждём, пока пул занят видимыми строками - не отбираем у них декодеры
                    try {
                        while (gen == loadGen && (thumbPool.getActiveCount() > 0 || !thumbPool.getQueue().isEmpty())) {
                            Thread.sleep(150);
                        }
                    } catch (InterruptedException ie) {
                        thumbInFlight.remove(it.id);
                        return;
                    }
                    if (gen != loadGen) {
                        thumbInFlight.remove(it.id);
                        return;
                    }
                    try {
                        extractThumb(it, it.id);
                    } finally {
                        thumbInFlight.remove(it.id);
                    }
                }
            }
        }).start();
    }

    private void applyFilter() {
        shownVideos.clear();
        for (int i = 0; i < allVideos.size(); i++) {
            VideoItem item = allVideos.get(i);
            if (currentTab == TAB_FAVORITES && !favoriteUris.contains(item.uri.toString())) continue;
            if (currentTab == TAB_FOLDERS && selectedFolderPath != null && !selectedFolderPath.equals(item.folderPath)) continue;

            if (currentTab != TAB_FOLDERS) {
                if (qualityFilter == 2160 && item.height < 2000) continue;
                if (qualityFilter == 1080 && (item.height < 1000 || item.height >= 2000)) continue;
                if (qualityFilter == 720 && (item.height < 680 || item.height >= 1000)) continue;
                if (qualityFilter == 480 && (item.height <= 0 || item.height >= 680)) continue;
                if (onlyNew && !item.isNew) continue;
                if (searchQuery.length() > 0 && !item.title.toLowerCase(Locale.getDefault()).contains(searchQuery)) {
                    continue;
                }
            }
            shownVideos.add(item);
        }
        if (sortBySize) {
            Collections.sort(shownVideos, new Comparator<VideoItem>() {
                @Override
                public int compare(VideoItem a, VideoItem b) {
                    return Long.compare(b.sizeBytes, a.sizeBytes);
                }
            });
        }
        adapter.notifyDataSetChanged();

        if (currentTab == TAB_HOME || currentTab == TAB_FAVORITES || (currentTab == TAB_FOLDERS && selectedFolderPath != null)) {
            if (shownVideos.isEmpty()) {
                txtEmptyState.setVisibility(View.VISIBLE);
                txtEmptyState.setText(currentTab == TAB_FAVORITES
                        ? "Нажмите на сердечко на видео,\nчтобы добавить в Избранное"
                        : "Видео не найдены");
            } else {
                txtEmptyState.setVisibility(View.GONE);
            }
        }
    }

    private void toggleFavorite(String uriStr) {
        if (favoriteUris.contains(uriStr)) {
            favoriteUris.remove(uriStr);
        } else {
            favoriteUris.add(uriStr);
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putStringSet(KEY_FAVS, new HashSet<String>(favoriteUris))
                .apply();
        if (currentTab == TAB_FAVORITES) {
            applyFilter();
        } else {
            adapter.notifyDataSetChanged();
        }
    }

    private String formatSize(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1024.0) {
            return String.format(Locale.US, "%.1f ГБ", mb / 1024.0);
        }
        return String.format(Locale.US, "%.1f МБ", mb);
    }

    private String formatDuration(long ms) {
        long sec = ms / 1000;
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private void showVideoOptionsDialog(final VideoItem item, final int pos) {
        final String uriStr = item.uri.toString();
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        int savedPos = sp.getInt("pos_" + uriStr, 0);
        boolean isFav = favoriteUris.contains(uriStr);

        final List<String> labels = new ArrayList<String>();
        final List<Integer> actions = new ArrayList<Integer>();

        labels.add(savedPos > 2000 ? ("▶ Продолжить с " + formatDuration(savedPos)) : "▶ Воспроизвести");
        actions.add(0);

        labels.add(isFav ? "☆ Убрать из избранного" : "★ Добавить в избранное");
        actions.add(1);

        labels.add("✎ Переименовать");
        actions.add(2);

        labels.add("↗ Поделиться");
        actions.add(3);

        if (savedPos > 2000) {
            labels.add("↺ Сбросить позицию просмотра");
            actions.add(4);
        }

        labels.add("ℹ Свойства файла");
        actions.add(5);

        labels.add("🔒 Скрыть в закрытую папку");
        actions.add(7);

        labels.add("✕ Удалить видео");
        actions.add(6);

        new UiDialog.Builder(MainActivity.this)
                .setTitle(item.title)
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int act = actions.get(which);
                        if (act == 0) {
                            lastPlayedIndex = pos;
                            openPlayer(item.uri, item.title, item.id, pos);
                        } else if (act == 1) {
                            toggleFavorite(uriStr);
                        } else if (act == 2) {
                            promptRename(item);
                        } else if (act == 3) {
                            shareVideo(item);
                        } else if (act == 4) {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove("pos_" + uriStr).apply();
                            adapter.notifyDataSetChanged();
                            Toast.makeText(MainActivity.this, "Позиция сброшена", Toast.LENGTH_SHORT).show();
                        } else if (act == 5) {
                            new UiDialog.Builder(MainActivity.this)
                                    .setTitle("Свойства файла")
                                    .setMessage("Имя: " + item.title
                                            + "\nКачество и размер: " + item.info
                                            + "\nДлительность: " + item.duration
                                            + "\nПапка: " + item.folderName
                                            + "\nПуть: " + item.path)
                                    .setPositiveButton("Ок", null)
                                    .show();
                        } else if (act == 7) {
                            hideInVault(item);
                        } else if (act == 6) {
                            promptDelete(item);
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ---------- Закрытая папка (PIN) ----------
    private Set<String> vaultSet() {
        return new HashSet<String>(getSharedPreferences(PREFS, MODE_PRIVATE)
                .getStringSet("vault_hidden", new HashSet<String>()));
    }

    private static String sha(String salt, String pin) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] b = md.digest((salt + ":" + pin).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private boolean hasPin() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getString("vault_hash", null) != null;
    }

    private void savePin(String pin) {
        String salt = Long.toHexString(System.nanoTime()) + Long.toHexString(new java.util.Random().nextLong());
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("vault_salt", salt).putString("vault_hash", sha(salt, pin)).apply();
    }

    private boolean checkPin(String pin) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String salt = sp.getString("vault_salt", "");
        return sha(salt, pin).equals(sp.getString("vault_hash", "x"));
    }

    private interface PinCallback { void onPin(String pin); }

    private void askPin(String title, String msg, final PinCallback cb) {
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
        et.setHint("4–8 цифр");
        et.setTextColor(0xFFFFFFFF);
        et.setHintTextColor(0xFF8E8E93);
        et.setGravity(android.view.Gravity.CENTER);
        et.setTextSize(22);
        et.setBackgroundColor(0x22FFFFFF);
        et.setPadding(24, 24, 24, 24);
        FrameLayout box = new FrameLayout(this);
        int m = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(m, 0, m, 0);
        box.addView(et);
        new UiDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setView(box)
                .setPositiveButton("Ок", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        cb.onPin(et.getText().toString());
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void createPin(final Runnable then) {
        askPin("Создайте PIN", "Он нужен для входа в закрытую папку. Не забудьте его: восстановить нельзя.", new PinCallback() {
            @Override public void onPin(final String p1) {
                if (p1.length() < 4) {
                    Toast.makeText(MainActivity.this, "PIN должен быть от 4 цифр", Toast.LENGTH_SHORT).show();
                    return;
                }
                askPin("Повторите PIN", "", new PinCallback() {
                    @Override public void onPin(String p2) {
                        if (!p1.equals(p2)) {
                            Toast.makeText(MainActivity.this, "PIN не совпал", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        savePin(p1);
                        if (then != null) then.run();
                    }
                });
            }
        });
    }

    private void withPin(final Runnable then) {
        if (!hasPin()) {
            createPin(then);
            return;
        }
        askPin("Закрытая папка", "Введите PIN", new PinCallback() {
            @Override public void onPin(String p) {
                if (checkPin(p)) then.run();
                else Toast.makeText(MainActivity.this, "Неверный PIN", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void hideInVault(final VideoItem item) {
        withPin(new Runnable() {
            @Override public void run() {
                Set<String> set = vaultSet();
                set.add(item.uri.toString());
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putStringSet("vault_hidden", set).apply();
                cleanupDeletedItem(item.uri.toString());
                applyLoaded(rawVideos);
                Toast.makeText(MainActivity.this, "Скрыто. Найти: Настройки → Закрытая папка", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void openVault() {
        withPin(new Runnable() {
            @Override public void run() { showVaultList(); }
        });
    }

    private void showVaultList() {
        Set<String> hidden = vaultSet();
        final List<VideoItem> items = new ArrayList<VideoItem>();
        for (int i = 0; i < rawVideos.size(); i++) {
            if (hidden.contains(rawVideos.get(i).uri.toString())) items.add(rawVideos.get(i));
        }
        UiDialog.Builder b = new UiDialog.Builder(this).setTitle("Закрытая папка");
        if (items.isEmpty()) {
            b.setMessage("Здесь пока пусто. Скрыть видео можно через долгое нажатие на него в списке.");
        } else {
            String[] names = new String[items.size()];
            for (int i = 0; i < names.length; i++) names[i] = items.get(i).title;
            b.setItems(names, new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    showVaultItem(items.get(which));
                }
            });
        }
        b.setNeutralButton("Сменить PIN", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { createPin(null); }
        });
        b.setPositiveButton("Закрыть", null);
        b.show();
    }

    private void showVaultItem(final VideoItem item) {
        new UiDialog.Builder(this)
                .setTitle(item.title)
                .setItems(new String[]{"▶ Воспроизвести", "↩ Вернуть из закрытой папки"}, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            Intent intent = new Intent(MainActivity.this, PlayerActivity.class);
                            intent.putExtra("video_uri", item.uri.toString());
                            intent.putExtra("video_title", item.title);
                            intent.putExtra("private", true);
                            startActivity(intent);
                            overridePendingTransition(R.anim.frost_enter, R.anim.frost_pop_exit);
                        } else {
                            Set<String> set = vaultSet();
                            set.remove(item.uri.toString());
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putStringSet("vault_hidden", set).apply();
                            applyLoaded(rawVideos);
                            Toast.makeText(MainActivity.this, "Видео возвращено в список", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Назад", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { showVaultList(); }
                })
                .show();
    }

    private void shareVideo(VideoItem item) {
        try {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("video/*");
            share.putExtra(Intent.EXTRA_STREAM, item.uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Поделиться видео"));
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось поделиться файлом", Toast.LENGTH_SHORT).show();
        }
    }

    private void promptRename(final VideoItem item) {
        String curName = item.title != null ? item.title : "";
        int dot = curName.lastIndexOf('.');
        final String base = (dot > 0) ? curName.substring(0, dot) : curName;
        final String ext = (dot > 0) ? curName.substring(dot) : "";

        final EditText input = new EditText(this);
        input.setText(base);
        input.setSelection(base.length());
        int pad = Math.round(18 * getResources().getDisplayMetrics().density);
        FrameLayout wrap = new FrameLayout(this);
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0xFF8E8E93);
        input.setBackground(new android.graphics.drawable.GradientDrawable() {{
            setColor(0xFF1E1E22);
            setCornerRadius(pad * 0.8f);
            setStroke(1, 0xFF34343C);
        }});
        input.setPadding(pad, pad * 3 / 4, pad, pad * 3 / 4);
        wrap.addView(input);

        new UiDialog.Builder(this)
                .setTitle("Переименовать видео")
                .setView(wrap)
                .setPositiveButton("Сохранить", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String typed = input.getText().toString().trim();
                        if (typed.isEmpty()) return;
                        String finalName = (ext.length() > 0 && !typed.contains(".")) ? (typed + ext) : typed;
                        executeRename(item, finalName, true);
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void executeRename(VideoItem item, String newDisplayName, boolean askPermissionIfNeeded) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Video.Media.DISPLAY_NAME, newDisplayName);
            int rows = getContentResolver().update(item.uri, cv, null, null);
            if (rows > 0) {
                Toast.makeText(this, "Переименовано", Toast.LENGTH_SHORT).show();
                loadVideos();
                return;
            }
        } catch (SecurityException se) {
            if (askPermissionIfNeeded) {
                try {
                    if (Build.VERSION.SDK_INT >= 30) {
                        pendingActionItem = item;
                        pendingRenameDisplay = newDisplayName;
                        PendingIntent pi = MediaStore.createWriteRequest(
                                getContentResolver(), Collections.singletonList(item.uri));
                        startIntentSenderForResult(pi.getIntentSender(), REQ_RENAME, null, 0, 0, 0);
                        return;
                    } else if (Build.VERSION.SDK_INT == 29 && se instanceof RecoverableSecurityException) {
                        pendingActionItem = item;
                        pendingRenameDisplay = newDisplayName;
                        RecoverableSecurityException rse = (RecoverableSecurityException) se;
                        startIntentSenderForResult(
                                rse.getUserAction().getActionIntent().getIntentSender(),
                                REQ_RENAME, null, 0, 0, 0);
                        return;
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        Toast.makeText(this, "Не удалось переименовать файл", Toast.LENGTH_SHORT).show();
    }

    private void promptDelete(final VideoItem item) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                pendingActionItem = item;
                PendingIntent pi = MediaStore.createDeleteRequest(
                        getContentResolver(), Collections.singletonList(item.uri));
                startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE, null, 0, 0, 0);
                return;
            } catch (Exception e) {
                Toast.makeText(this, "Не удалось запросить удаление", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        new UiDialog.Builder(this)
                .setTitle("Удалить видео?")
                .setMessage(item.title)
                .setPositiveButton("Удалить", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            int rows = getContentResolver().delete(item.uri, null, null);
                            if (rows > 0) {
                                cleanupDeletedItem(item.uri.toString());
                                Toast.makeText(MainActivity.this, "Видео удалено", Toast.LENGTH_SHORT).show();
                                loadVideos();
                                return;
                            }
                        } catch (SecurityException se) {
                            if (Build.VERSION.SDK_INT == 29 && se instanceof RecoverableSecurityException) {
                                try {
                                    pendingActionItem = item;
                                    RecoverableSecurityException rse = (RecoverableSecurityException) se;
                                    startIntentSenderForResult(
                                            rse.getUserAction().getActionIntent().getIntentSender(),
                                            REQ_DELETE, null, 0, 0, 0);
                                    return;
                                } catch (Exception ignored) {}
                            }
                        } catch (Exception ignored) {}
                        Toast.makeText(MainActivity.this, "Не удалось удалить файл", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void cleanupDeletedItem(String uriStr) {
        favoriteUris.remove(uriStr);
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        SharedPreferences.Editor ed = sp.edit();
        ed.remove("pos_" + uriStr);
        ed.putStringSet(KEY_FAVS, new HashSet<String>(favoriteUris));
        if (lastPlayedUri != null && uriStr.equals(lastPlayedUri.toString())) {
            lastPlayedUri = null;
            ed.remove("last_uri").remove("last_title").remove("last_id");
            miniPlayer.setVisibility(View.GONE);
        }
        ed.apply();
    }

    private void moveTabPill(int tabIndex, boolean animate) {
        if (bottomDockWrap == null || tabGlassPill == null || tabViews == null) return;
        int innerW = bottomDockWrap.getWidth() - bottomDockWrap.getPaddingLeft() - bottomDockWrap.getPaddingRight();
        if (innerW <= 0) return;
        float tabW = innerW / 4f;
        ViewGroup.LayoutParams lp = tabGlassPill.getLayoutParams();
        if (lp.width != Math.round(tabW)) {
            lp.width = Math.round(tabW);
            tabGlassPill.setLayoutParams(lp);
        }
        float targetX = tabIndex * tabW;
        if (animate) {
            tabGlassPill.animate().translationX(targetX).setDuration(300)
                    .setInterpolator(new OvershootInterpolator(1.05f)).start();
        } else {
            tabGlassPill.setTranslationX(targetX);
        }
    }

    private void animateSlideIn(View target, int dir) {
        if (dir == 0) {
            target.setAlpha(0f);
            target.animate().alpha(1f).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            return;
        }
        float offset = dir * 36f * getResources().getDisplayMetrics().density;
        target.setTranslationX(offset);
        target.setAlpha(0f);
        target.animate().translationX(0f).alpha(1f).setDuration(250)
                .setInterpolator(new DecelerateInterpolator(1.8f)).start();
    }

    private void applySpringPress(final View v) {
        if (v == null) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90)
                            .setInterpolator(new DecelerateInterpolator()).start();
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(200)
                            .setInterpolator(new OvershootInterpolator(1.8f)).start();
                }
                return false;
            }
        });
    }

    class FolderAdapter extends BaseAdapter {
        @Override public int getCount() { return folderItems.size(); }
        @Override public Object getItem(int pos) { return folderItems.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override
        public View getView(int pos, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_folder, parent, false);
            }
            FolderItem item = folderItems.get(pos);
            ((TextView) convertView.findViewById(R.id.txtFolderName)).setText(item.name);
            ((TextView) convertView.findViewById(R.id.txtFolderInfo)).setText("Файлов: " + item.count + " • " + formatSize(item.totalBytes));
            return convertView;
        }
    }

    class VideoAdapter extends BaseAdapter {
        @Override public int getCount() { return shownVideos.size(); }
        @Override public Object getItem(int pos) { return shownVideos.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override
        public View getView(final int pos, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_video, parent, false);
            }
            final VideoItem item = shownVideos.get(pos);
            TextView title = (TextView) convertView.findViewById(R.id.txtTitle);
            TextView info = (TextView) convertView.findViewById(R.id.txtInfo);
            TextView dur = (TextView) convertView.findViewById(R.id.txtDuration);
            TextView badgeNew = (TextView) convertView.findViewById(R.id.txtNewBadge);
            ProgressBar progressWatch = (ProgressBar) convertView.findViewById(R.id.progressWatch);
            ImageButton btnFavorite = (ImageButton) convertView.findViewById(R.id.btnFavorite);
            ImageButton btnMore = (ImageButton) convertView.findViewById(R.id.btnMore);
            final ImageView thumb = (ImageView) convertView.findViewById(R.id.imgThumb);

            if (Build.VERSION.SDK_INT >= 21) {
                thumb.setClipToOutline(true);
            }

            final String uriStr = item.uri.toString();
            boolean isFav = favoriteUris.contains(uriStr);
            btnFavorite.setImageResource(isFav ? R.drawable.ic_heart_filled : R.drawable.ic_heart);
            btnFavorite.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleFavorite(uriStr);
                }
            });

            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            int savedPos = sp.getInt("pos_" + uriStr, 0);
            if (savedPos > 2000 && item.durMs > 0) {
                int pct = (int) ((savedPos * 100L) / item.durMs);
                if (pct < 2) pct = 2;
                if (pct > 100) pct = 100;
                progressWatch.setProgress(pct);
                progressWatch.setVisibility(View.VISIBLE);
                info.setText(item.info + " • С " + formatDuration(savedPos));
            } else {
                progressWatch.setVisibility(View.GONE);
                info.setText(item.info);
            }

            title.setText(item.title);
            dur.setText(item.duration);
            badgeNew.setVisibility(item.isNew ? View.VISIBLE : View.GONE);

            convertView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    lastPlayedIndex = pos;
                    openPlayer(item.uri, item.title, item.id, pos);
                }
            });

            btnMore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showVideoOptionsDialog(item, pos);
                }
            });

            thumb.setBackgroundResource(R.drawable.thumb_placeholder);
            thumb.setTag(Long.valueOf(item.id));
            Bitmap cachedBmp = thumbCache.get(item.id);
            if (cachedBmp == null && item.thumbPath != null) {
                // маленький WEBP с диска декодируется за миллисекунды - без мигания плейсхолдера
                try {
                    cachedBmp = android.graphics.BitmapFactory.decodeFile(item.thumbPath);
                    if (cachedBmp != null) thumbCache.put(item.id, cachedBmp);
                } catch (Throwable ignored) {
                }
            }
            if (cachedBmp != null) {
                thumb.setImageBitmap(cachedBmp);
            } else {
                thumb.setImageBitmap(null);
                thumbPool.execute(new Runnable() {
                    @Override
                    public void run() {
                        // строка уже переиспользована при прокрутке - не тратим время
                        if (!Long.valueOf(item.id).equals(thumb.getTag())) return;
                        final Bitmap bmp = extractThumb(item, item.id);
                        thumb.post(new Runnable() {
                            @Override
                            public void run() {
                                if (bmp != null && Long.valueOf(item.id).equals(thumb.getTag())) {
                                    thumb.setImageBitmap(bmp);
                                }
                            }
                        });
                    }
                });
            }

            return convertView;
        }
    }
}
