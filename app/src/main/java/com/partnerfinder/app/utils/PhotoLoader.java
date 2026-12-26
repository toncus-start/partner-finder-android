package com.partnerfinder.app.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Tiny, dependency-free avatar loader for the backend's {@code photoUrl}.
 *
 * <p>The backend stores the OpenTalk profile picture URL and the app renders
 * the image straight from it (no proxy), exactly like the web frontend does.
 * Rather than pulling in Glide/Picasso and a new annotation processor into
 * this build, this class does the two things the cards actually need:
 *
 * <ul>
 *   <li>a memory {@link LruCache} plus a small on-disk cache, so scrolling
 *       up and down never re-downloads a photo;</li>
 *   <li>request tagging: a row's photo only lands on the ImageView that asked
 *       for it, so recycled cards can never show someone else's face.</li>
 * </ul>
 *
 * <p>Every network failure is swallowed — the caller keeps its initial /
 * icon placeholder, which is the correct behaviour for a partner with no
 * photo or for an offline device. The cache is deliberately best-effort:
 * if the disk cannot be written the loader still works from memory.
 */
public final class PhotoLoader {

    private static final String CACHE_DIR = "avatars";
    private static final int FALLBACK_TARGET_PX = 96;
    private static final int MAX_DOWNLOADS = 3;

    private static volatile PhotoLoader instance;

    private final LruCache<String, Bitmap> memoryCache;
    private final File diskDir;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(MAX_DOWNLOADS);
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build();

    /** Returns the process-wide loader; safe to call from any thread. */
    public static PhotoLoader get(Context context) {
        PhotoLoader local = instance;
        if (local == null) {
            synchronized (PhotoLoader.class) {
                local = instance;
                if (local == null) {
                    local = new PhotoLoader(context.getApplicationContext());
                    instance = local;
                }
            }
        }
        return local;
    }

    private PhotoLoader(Context appContext) {
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int cacheKb = Math.max(maxKb / 16, 2048);   // ~1/16 of the heap, min 2 MB
        memoryCache = new LruCache<String, Bitmap>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
        diskDir = new File(appContext.getCacheDir(), CACHE_DIR);
    }

    /**
     * Loads {@code url} into {@code target}. The view stays hidden until the
     * bitmap is ready, so the caller's placeholder (initial or icon) shows
     * through in the meantime and no layout jump occurs.
     */
    public void load(@Nullable String url, ImageView target) {
        if (target == null) {
            return;
        }
        if (TextUtils.isEmpty(url)) {
            clear(target);
            return;
        }

        // The tag is the request token: recycled rows overwrite it, and the
        // late callback compares against it before touching the view.
        target.setTag(url);
        target.setVisibility(View.GONE);

        Bitmap cached = memoryCache.get(url);
        if (cached != null) {
            apply(target, url, cached);
            return;
        }

        int targetPx = target.getWidth() > 0 ? target.getWidth() : FALLBACK_TARGET_PX;
        executor.execute(() -> {
            Bitmap bitmap = readDisk(url, targetPx);
            if (bitmap == null) {
                bitmap = download(url, targetPx);
            }
            if (bitmap == null) {
                return;
            }
            memoryCache.put(url, bitmap);
            Bitmap ready = bitmap;
            mainHandler.post(() -> apply(target, url, ready));
        });
    }

    /**
     * Clears {@code target} and forgets any in-flight request for it, so a
     * partner without a photo never inherits the previous row's picture.
     */
    public void clear(ImageView target) {
        if (target == null) {
            return;
        }
        target.setTag(null);
        target.setImageDrawable(null);
        target.setVisibility(View.GONE);
    }

    // ─────────────────────────── internals ───────────────────────────

    private void apply(ImageView target, String url, Bitmap bitmap) {
        if (target == null || !url.equals(target.getTag())) {
            return;                       // row was recycled while loading
        }
        target.setImageBitmap(bitmap);
        target.setVisibility(View.VISIBLE);
    }

    @Nullable
    private Bitmap readDisk(String url, int targetPx) {
        File file = diskFile(url);
        if (file == null || !file.isFile() || file.length() == 0L) {
            return null;
        }
        return decode(file, targetPx);
    }

    @Nullable
    private Bitmap download(String url, int targetPx) {
        Request request;
        try {
            request = new Request.Builder()
                    .url(url)
                    .header("Accept", "image/*")
                    .build();
        } catch (IllegalArgumentException badUrl) {
            return null;
        }

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                return null;
            }
            ResponseBody body = response.body();
            if (body == null) {
                return null;
            }
            byte[] bytes = body.bytes();
            if (bytes.length == 0) {
                return null;
            }
            writeDisk(url, bytes);
            return decode(bytes, targetPx);
        } catch (IOException | OutOfMemoryError e) {
            return null;                  // offline / bad image → placeholder stays
        }
    }

    private void writeDisk(String url, byte[] bytes) {
        File file = diskFile(url);
        if (file == null) {
            return;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            return;
        }
        File temp = new File(file.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(temp)) {
            out.write(bytes);
            out.flush();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return;
        }
        if (!temp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    @Nullable
    private Bitmap decode(File file, int targetPx) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetPx);
        try {
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    @Nullable
    private Bitmap decode(byte[] bytes, int targetPx) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetPx);
        try {
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    /** Largest power of two that keeps the decode near (not below) 2× target. */
    private static int sampleSize(int width, int height, int targetPx) {
        int shortest = Math.min(width, height);
        int sample = 1;
        while (shortest / (sample * 2) >= targetPx) {
            sample *= 2;
        }
        return sample;
    }

    @Nullable
    private File diskFile(String url) {
        if (diskDir == null) {
            return null;
        }
        return new File(diskDir, sha1(url) + ".img");
    }

    private static String sha1(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(value.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            // Extremely unlikely; degrade to a stable-enough name.
            return Integer.toHexString(value.hashCode());
        }
    }

    /** Test/debug helper: drops every cached photo (memory + disk). */
    public void evictAll() {
        memoryCache.evictAll();
        File[] files = diskDir == null ? null : diskDir.listFiles();
        if (files != null) {
            for (File file : files) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }
}
