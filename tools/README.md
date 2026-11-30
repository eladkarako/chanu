# Chanu tools

Windows helpers for building, installing, testing and inspecting Chanu. The
layout follows the PDFr project: thin `.bat`/`.cmd` wrappers around Node.js
scripts, with a shared helper library in `tools\lib\common.js`.

Every script works from the repository root and from `tools\`. They locate the
repository relative to themselves, and the ones that call Gradle enter the root
before building, so neither the starting directory nor a `..\` in a relative
path matters.

## Before the first run

Make sure `ANDROID_SDK_ROOT` is set (or the SDK is in the default
`%LOCALAPPDATA%\Android\Sdk`). Node.js 18 or newer must be on `PATH`; the
scripts use only built-in modules, so there is nothing to install with npm.

| Variable | Default | Meaning |
| --- | --- | --- |
| `ANDROID_SDK_ROOT` / `ANDROID_HOME` | auto-detected | Android SDK location |
| `ADB` | `%ANDROID_SDK_ROOT%\platform-tools\adb.exe` | adb binary |
| `EMULATOR` | `%ANDROID_SDK_ROOT%\emulator\emulator.exe` | emulator binary |
| `CHANU_AVD` | `chanu_test` | AVD used by the emulator helpers |
| `CHANU_APP_ID_DEBUG` | `com.karako.chanu.debug` | debug application id |
| `CHANU_APP_ID_RELEASE` | `com.karako.chanu` | release application id |

The release keystore is read from `keystore.properties`, which is ignored by
git. Copy `keystore.properties.demo` and fill in the real values, or set
`CHANU_STORE_FILE`, `CHANU_STORE_PASSWORD`, `CHANU_KEY_ALIAS` and
`CHANU_KEY_PASSWORD` in the environment.

## Emulator

The test AVD is deliberately small so it fits a low-RAM machine. The default is
**1500 MB RAM**, a 2 GB data partition and a 256 MB sdcard; higher values are
clamped to 1500 MB.

```bat
tools\create-test-avd.bat                 :: chanu_test, 1500 MB
tools\create-test-avd.bat chanu_test 1200
tools\start-emulator.bat                  :: uses CHANU_AVD
tools\start-emulator.bat chanu_test
tools\stop-emulator.bat
```

`create-test-avd.js` installs the newest system image for the requested tag and
ABI, creates a Pixel 5 AVD, then rewrites `hw.ramSize`, `vm.heapSize`,
`disk.dataPartition.size` and `hw.gpu.mode` in `config.ini`.

## Build and release

```bat
tools\__build.cmd                         :: clean assembleRelease
tools\__build.cmd -Tasks assembleDebug    :: any Gradle tasks
```

`__build.cmd` stops the Gradle daemon, closes leftover Java processes, runs the
build through `tools\__build.js`, and appends everything to
`build\logs\__build.log`. The output is written to `build\app`, and release
APKs/AABs are mirrored to `build\release`.

Versioning comes from `version.txt` (`major.minor.patch`):

```
base = major * 10000 + minor * 100 + patch
code = base * 10 + abiSuffix
```

| Output | Suffix |
| --- | --- |
| universal | 0 |
| armeabi-v7a | 1 |
| arm64-v8a | 2 |
| x86 | 3 |
| x86_64 | 4 |

For `26.11.27` the base is `261127`, so the universal APK is `2611270` and the
arm64 split is `2611272`.

```bat
tools\__verify_apk.cmd
tools\__verify_apk.cmd build\app\outputs\apk\release\app-universal-release.apk
```

`__verify_apk.cmd` prints the package/version/native-code badging and verifies
the signature with `jarsigner` and `apksigner` when they are available.

## Install and run

```bat
tools\install-debug.bat                   :: detect the device ABI
tools\install-debug.bat x86_64
tools\open-board.bat popular
tools\open-board.bat g
tools\open-board.bat g 12345678
tools\manual-testing.bat                  :: interactive menu
```

`install-debug.bat` builds `:app:assembleDebug` first, then installs
`build\app\outputs\apk\debug\app-<abi>-debug.apk`.

`open-board.bat` uses the exported `StartupActivity` deep link. Direct starts of
`BoardActivity`, `ThreadActivity` and `SettingsActivity` are blocked because
those activities are not exported.

`manual-testing.bat` groups the common checks: install, open the startup screen,
the three virtual boards, any board or thread, show caches and logs, capture a
screenshot, force-stop, and clear app data.

## Tests

```bat
tools\run-tests.bat                       :: everything (static, build, device, Gradle)
tools\run-tests.bat -Tag static,unit      :: fast checks, no APK or emulator
tools\run-tests.bat -Filter version       :: one topic
tools\run-tests.bat -List                 :: print every registered test
tools\run-tests.bat -RequireArtifacts     :: fail instead of skipping missing APKs
tools\run-tests.bat -RequireDevice        :: fail instead of skipping without adb
tools\run-unit-tests.bat
tools\run-unit-tests.bat com.karako.chanu.component.AlphanumComparatorTest
tools\run-instrumented-tests.bat
tools\run-instrumented-tests.bat com.karako.chanu.ChanuSmokeInstrumentedTest
tools\run-instrumented-tests.bat --start-emulator
```

`run-tests.bat` is the Node.js suite in `tools\test\`. It uses only Node.js
built-ins and registers every check in one runner; see
[`tools\test\README.md`](test/README.md) for the suite list. Tests tagged
`build` inspect the release APKs, tests tagged `device` install and launch the
release build, and tests tagged `gradle` call the two wrappers below. Missing
artifacts or devices are skipped by default, which keeps the fast pass useful on
a fresh checkout.

The `static` pass also includes `menus.test.js`, which walks every
`res/menu/*.xml` file and proves that each visible item has a Java handler and
that every `R.id.*_menu` used by code still exists. The `device` pass opens the
board overflow menu and **View Options**, toggles **NSFW Boards** twice, changes
the theme, and fails if any `recreate()` produces a `FATAL EXCEPTION`. That is the
regression guard for the crash that happened when the old ActionBar-PullToRefresh
library moved the decor view's children on a configuration change.

The static pass also guards the resource-extraction work. `source.test.js` reads
`values/strings.xml`, `values/bools.xml`, `values/integers.xml` and
`res/xml/preferences.xml` and fails when a preference default goes back to a
literal `true`, `false` or bare number, when a required string or integer is
missing, or when the string form used by an `EditTextPreference` and the integer
form used by Java drift apart. `repo-hygiene.test.js` checks that the changelog
still documents both the refresh-library crash and the resource pass. Compile-time
constants are deliberately not asserted here: resource ids cannot be used in
`switch` labels, annotations, request codes, loader/message ids, database column
indexes or bit flags, so those stay in Java.

Unit tests run on the JVM and need no emulator. Instrumented tests build both
APKs first, then install and run them on the connected device; `--start-emulator`
boots `CHANU_AVD` if no device is attached.

## Cache and diagnostics

```bat
tools\show-cache.bat
tools\logcat-app.bat
tools\screenshot.bat
```

`show-cache.bat` lists `cache/api_cache` (the five-minute API buffer),
`cache/image_cache` (Glide), `cache/http_cache`, `cache/cronet` and the
board/thread files through `run-as`.

`logcat-app.bat` shows the last 400 lines for the running debug process, or the
recent `AndroidRuntime` crashes when the app is not running.

`screenshot.bat` writes a timestamped PNG into `captures\`.

## Maintenance

```bat
tools\__clean_hard.cmd                    :: stop Gradle, kill Java, remove caches
tools\__clear_logs.cmd                    :: delete build\logs\*.log
tools\__keystore_generate.cmd             :: create/verify keystore.properties
tools\__git.cmd status                    :: working tree
tools\__git.cmd log -Count 5              :: recent commits
```

`__git.cmd` is a Node.js wrapper for the small set of git operations used while
working on the app: status, add, commit, log, diff, show and branch. It parses
the same `-Name value` switches as the other tools and runs from the repository
root, so commits stay granular without shell `;`/`&&` chains. Pushing is
deliberately not implemented.

```bat
tools\__git.cmd add app\src\main\java\com\karako\chanu\util
tools\__git.cmd commit -Message "Describe the change"
tools\__git.cmd commit -Message "Describe the change" -Paths app\build.gradle.kts gradle
```

`__clean_hard.cmd` removes `build\app`, `build\release`, `build\reports`,
`build\generated`, `.gradle`, `.kotlin`, and module build folders. It keeps
`build\logs`, `tools`, the keystore and `local.properties`.

`__keystore_generate.cmd` resolves `keystore.properties` from the repository
root, finds `keytool` through `JAVA_HOME` or `PATH`, generates a PKCS12 keystore
when the file is missing, and verifies the alias/password either way.
