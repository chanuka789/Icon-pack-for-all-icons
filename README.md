# Icon Pack For All Icons

Native Android app (Kotlin + Jetpack Compose + Material 3 Dynamic Color) that automatically generates cohesive icon packs from every installed app's real icon and works across **Samsung Galaxy S25 Ultra (One UI 7 + Theme Park + Samsung Default Launcher)**, Pixel Launcher, Nova, Lawnchair, Niagara, Smart Launcher, and more.

## Highlights

- **Universal "All Icons" Auto-Generation Engine**
  - **5 Auto Color Modes:** Auto App Dominant Color, Google 4-Color (Sweep / Ring / Tonal), Material You (Wallpaper Dynamic), Custom Solid/Gradient, and Dark OLED Glow.
  - **Smart Legacy Background Stripping & Optical Size Normalization:** Fixes older, banking, and game icons so they never look like square stickers inside circles.
  - **Auto Contrast Guardian:** Enforces WCAG readability automatically so no icon ever blends into its background.
  - **1-Tap Per-App Fix Overrides:** Override any individual app (`Original Color`, `Edge Outline`, `Monochrome`, `Monogram`, `Invert Contrast`, `Live Calendar`) and keep those tweaks across global theme changes.
  - **5 Shapes & 4 Surface Finishes:** Squircle, Circle, Rounded Square, Teardrop, Hexagon × Flat, Frosted Glass, Soft 3D Embossed, Outline Ring.
  - **Auto Day/Night Switching & Live Dynamic Calendar Icons** + matching **Folders & System Utility Icons**.
- **Built for Samsung Galaxy S25 Ultra (One UI 7 / Android 15)**
  - Includes raster `256×256` PNG `iconback`, `iconmask`, `iconupon`, `ic_calendar_1..31`, and Samsung One UI 7 core app mappings in both `assets/appfilter.xml` and `res/xml/appfilter.xml` for full **Good Lock → Theme Park** support.
  - Works directly on **Samsung One UI Home (Default Launcher)** via **1×1 Badge-Free Home Screen Widgets**, **Pinned Shortcuts**, and **Batch PNG/ZIP Export**.
- **Seamless In-Place App Updates**
  - Built-in **Check for Updates** card in the **Apply** tab checks GitHub Releases (`chanuka789/Icon-pack-for-all-icons`) so new versions signed with the same release key install directly over previous versions without losing saved icons, presets, or widgets.

## How to Use on Samsung Galaxy S25 Ultra

1. **Full Icon Pack in Samsung Theme Park:**
   - Open **Icon Pack For All Icons** → **Apply** tab → tap **Open Samsung Theme Park** (or open *Good Lock → Theme Park*).
   - Go to **Icon → Create New → Iconpack → Icon Pack For All Icons → Save → Apply**.
   - To customize individual apps inside Theme Park with live-generated Google/OLED/Custom icons, export PNGs (or use Theme Park's *Change Icons* picker).
2. **Direct on Samsung Default Launcher (No Theme Park Needed):**
   - **1×1 Badge-Free Widgets:** Long-press Home Screen → *Widgets* → **Icon Pack For All Icons** → *Themed App Icon (1×1)*. Automatically updates whenever you change pack themes, toggle Dark Mode, or pass midnight (Live Calendar).
   - **Pinned Shortcuts:** Tap any app in **Studio** → **Pin Icon**.

## Building & Signing Future Updates

To ensure every future APK updates cleanly in-place on Android without uninstalling, always sign release builds with the **same keystore** and increment `versionCode` + `versionName` in `app/build.gradle.kts`.

1. Place your keystore at `keystore/release.jks` and create `keystore.properties` (both are gitignored):
   ```properties
   storeFile=keystore/release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=iconpack_release
   keyPassword=YOUR_KEY_PASSWORD
   ```
2. Build & test:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
3. For automated GitHub Releases on tag push (`v1.0.1`, etc.), add `KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` under **Settings → Secrets and variables → Actions**.
