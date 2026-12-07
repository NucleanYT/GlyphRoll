package com.nuclean.glyphroll;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.nothing.ketchum.Glyph;
import com.nothing.ketchum.GlyphMatrixManager;

/**
 * Open the app -> Android asks once to allow screen recording -> the video
 * plays full screen AND live on the back Glyph Matrix, upright or sideways.
 * (Screen recording is how the app "sees" the video to copy it to the Glyph.)
 * If recording isn't allowed, the matrix scrolls text instead.
 */
public class MainActivity extends Activity {

    private static final String TAG = "GlyphRoll";
    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private static final String VIDEO_URL = "https://www.youtube.com/watch?v=" + VIDEO_ID;
    private static final int REQ_MIRROR = 42;

    /** How fast the matrix updates (ms per frame, 70 = ~14 fps). */
    private static final long FRAME_MS = 70;
    /** Stop the matrix after the song is over (3:33) so it doesn't drain battery. */
    private static final long MATRIX_MAX_MS = 240_000;
    /** Keep showing the video through dark moments up to this long before showing text. */
    private static final long DARK_GRACE_MS = 2500;
    /** If the video hasn't started this long after the app is in front, use the YouTube app. */
    private static final long PLAY_TIMEOUT_MS = 12_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MatrixArt.Animator animator =
            new MatrixArt.Animator("YOU GOT RICKROLLED!  NEVER GONNA GIVE YOU UP", true);

    private WebView webView;
    private GlyphMatrixManager glyph;
    private boolean glyphReady = false;
    private boolean matrixRunning = false;
    private boolean handedToYouTube = false;
    private boolean videoStarted = false;
    private int tick = 0;
    private long matrixStartedAt = 0;
    private long lastVideoOnGlyphAt = 0;

    private final Runnable matrixStep = new Runnable() {
        @Override
        public void run() {
            if (!matrixRunning) return;
            if (System.currentTimeMillis() - matrixStartedAt > MATRIX_MAX_MS) {
                stopMatrix();
                return;
            }
            long now = SystemClock.uptimeMillis();
            int[] video = MirrorService.latestFrame;
            boolean fresh = video != null && now - MirrorService.latestAt < 500;
            if (fresh && !MatrixArt.isBlank(video)) lastVideoOnGlyphAt = now;

            if (fresh && now - lastVideoOnGlyphAt < DARK_GRACE_MS) {
                showFrame(video);                  // the video on the Glyph
            } else {
                showFrame(animator.frame(tick));   // flash + scrolling text
                tick++;
            }
            handler.postDelayed(this, FRAME_MS);
        }
    };

