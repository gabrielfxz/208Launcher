package br.gabriel.p208launcher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.List;

/**
 * Escuta as sessões de mídia do sistema (qualquer player: Spotify, Deezer,
 * YouTube Music, rádio, Bluetooth...) e expõe o que está tocando pra home.
 * Precisa do acesso a notificações concedido pelo usuário nas configurações
 * do Android — é o requisito do MediaSessionManager pra apps de terceiros.
 */
public class MediaListenerService extends NotificationListenerService {

    public static volatile String title = null;
    public static volatile String artist = null;
    public static volatile String appName = null;
    public static volatile String packageName = null;
    public static volatile boolean playing = false;
    public static volatile long durationMs = 0;
    public static volatile long positionMs = 0;
    public static volatile long positionUpdatedMs = 0;
    public static volatile Bitmap art = null;
    public static volatile boolean listenerConnected = false;

    private static volatile MediaController activeController = null;
    private MediaSessionManager sessionManager;
    private MediaSessionManager.OnActiveSessionsChangedListener sessionsListener;
    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { refresh(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { refresh(); }
        @Override public void onSessionDestroyed() { refresh(); }
    };

    @Override public void onListenerConnected() {
        listenerConnected = true;
        sessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (sessionManager == null) return;
        sessionsListener = new MediaSessionManager.OnActiveSessionsChangedListener() {
            @Override public void onActiveSessionsChanged(List<MediaController> controllers) {
                refresh();
            }
        };
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener,
                    new ComponentName(this, MediaListenerService.class));
        } catch (Exception ignored) { }
        refresh();
    }

    @Override public void onListenerDisconnected() {
        listenerConnected = false;
        if (sessionManager != null && sessionsListener != null) {
            try { sessionManager.removeOnActiveSessionsChangedListener(sessionsListener); }
            catch (Exception ignored) { }
        }
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) { refresh(); }
    @Override public void onNotificationRemoved(StatusBarNotification sbn) { refresh(); }

    private void refresh() {
        if (sessionManager == null) return;
        List<MediaController> controllers;
        try {
            controllers = sessionManager.getActiveSessions(
                    new ComponentName(this, MediaListenerService.class));
        } catch (Exception e) {
            return;
        }
        MediaController chosen = null;
        for (MediaController c : controllers) {
            PlaybackState state = c.getPlaybackState();
            if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                chosen = c;
                break;
            }
            if (chosen == null && c.getMetadata() != null) chosen = c;
        }
        if (activeController != null && activeController != chosen) {
            try { activeController.unregisterCallback(controllerCallback); } catch (Exception ignored) { }
        }
        activeController = chosen;
        if (chosen == null) {
            title = null; artist = null; appName = null; packageName = null;
            playing = false; art = null; durationMs = 0; positionMs = 0; positionUpdatedMs = 0;
            return;
        }
        try { chosen.registerCallback(controllerCallback); } catch (Exception ignored) { }
        MediaMetadata meta = chosen.getMetadata();
        PlaybackState state = chosen.getPlaybackState();
        playing = state != null && state.getState() == PlaybackState.STATE_PLAYING;
        positionMs = state != null ? Math.max(0, state.getPosition()) : 0;
        positionUpdatedMs = android.os.SystemClock.elapsedRealtime();
        durationMs = meta != null ? Math.max(0, meta.getLong(MediaMetadata.METADATA_KEY_DURATION)) : 0;
        packageName = chosen.getPackageName();
        try {
            appName = getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(packageName, 0)).toString();
        } catch (Exception e) {
            appName = packageName;
        }
        if (meta != null) {
            title = firstNonEmpty(meta.getString(MediaMetadata.METADATA_KEY_TITLE),
                    meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
            artist = firstNonEmpty(meta.getString(MediaMetadata.METADATA_KEY_ARTIST),
                    meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                    meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
            Bitmap bitmap = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (bitmap == null) bitmap = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            art = bitmap;
        } else {
            title = null; artist = null; art = null;
        }
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && v.trim().length() > 0) return v.trim();
        }
        return null;
    }

    /** Fração 0..1 do progresso da faixa atual, ou -1 se duração desconhecida. */
    public static float progress() {
        long dur = durationMs;
        if (dur <= 0) return -1f;
        long pos = positionMs;
        if (playing && positionUpdatedMs > 0) {
            pos += Math.max(0, android.os.SystemClock.elapsedRealtime() - positionUpdatedMs);
        }
        return Math.max(0f, Math.min(1f, pos / (float) dur));
    }

    /** Controles de transporte direto na sessão ativa; false se não houver. */
    public static boolean transport(int keyCode) {
        MediaController controller = activeController;
        if (controller == null) return false;
        try {
            MediaController.TransportControls controls = controller.getTransportControls();
            if (keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                if (playing) controls.pause(); else controls.play();
            } else if (keyCode == android.view.KeyEvent.KEYCODE_MEDIA_NEXT) {
                controls.skipToNext();
            } else if (keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                controls.skipToPrevious();
            } else {
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
