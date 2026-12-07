# GlyphRoll 🎵

A rickroll prank app + Glyph Toy for the **Nothing Phone (4a) Pro** (13×13 Glyph Matrix).

## What it does

**Open the app** (shows up as "Glyph Boost"):
1. The screen says **YOU JUST GOT RICKROLLED**, the back Glyph Matrix blinks.
2. Android shows a **"Start recording or casting?"** popup — tap **Start**.
   (Android always asks this before any app can see the screen; it can't be skipped.)
3. *Never Gonna Give You Up* plays full screen with sound, upright or sideways.
4. **The video plays live on the back Glyph Matrix**: the app records the screen at low
   resolution, finds the video, and shrinks the middle of it to 13×13 (~14 fps).
5. If the in-app player can't play, the video opens in the YouTube app — and still shows on the Glyph.

If the popup is cancelled, the Glyph scrolls `YOU GOT RICKROLLED! NEVER GONNA GIVE YOU UP` instead.

**Glyph Toy "Rickroll"**: (the screen is off when face down, so there's no video to copy) scrolls `NEVER GONNA GIVE YOU UP` on the back when the phone is face down.

## Build it (GitHub Actions — easiest)

1. Make a new GitHub repo and upload everything in this folder (keep the `.github` folder!).
2. Go to the **Actions** tab → **Build APK** → it runs on every push (or press **Run workflow**).
3. When it's green, open the run → download **GlyphRoll-apk** → unzip → install `app-debug.apk` on the phone.

The workflow downloads Nothing's Glyph Matrix SDK by itself.

## Build it (Android Studio)

1. Download `glyph-matrix-sdk-2.0.aar` from
   https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit
2. Put it in `app/libs/`.
3. Open the folder in Android Studio → Run.

## Turn on the Glyph Toy

Phone (4a) Pro has no Glyph Button, so toys run as **Always-on** toys:

Settings → Glyph Interface → Flip to Glyph → Always-on Glyph Toy → pick **Rickroll**

Then flip the phone face down.

## Tweaks

| Want to… | Change this |
|---|---|
| Rename the app (better disguise) | `app_name` in `app/src/main/res/values/strings.xml` |
| Change the scrolling text | `new MatrixArt.Animator("...")` in `MainActivity.java` / `RickToyService.java` (A–Z, `! ? .` and space) |
| Brighter / dimmer matrix | `FULL` in `MatrixArt.java` (default 2047) |
| Faster / slower scroll | `FRAME_MS` in `MainActivity.java` / `RickToyService.java` |

Test the animation on a PC: `javac -d out app/src/main/java/com/nuclean/glyphroll/MatrixArt.java && java -cp out com.nuclean.glyphroll.MatrixArt`
