package com.nuclean.glyphroll;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.PixelCopy;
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
 * Open the app -> the back Glyph Matrix flashes, then the video plays full screen
 * AND live on the Glyph Matrix (the middle of the video, shrunk to 13x13).
 * If the video can't be mirrored, the matrix scrolls text instead.
 */
public class MainActivity extends Activity {

    private static final String TAG = "GlyphRoll";
    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private static final String VIDEO_URL = "https://www.youtube.com/watch?v=" + VIDEO_ID;

    /** How fast the matrix updates (ms per frame, 80 = 12.5 fps). */
    private static final long FRAME_MS = 80;
    /** Stop the matrix after the song is over (3:33) so it doesn't drain battery. */
    private static final long MATRIX_MAX_MS = 240_000;
    /** Size of each screen grab before it's shrunk to 13x13 (3x3 pixels per LED). */
    private static final int GRAB = 39;
    /** If the grabs stay black this long, video mirroring isn't working: show text instead. */
    private static final int MAX_BLANK_GRABS = 75; // ~6 s

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MatrixArt.Animator animator =
            new MatrixArt.Animator("YOU GOT RICKROLLED!  NEVER GONNA GIVE YOU UP", true);

    private WebView webView;
    private GlyphMatrixManager glyph;
    private boolean glyphReady = false;
    private boolean matrixRunning = false;
    private boolean handedToYouTube = false;
    private int tick = 0;
    private long matrixStartedAt = 0;

    // Video mirroring: grab the video from our own screen and show it on the matrix
    private boolean videoPlaying = false;
    private boolean mirrorBroken = false;
    private boolean grabInFlight = false;
    private int blankGrabs = 0;
    private final Bitmap grabBitmap = Bitmap.createBitmap(GRAB, GRAB, Bitmap.Config.ARGB_8888);
    private final int[] grabPixels = new int[GRAB * GRAB];

    private final Runnable matrixStep = new Runnable() {
        @Override
        public void run() {
            if (!matrixRunning) return;
            if (System.currentTimeMillis() - matrixStartedAt > MATRIX_MAX_MS) {
                stopMatrix();
                return;
            }
            if (videoPlaying && !mirrorBroken && !handedToYouTube) {
                grabVideoFrame();          // the video itself on the Glyph
            } else {
                showFrame(animator.frame(tick)); // flash + scrolling text
                tick++;
            }
            handler.postDelayed(this, FRAME_MS);
        }
    };

    private void showFrame(int[] frame) {
        if (!glyphReady || glyph == null) return;
        try {
            glyph.setAppMatrixFrame(frame);
        } catch (Exception e) {
            Log.w(TAG, "Couldn't draw on the Glyph Matrix", e);
        }
    }

    /** Copies the middle square of the playing video off the screen, shrinks it to 13x13. */
    private void grabVideoFrame() {
        if (grabInFlight || webView.getWidth() == 0) return;

        // Where the 16:9 video sits inside the player (it's letterboxed to fit)
        int[] loc = new int[2];
        webView.getLocationInWindow(loc);
        int vw = webView.getWidth(), vh = webView.getHeight();
        int videoW, videoH;
        if (vw * 9 >= vh * 16) { videoH = vh; videoW = vh * 16 / 9; }
        else { videoW = vw; videoH = vw * 9 / 16; }
        int side = Math.min(videoW, videoH); // square from the centre of the video
        int left = loc[0] + (vw - side) / 2;
        int top = loc[1] + (vh - side) / 2;
        Rect src = new Rect(left, top, left + side, top + side);

        grabInFlight = true;
        try {
            PixelCopy.request(getWindow(), src, grabBitmap, result -> {
                grabInFlight = false;
                if (result != PixelCopy.SUCCESS || !videoPlaying) return;
                grabBitmap.getPixels(grabPixels, 0, GRAB, 0, 0, GRAB, GRAB);
                int[] frame = MatrixArt.fromImage(grabPixels, GRAB, GRAB);
                if (MatrixArt.isBlank(frame)) {
                    if (++blankGrabs > MAX_BLANK_GRABS) {
                        Log.w(TAG, "Screen grabs are black, falling back to text");
                        mirrorBroken = true;
                    }
                } else {
                    blankGrabs = 0;
                }
                showFrame(frame);
            }, handler);
        } catch (Exception e) {
            grabInFlight = false;
            Log.w(TAG, "PixelCopy failed, falling back to text", e);
            mirrorBroken = true;
        }
    }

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
                + "var playing=false;"
                + "var tag=document.createElement('script');"
                + "tag.src='https://www.youtube.com/iframe_api';"
                + "tag.onerror=function(){GlyphRoll.fallback();};"
                + "document.head.appendChild(tag);"
                + "function onYouTubeIframeAPIReady(){"
                + " new YT.Player('p',{events:{"
                + "  onReady:function(e){e.target.unMute();e.target.setVolume(100);e.target.playVideo();},"
                + "  onStateChange:function(e){"
                + "   if(e.data==1){playing=true;GlyphRoll.playing(true);}"
                + "   else if(e.data==0||e.data==2){GlyphRoll.playing(false);}},"
                + "  onError:function(){GlyphRoll.fallback();}"
                + " }});"
                + "}"
                // If nothing is playing after 10 s, open the YouTube app instead
                + "setTimeout(function(){if(!playing)GlyphRoll.fallback();},10000);"
                + "</script></body></html>";

        // An https base URL makes the WebView send a proper origin/referrer,
        // which YouTube now requires (otherwise: "Error 153").
        webView.loadDataWithBaseURL("https://com.nuclean.glyphroll/", html,
                "text/html", "utf-8", null);
    }

    /** Called from the web page if the in-app player can't play. */
    private class Bridge {
        @JavascriptInterface
        public void fallback() {
            handler.post(MainActivity.this::openInYouTube);
        }

        /** Video started (true) or paused/ended (false). */
        @JavascriptInterface
        public void playing(boolean isPlaying) {
            handler.post(() -> {
                videoPlaying = isPlaying;
                blankGrabs = 0;
            });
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
        matrixRunning = true;
        matrixStartedAt = System.currentTimeMillis();
        tick = 0;
        handler.post(matrixStep);
    }

    private void stopMatrix() {
        matrixRunning = false;
        handler.removeCallbacks(matrixStep);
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
    protected void onStop() {
        super.onStop();
        // Leaving the app stops the prank — unless we just handed the video to
        // the YouTube app, then the matrix keeps going until the song ends.
        if (!handedToYouTube) {
            webView.onPause();
            stopMatrix();
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (!handedToYouTube) {
            webView.onResume();
            if (!matrixRunning) startMatrixLoopOnly();
        }
    }

    /** Restart the animation without re-binding to the Glyph service. */
    private void startMatrixLoopOnly() {
        matrixRunning = true;
        matrixStartedAt = System.currentTimeMillis();
        handler.post(matrixStep);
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