    private final Runnable playTimeout = () -> {
        if (!videoStarted) openInYouTube();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Big "gotcha" text that fades out once the video starts
        TextView gotcha = new TextView(this);
        gotcha.setText("YOU JUST GOT\nRICKROLLED");
        gotcha.setTextColor(Color.WHITE);
        gotcha.setTextSize(34);
        gotcha.setLetterSpacing(0.12f);
        gotcha.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        gotcha.setGravity(Gravity.CENTER);
        gotcha.setBackgroundColor(Color.BLACK);
        root.addView(gotcha, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        handler.postDelayed(() -> gotcha.animate().alpha(0f).setDuration(600)
                .withEndAction(() -> gotcha.setVisibility(View.GONE)), 1800);

        setContentView(root);
        hideSystemBars();

        setUpPlayer();
        startMatrix();
        askToMirror();
    }

    // ------------------------------------------------------------ video

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void setUpPlayer() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false); // autoplay with sound
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new Bridge(), "GlyphRoll");

        String html = "<!DOCTYPE html><html><head>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}"
                + "#p{position:fixed;inset:0;width:100%;height:100%;border:0}</style></head><body>"
                + "<iframe id='p' allow='autoplay; encrypted-media'"
                + " referrerpolicy='strict-origin-when-cross-origin'"
                + " src='https://www.youtube.com/embed/" + VIDEO_ID
                + "?enablejsapi=1&autoplay=1&playsinline=1&controls=0&rel=0&fs=0"
                + "&origin=https%3A%2F%2Fcom.nuclean.glyphroll'></iframe>"
                + "<script>"
                + "var tag=document.createElement('script');"
                + "tag.src='https://www.youtube.com/iframe_api';"
                + "tag.onerror=function(){GlyphRoll.fallback();};"
                + "document.head.appendChild(tag);"
                + "function onYouTubeIframeAPIReady(){"
                + " new YT.Player('p',{events:{"
                + "  onReady:function(e){e.target.unMute();e.target.setVolume(100);e.target.playVideo();},"
                + "  onStateChange:function(e){if(e.data==1)GlyphRoll.started();},"
                + "  onError:function(){GlyphRoll.fallback();}"
                + " }});"
                + "}"
                + "</script></body></html>";

        // An https base URL makes the WebView send a proper origin/referrer,
        // which YouTube now requires (otherwise: "Error 153").
        webView.loadDataWithBaseURL("https://com.nuclean.glyphroll/", html,
                "text/html", "utf-8", null);
    }

    /** Called from the web page. */
    private class Bridge {
        @JavascriptInterface
        public void fallback() {
            handler.post(MainActivity.this::openInYouTube);
        }

        @JavascriptInterface
        public void started() {
            handler.post(() -> videoStarted = true);
        }
    }

    private void openInYouTube() {
        if (handedToYouTube || isFinishing()) return;
        handedToYouTube = true;
        webView.loadUrl("about:blank");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(VIDEO_URL)));
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "No app can open YouTube links", e);
        }
    }

    // ------------------------------------------------- screen recording

    /** Shows Android's "Start recording?" popup (whole screen only). */
    private void askToMirror() {
        try {
            MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
            Intent ask = mpm.createScreenCaptureIntent(
                    MediaProjectionConfig.createConfigForDefaultDisplay());
            startActivityForResult(ask, REQ_MIRROR);
        } catch (Exception e) {
            Log.w(TAG, "Screen recording not available", e);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_MIRROR) return;
        if (resultCode != RESULT_OK || data == null) {
            Log.i(TAG, "Screen recording declined: the Glyph shows text");
            return;
        }
        Rect screen = getWindowManager().getMaximumWindowMetrics().getBounds();
        Intent start = new Intent(this, MirrorService.class)
                .putExtra(MirrorService.EXTRA_CODE, resultCode)
                .putExtra(MirrorService.EXTRA_DATA, data)
                .putExtra(MirrorService.EXTRA_W, screen.width())
                .putExtra(MirrorService.EXTRA_H, screen.height());
        try {
            startForegroundService(start);
        } catch (Exception e) {
            Log.w(TAG, "Couldn't start the mirror", e);
        }
    }

    // ----------------------------------------------------------- matrix

    private void startMatrix() {
        try {
            glyph = GlyphMatrixManager.getInstance(getApplicationContext());
            glyph.init(new GlyphMatrixManager.Callback() {
                @Override
                public void onServiceConnected(ComponentName name) {
                    try {
                        glyph.register(Glyph.DEVICE_25111p); // Phone (4a) Pro
                        glyphReady = true;
                    } catch (Exception e) {
                        Log.w(TAG, "Glyph register failed", e);
                    }
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    glyphReady = false;
                }
            });
        } catch (Exception e) {
            // Not a Nothing phone, or Glyph service missing: the video still plays
            Log.w(TAG, "Glyph Matrix not available", e);
            glyph = null;
        }
        startMatrixLoop();
    }

    private void startMatrixLoop() {
        if (matrixRunning) return;
        matrixRunning = true;
        matrixStartedAt = System.currentTimeMillis();
        handler.post(matrixStep);
    }

    private void showFrame(int[] frame) {
        if (!glyphReady || glyph == null) return;
        try {
            glyph.setAppMatrixFrame(frame);
        } catch (Exception e) {
            Log.w(TAG, "Couldn't draw on the Glyph Matrix", e);
        }
    }

    private void stopMatrix() {
        matrixRunning = false;
        handler.removeCallbacks(matrixStep);
        stopService(new Intent(this, MirrorService.class)); // stop screen recording
        if (glyph != null) {
            try {
                glyph.closeAppMatrix();
            } catch (Exception e) {
                Log.w(TAG, "closeAppMatrix failed", e);
            }
        }
    }

    // -------------------------------------------------------- lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        // Only count down while the app is actually in front (not behind the popup)
        handler.removeCallbacks(playTimeout);
        if (!videoStarted && !handedToYouTube) handler.postDelayed(playTimeout, PLAY_TIMEOUT_MS);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(playTimeout);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Leaving the app stops the prank — unless we just handed the video to
        // the YouTube app, then the Glyph keeps mirroring it until the song ends.
        if (!handedToYouTube && !isChangingConfigurations()) {
            webView.onPause();
            stopMatrix();
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (!handedToYouTube) {
            webView.onResume();
            startMatrixLoop();
        }
    }

    @Override
    protected void onDestroy() {
        stopMatrix();
        if (glyph != null) {
            try {
                glyph.unInit();
            } catch (Exception e) {
                Log.w(TAG, "unInit failed", e);
            }
            glyph = null;
        }
        handler.removeCallbacksAndMessages(null);
        webView.destroy();
        super.onDestroy();
    }

    private void hideSystemBars() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) {
            c.hide(WindowInsets.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }
}
