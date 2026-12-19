package com.albaqarah.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.viewpager2.widget.ViewPager2;

public class MainActivity extends Activity implements PlaybackService.Listener {

    private ViewPager2 pager;
    private ImageButton playButton;
    private ImageButton nightButton;
    private TextView title;
    private TextView subtitle;
    private TextView modeLabel;
    private ImageView modeIcon;
    private View root;
    private View topBar;
    private View bottomBar;
    private PageAdapter adapter;

    private PlaybackService service;
    private boolean night;
    /** True after the user taps pause: swiping then changes page without starting the sound. */
    private boolean pausedByUser;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((PlaybackService.LocalBinder) binder).get();
            service.setListener(MainActivity.this);
            int page = currentPage();
            int servicePage = service.getPage();
            if (service.isPlaying() && servicePage >= PageData.FIRST_PAGE && servicePage != page) {
                // Range mode moved on while the app was closed: follow it.
                pausedByUser = false;
                pager.setCurrentItem(servicePage - PageData.FIRST_PAGE, false);
            } else if (servicePage == page) {
                pausedByUser = !service.isPlaying();
            } else if (pausedByUser) {
                service.loadPageOnly(page);
            } else {
                service.playPage(page);
            }
            showPlaying(service.isPlaying());
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        root = findViewById(R.id.root);
        topBar = findViewById(R.id.topBar);
        bottomBar = findViewById(R.id.bottomBar);
        pager = findViewById(R.id.pager);
        playButton = findViewById(R.id.playButton);
        nightButton = findViewById(R.id.nightButton);
        title = findViewById(R.id.title);
        subtitle = findViewById(R.id.subtitle);
        modeLabel = findViewById(R.id.modeLabel);
        modeIcon = findViewById(R.id.modeIcon);

        night = PageData.savedNight(this);
        adapter = new PageAdapter(this, night);
        pager.setAdapter(adapter);
        pager.setOffscreenPageLimit(1);
        // Right-to-left, like turning the pages of a printed Mushaf.
        pager.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        int startPage = PageData.savedPage(this);
        pager.setCurrentItem(startPage - PageData.FIRST_PAGE, false);
        showPageInfo(startPage);

        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                onPageChanged(position + PageData.FIRST_PAGE);
            }
        });

        playButton.setOnClickListener(v -> onPlayPauseClicked());
        nightButton.setOnClickListener(v -> {
            night = !night;
            PageData.saveNight(this, night);
            applyTheme();
        });
        findViewById(R.id.titleBox).setOnClickListener(v -> openPagePicker());
        findViewById(R.id.goToButton).setOnClickListener(v -> openPagePicker());
        findViewById(R.id.modeButton).setOnClickListener(v -> openModeDialog());

        applyTheme();
        showMode();
        showPlaying(false);
        askNotificationPermission();
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, PlaybackService.class), connection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        if (service != null) {
            service.setListener(null);
            service = null;
        }
        unbindService(connection);
        super.onStop();
    }

    private int currentPage() {
        return pager.getCurrentItem() + PageData.FIRST_PAGE;
    }

    private void goToPage(int page, boolean smooth) {
        pager.setCurrentItem(page - PageData.FIRST_PAGE, smooth);
    }

    private void onPageChanged(int page) {
        PageData.savePage(this, page);
        showPageInfo(page);
        if (service == null || service.getPage() == page) return;
        if (pausedByUser) {
            service.loadPageOnly(page);
        } else {
            service.playPage(page);
        }
    }

    private void onPlayPauseClicked() {
        if (service == null) return;
        int page = currentPage();
        if (service.getPage() != page) {
            service.playPage(page);
        } else {
            service.toggle();
        }
        pausedByUser = !service.isPlaying();
        showPlaying(service.isPlaying());
    }

    // ---- dialogs ----

    private void openPagePicker() {
        Dialogs.showPagePicker(this, night, currentPage(), page -> goToPage(page, false));
    }

    private void openModeDialog() {
        Dialogs.showModeDialog(this, night,
                PageData.savedMode(this),
                PageData.savedRangeStart(this),
                PageData.savedRangeEnd(this),
                PageData.savedRepeats(this),
                currentPage(),
                new Dialogs.ModeChosen() {
                    @Override
                    public void onPageMode() {
                        if (service != null) {
                            service.setPageMode();
                        } else {
                            PageData.saveMode(MainActivity.this, PageData.MODE_PAGE,
                                    PageData.savedRangeStart(MainActivity.this),
                                    PageData.savedRangeEnd(MainActivity.this),
                                    PageData.savedRepeats(MainActivity.this));
                        }
                        showMode();
                    }

                    @Override
                    public void onRange(int start, int end, int repeats) {
                        pausedByUser = false;
                        if (service != null) {
                            // Start the sound at page A first, so the swipe below doesn't restart it.
                            service.startRange(start, end, repeats);
                        } else {
                            PageData.saveMode(MainActivity.this, PageData.MODE_RANGE, start, end, repeats);
                        }
                        goToPage(Math.min(start, end), false);
                        showMode();
                        if (service != null) showPlaying(service.isPlaying());
                    }
                });
    }

    // ---- service callbacks ----

    @Override
    public void onPlaybackStateChanged(boolean playing) {
        runOnUiThread(() -> showPlaying(playing));
    }

    @Override
    public void onPageAdvanced(int page) {
        runOnUiThread(() -> goToPage(page, true));
    }

    // ---- UI ----

    private void showPlaying(boolean playing) {
        playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        playButton.setContentDescription(playing ? "إيقاف مؤقت" : "تشغيل");
    }

    private void showPageInfo(int page) {
        title.setText(PageData.title(page));
        subtitle.setText(PageData.verses(page) + "  ▾");
    }

    private void showMode() {
        int mode = PageData.savedMode(this);
        modeLabel.setText(PageData.modeSummary(mode,
                PageData.savedRangeStart(this),
                PageData.savedRangeEnd(this),
                PageData.savedRepeats(this)));
        modeIcon.setImageResource(mode == PageData.MODE_RANGE ? R.drawable.ic_range : R.drawable.ic_repeat_one);
    }

    private void applyTheme() {
        int pageColor = getColor(night ? R.color.page_night : R.color.page_day);
        int barColor = getColor(night ? R.color.bar_night : R.color.bar_day);
        root.setBackgroundColor(pageColor);
        topBar.setBackgroundColor(barColor);
        bottomBar.setBackgroundColor(barColor);
        getWindow().setStatusBarColor(barColor);
        getWindow().setNavigationBarColor(barColor);
        nightButton.setImageResource(night ? R.drawable.ic_day : R.drawable.ic_night);
        nightButton.setContentDescription(night ? "الوضع النهاري" : "الوضع الليلي");
        ColorStateList white = ColorStateList.valueOf(0xFFFFFFFF);
        playButton.setImageTintList(white);
        nightButton.setImageTintList(white);
        adapter.setNight(night);
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }
}
