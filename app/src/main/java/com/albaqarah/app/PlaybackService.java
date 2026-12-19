package com.albaqarah.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

/**
 * Plays the recitation. Two modes:
 * - MODE_PAGE: the current page loops forever.
 * - MODE_RANGE: pages A..B play in order (each page N times), then back to A, forever.
 *   The service moves to the next page itself, so it keeps going with the screen off.
 */
public class PlaybackService extends Service implements AudioManager.OnAudioFocusChangeListener {

    public static final String ACTION_TOGGLE = "com.albaqarah.app.TOGGLE";

    private static final String CHANNEL_ID = "recitation";
    private static final int NOTIFICATION_ID = 1;

    public interface Listener {
        void onPlaybackStateChanged(boolean playing);

        /** The service moved to another page by itself (range mode). */
        void onPageAdvanced(int page);
    }

    public class LocalBinder extends Binder {
        PlaybackService get() {
            return PlaybackService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();

    private MediaPlayer player;
    private int page = -1;
    private boolean playing;
    private boolean resumeOnFocusGain;
    private boolean noisyRegistered;
    private boolean notificationShown;
    private Listener listener;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;

    private int mode;
    private int rangeStart;
    private int rangeEnd;
    private int repeats;
    /** How many times the current page has finished playing (range mode). */
    private int timesPlayed;

    /** Pauses when headphones are unplugged, like any music app. */
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            pause(false);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        audioManager = getSystemService(AudioManager.class);
        focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(this)
                .build();
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "التلاوة", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);

        mode = PageData.savedMode(this);
        rangeStart = PageData.savedRangeStart(this);
        rangeEnd = PageData.savedRangeEnd(this);
        repeats = PageData.savedRepeats(this);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_TOGGLE.equals(intent.getAction())) {
            if (player == null) {
                loadPage(PageData.savedPage(this));
            }
            toggle();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (!playing) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        playing = false;
        unregisterNoisy();
        audioManager.abandonAudioFocusRequest(focusRequest);
        releasePlayer();
        super.onDestroy();
    }

    // ---- public API for the activity ----

    public void setListener(Listener l) {
        listener = l;
    }

    public boolean isPlaying() {
        return playing;
    }

    public int getPage() {
        return page;
    }

    public int getMode() {
        return mode;
    }

    /** Switch to "repeat the page I'm on". Keeps playing the current page. */
    public void setPageMode() {
        mode = PageData.MODE_PAGE;
        PageData.saveMode(this, mode, rangeStart, rangeEnd, repeats);
        if (player != null) player.setLooping(true);
        timesPlayed = 0;
    }

    /** Switch to "pages A to B" and start from the beginning of page A. */
    public void startRange(int start, int end, int timesEach) {
        mode = PageData.MODE_RANGE;
        rangeStart = Math.min(start, end);
        rangeEnd = Math.max(start, end);
        repeats = Math.max(1, Math.min(5, timesEach));
        PageData.saveMode(this, mode, rangeStart, rangeEnd, repeats);
        loadPage(rangeStart);
        PageData.savePage(this, rangeStart);
        play();
    }

    /** Switches to a page and plays it from its beginning. */
    public void playPage(int newPage) {
        if (newPage != page || player == null) {
            loadPage(newPage);
        }
        play();
    }

    /** Switches to a page but stays paused. */
    public void loadPageOnly(int newPage) {
        if (newPage != page || player == null) {
            boolean wasPlaying = playing;
            loadPage(newPage);
            if (wasPlaying) {
                pause(false);
            } else if (notificationShown) {
                postNotification();
            }
        }
    }

    public void toggle() {
        if (playing) {
            pause(false);
        } else {
            play();
        }
    }

    // ---- playback ----

    private void loadPage(int newPage) {
        releasePlayer();
        page = newPage;
        playing = false;
        timesPlayed = 0;
        MediaPlayer mp = new MediaPlayer();
        try (AssetFileDescriptor afd = getAssets().openFd(PageData.audioAsset(newPage))) {
            mp.setAudioAttributes(attributes);
            mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            mp.setLooping(mode == PageData.MODE_PAGE);
            mp.setOnCompletionListener(m -> onPageFinished());
            mp.prepare();
            player = mp;
        } catch (Exception e) {
            mp.release();
            player = null;
        }
    }

