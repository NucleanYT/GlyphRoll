package com.nuclean.glyphroll;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.util.Log;

import com.nothing.ketchum.Glyph;
import com.nothing.ketchum.GlyphMatrixManager;
import com.nothing.ketchum.GlyphToy;

/**
 * The Glyph Toy. On Phone (4a) Pro, toys run as Always-on toys:
 * flip the phone face down and the back scrolls "NEVER GONNA GIVE YOU UP"
 * with a comet circling the edge.
 */
public class RickToyService extends Service {

    private static final String TAG = "RickToy";
    private static final long FRAME_MS = 110;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MatrixArt.Animator animator =
            new MatrixArt.Animator("NEVER GONNA GIVE YOU UP", false);

    private GlyphMatrixManager glyph;
    private boolean ready = false;
    private boolean running = false;
    private int tick = 0;

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            draw();
            tick++;
            handler.postDelayed(this, FRAME_MS);
        }
    };

    /** Receives events from the Glyph system (e.g. the once-a-minute AOD tick). */
    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            if (msg.what == GlyphToy.MSG_GLYPH_TOY) {
                Bundle data = msg.getData();
                String event = data == null ? null : data.getString(GlyphToy.MSG_GLYPH_TOY_DATA);
                if (GlyphToy.EVENT_AOD.equals(event)) {
                    // Make sure we're still animating (and redraw right away)
                    draw();
                    startLoop();
                }
            } else {
                super.handleMessage(msg);
            }
        }
    });

    @Override
    public IBinder onBind(Intent intent) {
        connect();
        return messenger.getBinder();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopLoop();
        if (glyph != null) {
            try {
                glyph.turnOff();
            } catch (Exception e) {
                Log.w(TAG, "turnOff failed", e);
            }
            try {
                glyph.unInit();
            } catch (Exception e) {
                Log.w(TAG, "unInit failed", e);
            }
            glyph = null;
        }
        ready = false;
        return false;
    }

    private void connect() {
        try {
            glyph = GlyphMatrixManager.getInstance(getApplicationContext());
            glyph.init(new GlyphMatrixManager.Callback() {
                @Override
                public void onServiceConnected(ComponentName name) {
                    try {
                        glyph.register(Glyph.DEVICE_25111p); // Phone (4a) Pro
                        ready = true;
                        tick = 0;
                        startLoop();
                    } catch (Exception e) {
                        Log.w(TAG, "Glyph register failed", e);
                    }
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    ready = false;
                    stopLoop();
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "Glyph Matrix not available", e);
        }
    }

    private void draw() {
        if (!ready || glyph == null) return;
        try {
            glyph.setMatrixFrame(animator.frame(tick));
        } catch (Exception e) {
            Log.w(TAG, "Couldn't draw frame", e);
        }
    }

    private void startLoop() {
        if (running) return;
        running = true;
        handler.post(step);
    }

    private void stopLoop() {
        running = false;
        handler.removeCallbacks(step);
    }
}
