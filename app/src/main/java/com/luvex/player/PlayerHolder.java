package com.luvex.player;

import android.os.ParcelFileDescriptor;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.MediaPlayer;

import java.util.ArrayList;

/** Общий плеер приложения: переживает закрытие экрана плеера, чтобы мини-плеер был «живым». */
final class PlayerHolder {
    static LibVLC libVLC;
    static MediaPlayer mp;
    static ParcelFileDescriptor pfd;
    static String uri, title;
    static ArrayList<String> plUris, plTitles;
    static int plIndex = -1;
    static int boost = 100;
    static boolean ended = false;
    /** true, пока плеером владеет PlayerActivity. */
    static boolean activityOwns = false;

    static final MediaPlayer.EventListener idleListener = new MediaPlayer.EventListener() {
        @Override public void onEvent(MediaPlayer.Event e) {
            if (e.type == MediaPlayer.Event.EndReached) ended = true;
        }
    };

    /** LibVLC создаётся один раз на процесс: повторное создание даёт заметную задержку при входе в видео. */
    static LibVLC lib(android.content.Context ctx) {
        if (libVLC == null) {
            ArrayList<String> options = new ArrayList<String>();
            options.add("--network-caching=1500");
            libVLC = new LibVLC(ctx.getApplicationContext(), options);
        }
        return libVLC;
    }

    static boolean alive() {
        return mp != null && uri != null;
    }

    static void release() {
        MediaPlayer m = mp;
        ParcelFileDescriptor p = pfd;
        mp = null; pfd = null; uri = null; title = null;
        plUris = null; plTitles = null; plIndex = -1; boost = 100; ended = false; activityOwns = false;
        if (m != null) {
            try { m.setEventListener(null); m.stop(); m.detachViews(); m.release(); } catch (Throwable ignored) { }
        }
        if (p != null) {
            try { p.close(); } catch (Throwable ignored) { }
        }
    }
}