    /** Range mode: the page ended. Repeat it, or move on to the next page. */
    private void onPageFinished() {
        if (mode != PageData.MODE_RANGE || !playing || player == null) return;
        timesPlayed++;
        if (timesPlayed < repeats) {
            player.seekTo(0);
            player.start();
            return;
        }
        int next = (page < rangeStart || page >= rangeEnd) ? rangeStart : page + 1;
        loadPage(next);
        PageData.savePage(this, next);
        if (player == null) {
            pause(false);
            return;
        }
        player.start();
        playing = true;
        updateForegroundNotification();
        if (listener != null) listener.onPageAdvanced(next);
    }

    private void play() {
        if (player == null) {
            if (page < 0) return;
            loadPage(page);
            if (player == null) return;
        }
        int result = audioManager.requestAudioFocus(focusRequest);
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;

        player.setLooping(mode == PageData.MODE_PAGE);
        player.setVolume(1f, 1f);
        player.start();
        playing = true;
        resumeOnFocusGain = false;
        registerNoisy();

        // Keep the service alive after the activity unbinds.
        try {
            startService(new Intent(this, PlaybackService.class));
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } catch (RuntimeException e) {
            // Android refused a background start; keep playing anyway.
            postNotification();
        }
        notifyListener();
    }

    private void pause(boolean keepFocus) {
        if (player != null && player.isPlaying()) {
            player.pause();
        }
        boolean wasPlaying = playing;
        playing = false;
        unregisterNoisy();
        if (keepFocus) {
            // Short interruption (a call): stay in the foreground so we can resume after it.
            if (wasPlaying) postNotification();
        } else {
            audioManager.abandonAudioFocusRequest(focusRequest);
            if (wasPlaying) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH);
                postNotification();
            }
        }
        notifyListener();
    }

    private void releasePlayer() {
        if (player != null) {
            player.setOnCompletionListener(null);
            player.release();
            player = null;
        }
    }

    @Override
    public void onAudioFocusChange(int change) {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
                pause(false);
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                // e.g. a phone call: pause, and resume when it ends
                if (playing) {
                    pause(true);
                    resumeOnFocusGain = true;
                }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                if (player != null) player.setVolume(0.3f, 0.3f);
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                if (player != null) player.setVolume(1f, 1f);
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false;
                    play();
                }
                break;
            default:
                break;
        }
    }

    private void registerNoisy() {
        if (!noisyRegistered) {
            ContextCompat.registerReceiver(this, noisyReceiver,
                    new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            noisyRegistered = true;
        }
    }

    private void unregisterNoisy() {
        if (noisyRegistered) {
            unregisterReceiver(noisyReceiver);
            noisyRegistered = false;
        }
    }

    private void notifyListener() {
        if (listener != null) {
            listener.onPlaybackStateChanged(playing);
        }
    }

    // ---- notification (shows on the lock screen with a play/pause button) ----

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent togglePi = PendingIntent.getService(this, 1,
                new Intent(this, PlaybackService.class).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        int shownPage = page < 0 ? PageData.FIRST_PAGE : page;
        notificationShown = true;
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_book)
                .setContentTitle(PageData.title(shownPage))
                .setContentText(PageData.verses(shownPage) + " · "
                        + PageData.modeSummary(mode, rangeStart, rangeEnd, repeats))
                .setContentIntent(openPi)
                .addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play,
                        playing ? "إيقاف مؤقت" : "تشغيل", togglePi)
                .setOngoing(playing)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .build();
    }

    private boolean canPostNotifications() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void postNotification() {
        if (!canPostNotifications()) return;
        getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, buildNotification());
    }

    /** Refreshes the notification text after an automatic page change. */
    private void updateForegroundNotification() {
        postNotification();
    }
}
