package com.luvex.player;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Локальный кэш метаданных видео и путей к WEBP-обложкам. */
class VideoCache extends SQLiteOpenHelper {
    private static final String DB_NAME = "luvex_cache.db";
    private static final int DB_VERSION = 1;
    private static VideoCache instance;

    static synchronized VideoCache get(Context c) {
        if (instance == null) instance = new VideoCache(c.getApplicationContext());
        return instance;
    }

    private VideoCache(Context c) {
        super(c, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE videos ("
                + "id INTEGER PRIMARY KEY,"
                + "filePath TEXT,"
                + "title TEXT,"
                + "lastModified INTEGER,"
                + "dateAdded INTEGER,"
                + "durationMs INTEGER,"
                + "height INTEGER,"
                + "fileSize INTEGER,"
                + "thumbnailPath TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("DROP TABLE IF EXISTS videos");
        onCreate(db);
    }

    /** Читает весь кэш (сырые поля, остальное досчитывает MainActivity). */
    synchronized List<MainActivity.VideoItem> readAll() {
        List<MainActivity.VideoItem> out = new ArrayList<MainActivity.VideoItem>();
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery(
                    "SELECT id,filePath,title,lastModified,dateAdded,durationMs,height,fileSize,thumbnailPath "
                            + "FROM videos ORDER BY dateAdded DESC", null);
            while (c.moveToNext()) {
                MainActivity.VideoItem v = new MainActivity.VideoItem();
                v.id = c.getLong(0);
                v.path = c.getString(1);
                v.title = c.getString(2);
                v.dateModifiedSec = c.getLong(3);
                v.dateAddedSec = c.getLong(4);
                v.durMs = c.getLong(5);
                v.height = c.getInt(6);
                v.sizeBytes = c.getLong(7);
                v.thumbPath = c.getString(8);
                out.add(v);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    /**
     * Сверяет кэш со свежим списком из MediaStore: новые и изменённые файлы записывает,
     * удалённые стирает вместе с обложками. У неизменённых файлов переносит thumbPath.
     */
    synchronized void sync(List<MainActivity.VideoItem> fresh) {
        Map<Long, MainActivity.VideoItem> old = new HashMap<Long, MainActivity.VideoItem>();
        for (MainActivity.VideoItem v : readAll()) old.put(v.id, v);

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Set<Long> seen = new HashSet<Long>();
            for (MainActivity.VideoItem v : fresh) {
                seen.add(v.id);
                MainActivity.VideoItem o = old.get(v.id);
                boolean same = o != null
                        && o.dateModifiedSec == v.dateModifiedSec
                        && o.sizeBytes == v.sizeBytes;
                if (same) {
                    if (o.thumbPath != null && new File(o.thumbPath).exists()) {
                        v.thumbPath = o.thumbPath;
                    } else {
                        v.thumbPath = null;
                    }
                    continue;
                }
                if (o != null) deleteFile(o.thumbPath);
                v.thumbPath = null;
                ContentValues cv = new ContentValues();
                cv.put("id", v.id);
                cv.put("filePath", v.path);
                cv.put("title", v.title);
                cv.put("lastModified", v.dateModifiedSec);
                cv.put("dateAdded", v.dateAddedSec);
                cv.put("durationMs", v.durMs);
                cv.put("height", v.height);
                cv.put("fileSize", v.sizeBytes);
                cv.putNull("thumbnailPath");
                db.insertWithOnConflict("videos", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            }
            for (Map.Entry<Long, MainActivity.VideoItem> e : old.entrySet()) {
                if (!seen.contains(e.getKey())) {
                    deleteFile(e.getValue().thumbPath);
                    db.delete("videos", "id=?", new String[]{String.valueOf(e.getKey())});
                }
            }
            db.setTransactionSuccessful();
        } catch (Exception ignored) {
        } finally {
            db.endTransaction();
        }
    }

    synchronized void setThumb(long id, String path) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("thumbnailPath", path);
            getWritableDatabase().update("videos", cv, "id=?", new String[]{String.valueOf(id)});
        } catch (Exception ignored) {
        }
    }

    private static void deleteFile(String p) {
        if (p == null) return;
        try {
            new File(p).delete();
        } catch (Exception ignored) {
        }
    }
}
