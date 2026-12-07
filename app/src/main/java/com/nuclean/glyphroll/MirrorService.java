package com.nuclean.glyphroll;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

import java.nio.ByteBuffer;

/**
 * Records the screen at low resolution (after the user taps "Start" on Android's
 * popup), finds the video and turns it into 13x13 Glyph frames.
 * MainActivity picks the frames up from {@link #latestFrame} and shows them.
 */
public class MirrorService extends Service {

    private static final String TAG = "GlyphMirror";
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";
    public static final String EXTRA_W = "w";
    public static final String EXTRA_H = "h";

    /** Long side of the low-res capture. Plenty for a 13x13 matrix. */
    private static final int CAPTURE_LONG_SIDE = 640;
    /** Process at most one capture every this many ms (~14 fps). */
    private static final long MIN_GAP_MS = 70;

    /** Newest Glyph frame made from the screen, and when it was made. */
    public static volatile int[] latestFrame = null;
    public static volatile long latestAt = 0;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler bg;

    private final VideoFinder finder = new VideoFinder();
    private int[] argb = new int[0];
    private byte[] bytes = new byte[0];
    private long lastProcessed = 0;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        // Android requires the foreground notification BEFORE the recording starts
        startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        if (projection == null) {
            int code = intent.getIntExtra(EXTRA_CODE, 0);
            Intent data = intent.getParcelableExtra(EXTRA_DATA, Intent.class);
            int sw = intent.getIntExtra(EXTRA_W, 1080);
            int sh = intent.getIntExtra(EXTRA_H, 2400);
            if (data == null || !startCapture(code, data, sw, sh)) stopSelf();
        }
        return START_NOT_STICKY;
    }

    private boolean startCapture(int code, Intent data, int screenW, int screenH) {
        try {
            MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) return false;

            thread = new HandlerThread("glyph-mirror");
            thread.start();
            bg = new Handler(thread.getLooper());

            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    // User stopped it from the status bar, or Android did
                    stopSelf();
                }

                @Override
                public void onCapturedContentResize(int width, int height) {
                    finder.reset(); // screen rotated: find the video again
                }
            }, bg);

            // Small capture with the same shape as the screen
            float scale = (float) CAPTURE_LONG_SIDE / Math.max(screenW, screenH);
            int w = Math.max(2, Math.round(screenW * scale)) & ~1;
            int h = Math.max(2, Math.round(screenH * scale)) & ~1;
            int dpi = Math.max(60, Math.round(getResources().getDisplayMetrics().densityDpi * scale));

            reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(this::onImage, bg);
            display = projection.createVirtualDisplay("GlyphMirror", w, h, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, bg);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Couldn't start screen capture", e);
            return false;
        }
    }

    private void onImage(ImageReader r) {
        Image img = null;
        try {
            img = r.acquireLatestImage();
            if (img == null) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastProcessed < MIN_GAP_MS) return;
            lastProcessed = now;

            int w = img.getWidth(), h = img.getHeight();
            Image.Plane plane = img.getPlanes()[0];
            ByteBuffer buf = plane.getBuffer();
            int pixelStride = plane.getPixelStride(), rowStride = plane.getRowStride();

            int size = buf.remaining();
            if (bytes.length < size) bytes = new byte[size];
            buf.get(bytes, 0, size);
            if (argb.length != w * h) argb = new int[w * h];

            for (int y = 0; y < h; y++) {
                int row = y * rowStride, out = y * w;
                for (int x = 0; x < w; x++) {
                    int o = row + x * pixelStride; // RGBA bytes
                    if (o + 2 >= size) break;
                    argb[out + x] = 0xFF000000
                            | (bytes[o] & 0xFF) << 16
                            | (bytes[o + 1] & 0xFF) << 8
                            | (bytes[o + 2] & 0xFF);
                }
            }
            latestFrame = finder.process(argb, w, h);
            latestAt = SystemClock.uptimeMillis();
        } catch (Exception e) {
            Log.w(TAG, "Frame failed", e);
        } finally {
            if (img != null) img.close();
        }
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "mirror", "Glyph video", NotificationManager.IMPORTANCE_LOW));
        return new Notification.Builder(this, "mirror")
                .setSmallIcon(R.drawable.toy_preview)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Showing video on the Glyph")
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        latestFrame = null;
        latestAt = 0;
        try {
            if (reader != null) reader.setOnImageAvailableListener(null, null);
            if (display != null) display.release();
            if (projection != null) projection.stop();
            if (reader != null) reader.close();
        } catch (Exception e) {
            Log.w(TAG, "Cleanup failed", e);
        }
        display = null;
        projection = null;
        reader = null;
        if (thread != null) thread.quitSafely();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
