# Icon Pack For All Icons

An Android app that redraws the icon of every app on your phone in one style, and turns the result into an icon pack you can use in Samsung Theme Park, Nova, Lawnchair, Niagara, Smart Launcher and others. Everything happens on the phone.

![Style, icons, single icon and night look](docs/screens.png)

## What it does

- **Style.** A live home screen stays in view while you change packs, colors, shape, symbol and finish. Every option is shown on your own apps. Undo works for every change, and *Surprise me* makes up a readable look.
- **Icons.** Search all apps, then fix a single one: redraw it, resize it, swap its colors or use a symbol. Those changes stay when you switch style.
- **Library.** Your own icons (from an app, a symbol, letters, emoji or a photo) and saved packs, with backup and restore in one file.
- **Apply.** Builds and signs an installable pack with all your icons, and tells you when the installed pack is behind your style. Icon widgets work on every launcher, without the corner badge, and follow day, night and today's date.

Needs Android 8 or newer. The internet is used only when you tap *Check now* under Settings, Updates.

## Using it on a Samsung phone

1. In **Style**, make the look you want and tap **Build pack**. Allow the app to install apps if Android asks, then tap Install.
2. Open **Good Lock, Theme Park, Icon, Create new, Iconpack** and choose your pack.
3. After installing new apps, build again to include them.

Without Theme Park: long-press the home screen, open **Widgets**, and add **Icon widget**.

An installed pack is a set of pictures, so it keeps one look. Only icon widgets switch between day and night by themselves. Calendar icons in a pack change daily on launchers that support it; others show the usual "31".

## Building

```bash
export ANDROID_HOME=/path/to/android-sdk   # platform 35, build-tools 34 or newer
./gradlew testDebugUnitTest lintDebug assembleRelease
```

The tests drive the real app on a fake phone and save a picture of every screen to `app/build/screens`.

| Path | What is there |
| --- | --- |
| `engine/` | Reading, recoloring and drawing icons |
| `engine/apkbuilder/` | Writes and signs the icon pack APK on the phone |
| `data/` | Installed apps, library, settings, exports, update check |
| `launcher/` | Icon picker, widgets, pinned icons, launcher detection |
| `ui/theme`, `ui/components` | The "enamel" design system; use these instead of raw Material components |
| `ui/screens` | One file per screen; `StudioViewModel` holds the state |

### Signing a release

Android only updates an installed app when the new APK is signed with the **same key**. Put yours at `keystore/release.jks` and create `keystore.properties` (both are ignored by git):

```properties
storeFile=keystore/release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=iconpack_release
keyPassword=YOUR_KEY_PASSWORD
```

Raise `versionCode` and `versionName` in `app/build.gradle.kts` for every release. To sign an APK that was built without the key:

```bash
apksigner sign --ks keystore/release.jks --out IconPackForAllIcons.apk IconPackForAllIcons-unsigned.apk
```

`docs/github-release-workflow.yml` builds and publishes signed releases on GitHub once the key is stored as repository secrets.

## Fonts

Unbounded and Onest, both under the SIL Open Font License. The license texts are in `app/src/main/assets/licenses`.
