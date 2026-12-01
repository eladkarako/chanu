# `Chanu`

#### `com.karako.chanu`

<img width="48" src="resources/icon.png" />


<br/>
<hr/>
<br/>

## 👇  download (direct URLs - latest release)

- [![](resources/android.png)![](resources/arm64.png)app-arm64-v8a-release.apk](https://github.com/eladkarako/chanu/releases/latest/download/app-arm64-v8a-release.apk) - about ~16MB (new devices)
- [![](resources/android.png)![](resources/arm7.png)app-armeabi-v7a-release.apk](https://github.com/eladkarako/chanu/releases/latest/download/app-armeabi-v7a-release.apk) - about ~12MB (old devices)
- [![](resources/android.png)![](resources/32.png)app-x86-release.apk](https://github.com/eladkarako/chanu/releases/latest/download/app-x86-release.apk) - about ~17MB (32bit emulator)
- [![](resources/android.png)![](resources/64.png)app-x86_64-release.apk](https://github.com/eladkarako/chanu/releases/latest/download/app-x86_64-release.apk) - about ~17MB (64bit emulator)
- [![](resources/android.png)![](resources/all.png)app-universal-release.apk](https://github.com/eladkarako/chanu/releases/latest/download/app-universal-release.apk) - about ~60MB (everything in one APK, best if you need to install on multiple platforms, otherwise choose the first one `app-arm64-v8a-release.apk`)

- [![](resources/txt.png)output-metadata.json](https://github.com/eladkarako/chanu/releases/latest/download/output-metadata.json) - release information.
- [![](resources/txt.png)changelog.txt](https://github.com/eladkarako/chanu/releases/latest/download/changelog.txt) - latest list of changes.
- [![](resources/txt.png)version.txt](https://github.com/eladkarako/chanu/releases/latest/download/version.txt) - latest version.


<br/>
<br/>
<br/>
<hr/>

A modernized rebuild of **Chanu**, the Holo-era 4chan browser  
originally created by `grzegorznittner` https://github.com/grzegorznittner/chanu.  
The goal is to keep the original look and feel  
while moving the project to a current Android toolchain,  
a QUIC-capable network stack, and a Glide-backed gallery.

<hr/>

## Features

- Holo ActionBar, drawer, preference screens and board/thread layouts preserved.
- API and image traffic through a single `ChanHttpClient`:
  - OkHttp for posting, multipart uploads, image downloads and fallback.
  - Bundled Cronet with optional QUIC for API `GET` requests.
  - Brotli compression on both transports: Cronet negotiates it directly, and
    OkHttp is wrapped with `okhttp-brotli`, so API responses, HTML scraping and
    image downloads request `Accept-Encoding: br, gzip` and shrink on HTTP/1.1,
    HTTP/2 and HTTP/3 over QUIC.
  - Selectable engine, QUIC, HTTP/2 and Brotli toggles under
    **Settings → Network**. All three default to on.
- Disk-backed API cache that serves unchanged responses for **5 minutes** and then
  revalidates with `If-None-Match` / `If-Modified-Since`, falling back to the cached body
  when the network is unavailable.
- **Popular Threads**, **Latest** and **Latest Images** built from the public
  `/{board}/catalog.json` API of a small set of active boards, ranked by recent activity
  and cached in the same virtual board buffers as every other board.
- Glide gallery with memory/disk caching, thumbnail and full-size modes, offline album
  views and configurable cache sizes.
- Current 4chan JSON API (boards, catalog, threads, posting, reporting, deletion).
- No ads, analytics or third-party tracking SDKs.
- No in-app donations, store links or purchase prompts. The only purchase entry is the
  optional **4chan Pass** sign-in under Settings; the legacy **Chanapps Store**
  ("Buy a Chanu T-shirt") section and its dead fragment/resources were removed.
- No Google Play Services, Chrome or system Cronet requirement: the bundled Cronet native
  library is used when it loads and OkHttp takes over otherwise.
- Split APKs for `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`, plus a universal APK, each
  with its own version code derived from `version.txt`.
- Permissive release shrinking: R8 optimises and removes unused code, but `-dontobfuscate`
  and the line-number/signature attributes stay, so release APKs remain readable for
  inspection.
- Android 13+ per-app language selection, generated automatically from the real
  `values-*` translation folders.
- Modern AndroidX `SwipeRefreshLayout` replaces the unmaintained 2013
  ActionBar-PullToRefresh library. The old library moved the system decor view's
  children into a custom `FrameLayout` while removing them by index; on a
  configuration change such as `Activity.recreate()` it added a `null` child and
  killed the app with `Cannot add a null child view to a ViewGroup`. Pull-to-refresh
  now lives in the board and thread layouts as a normal one-child container, so
  theme, font-size, autoload-image and NSFW changes can recreate the activity
  safely. The old `libs/pulltorefresh` module has been removed from the repository;
  its history remains in git.
- Configuration lives in Android resources instead of scattered literals. User-facing
  text such as “No application can play this video”, “Attached image”, “Board is up to
  date” and “sage” is in `strings.xml`; preference defaults are in `bools.xml` and
  referenced as `@bool/...`; runtime tuning values such as cache sizes, timeouts,
  delays, retention limits and widget thread counts are in `integers.xml`. Java reads
  them through `ResConfig`, so a value can be changed in one place without touching
  code. Values that Android resources cannot safely express stay in Java on purpose:
  resource ids are not compile-time constants, so `switch` labels, Intent request
  codes, loader/message ids, database column indexes, bit flags and static-initializer
  capacities remain literals.
- All asynchronous work runs on Kotlin coroutines through
  `com.karako.chanu.util.ChanuCoroutines`. Disk, database, network and serialization
  work never runs on the main thread by accident: call sites use `background`,
  `backgroundThenMain`, `compute`, `mainThread`, `delayMain` or `delayBackground`, and
  the lifecycle-bound variants cancel automatically when the activity or fragment is
  destroyed. The old `AsyncTask` subclasses, raw `Thread`s, `Timer`s and
  `Thread.sleep` loops are gone; APIs that demand an `Executor`, such as Cronet, use
  the shared coroutine IO pool through `ioExecutor()`.

<hr/>

## Requirements

- JDK 17
- Android SDK with platform **37** and build-tools **37.0.0**
- Gradle wrapper **9.9.0** (included)
- Android Gradle Plugin **9.5.3**

No Google Play Services, Chrome, Chromium or system Cronet is needed on the device. The
Cronet native library is bundled in the APK for `arm64-v8a`, `armeabi-v7a`, `x86` and
`x86_64`; if it cannot load, the client transparently uses OkHttp.

<hr/>

## Build

```powershell
# debug (all ABI splits plus a universal APK)
.\gradlew.bat :app:assembleDebug

# release (signed when keystore.properties is present)
.\gradlew.bat :app:assembleRelease

# or the low-RAM helper: stops the daemon, builds, mirrors and logs
tools\__build.cmd
```

Outputs live under `build/app`, not `app/build`:

| Output | Path |
| --- | --- |
| Debug APKs | `build/app/outputs/apk/debug/app-<abi>-debug.apk` and `app-universal-debug.apk` |
| Release APKs | `build/app/outputs/apk/release/app-<abi>-release.apk` and `app-universal-release.apk` |
| Release mirror | `build/release/` |
| Build log | `build/logs/__build.log` |

Each APK gets its own version code from `version.txt`:

```
base = major * 10000 + minor * 100 + patch
code = base * 10 + abiSuffix
```

`universal = 0`, `armeabi-v7a = 1`, `arm64-v8a = 2`, `x86 = 3`, `x86_64 = 4`.
For `26.11.27` the universal APK is `2611270` and the arm64 split is `2611272`.

Release signing is optional and configured through an untracked
`keystore.properties` at the repository root:

```properties
storeFile     = keystore/release.jks
storePassword = ...
keyAlias      = alias
keyPassword   = ...
```

The same values can come from `CHANU_STORE_FILE`, `CHANU_STORE_PASSWORD`,
`CHANU_KEY_ALIAS` and `CHANU_KEY_PASSWORD`. Without them the release build falls
back to debug signing. To create or verify the keystore:

```powershell
tools\__keystore_generate.cmd
tools\__verify_apk.cmd
```

<hr/>

## Project layout

| Path | Purpose |
| --- | --- |
| `app/src/main/java/com/karako/chanu/` | Activities, fragments, data model, services |
| `app/src/main/java/com/karako/chanu/net/` | OkHttp/Cronet client and 5-minute API cache |
| `app/src/main/java/com/karako/chanu/service/PopularThreadsScraper.java` | Catalog-based Popular/Latest board assembly |
| `app/src/main/java/com/karako/chanu/loader/` | Glide model, fetcher and disk cache |
| `app/src/main/java/com/karako/chanu/activity/GalleryViewActivity.java` | ViewPager2/RecyclerView gallery |
| `app/src/main/res/values/strings.xml` | UI text and numeric preference defaults stored as strings |
| `app/src/main/res/values/bools.xml` | Boolean preference and feature defaults |
| `app/src/main/res/values/integers.xml` | Runtime integer tuning: timeouts, caches, delays, widget limits |
| `app/src/main/java/com/karako/chanu/util/ResConfig.java` | Typed resource and preference-default reader |
| `app/src/main/res/xml/preferences.xml` | Network and image-cache tuning, defaults referenced from resources |
| `app/src/test/` | JVM tests for request building, ordering and board codes |
| `app/src/androidTest/` | Device tests for the manifest, generated languages, live language switching and API cache |
| `buildSrc/` | `GenerateLanguageResources`: scans `values-*` and writes the language list |
| `tools/` | Node.js helpers for builds, AVDs, installation, tests and diagnostics |

<hr/>

## Tests

```powershell
tools\run-tests.bat                 :: Node.js suite (static, build, device, Gradle)
tools\run-tests.bat -Tag static,unit :: fast checks with no emulator or APK
tools\run-unit-tests.bat
tools\run-instrumented-tests.bat --start-emulator
```

The Node.js suite in [`tools/test/`](tools/test/README.md) covers the version
scheme, Gradle configuration, manifest, ProGuard keep rules, release APK
packaging, signatures, bundled Cronet libraries, the R8 output and a real
install/launch smoke test of the release APK. It also wraps the JVM and
instrumented Gradle suites, so one command runs everything.

Menu coverage is part of that suite. `menus.test.js` parses every file under
`app/src/main/res/menu` and proves that every visible, clickable item has a Java
handler, that every `R.id.*_menu` used by Java still exists, that every non-empty
menu resource is inflated, and that the NSFW, theme, font-size and
autoload-image entries still reach `PreferenceDialogs`. On a device,
`device.test.js` opens the board overflow menu, expands **View Options**, toggles
**NSFW Boards** twice and changes the theme, then asserts that the process
survives each `recreate()` and that logcat contains no `FATAL EXCEPTION`. That is
the direct regression test for the “clicking NSFW closes the app” crash.

Unit tests are pure JVM and need no emulator. Instrumented tests build both APKs,
then install and run on the connected device; the test package is
`com.karako.chanu.debug.test`. See [`app/src/test/README.md`](app/src/test/README.md)
and [`app/src/androidTest/README.md`](app/src/androidTest/README.md).

<hr/>

## Tools

The `tools\` folder follows the same Node.js-wrapper layout as chanu. Every script
works from the repository root and from `tools\`; Node.js 18+ is the only extra
requirement.

```powershell
tools\create-test-avd.bat        :: chanu_test, 1500 MB RAM
tools\start-emulator.bat
tools\install-debug.bat
tools\open-board.bat popular
tools\show-cache.bat
tools\logcat-app.bat
tools\manual-testing.bat
tools\__clean_hard.cmd
```

See [`tools/README.md`](tools/README.md) for every helper and its environment
variables.

<hr/>

## Changes

The application id is `com.karako.chanu` .  
the version is read from [`version.txt`](version.txt).

See [`changelog.txt`](changelog.txt) for the release history and the commits that make up
the `26.11.27` modernization.

<hr/>

## Known limitations

- **Popular Threads** is an approximation: it aggregates the catalogs of a small set of
  active boards (a subset of safe-for-work boards, plus a few NSFW boards when NSFW is
  enabled) rather than 4chan's retired front page. The ranking is local and can differ from
  what the old front page showed.

<hr/>

## License

See [`LICENSE`](LICENSE).


