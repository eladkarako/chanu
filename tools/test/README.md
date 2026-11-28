# Chanu Node.js test suite

One runner, no npm dependencies, Node.js 18 or newer. It complements the JVM
and instrumented Gradle tests instead of replacing them.

```bat
tools\run-tests.bat                       :: everything
tools\run-tests.bat -Tag static,unit      :: fast pass, no APK or emulator
tools\run-tests.bat -Tag build            :: release APK checks only
tools\run-tests.bat -Tag device           :: install/launch smoke test only
tools\run-tests.bat -Filter version       :: name or suite substring
tools\run-tests.bat -List                 :: print every registered test
tools\run-tests.bat -Build                :: build debug + release first
tools\run-tests.bat -RequireArtifacts     :: fail when an APK is missing
tools\run-tests.bat -RequireDevice        :: fail when no adb device is attached
```

The runner writes `build\reports\tests\node-tests.json` and prints a pass/fail
line per test. Exit code is `0` only when nothing failed.

## Tags

| Tag | Needs | What it checks |
| --- | --- | --- |
| `static` | nothing | source, manifest, Gradle files, ProGuard rules, docs, line endings |
| `unit` | nothing | the `tools\lib` helpers (CLI parsing, paths, process helpers) |
| `build` | release APKs | badging, version codes, ABI splits, signing, dex contents, packaged manifest |
| `device` | adb device | install, deep-link launch, overflow/submenu taps, NSFW/theme `recreate()`, crash-free logcat, debug cache layout, instrumented tests |
| `gradle` | JDK + Gradle | the JVM unit-test wrapper |

`build` and `device` tests are skipped when their prerequisite is missing. Use
`-RequireArtifacts` / `-RequireDevice` in CI after `tools\__build.cmd` so a
missing artifact fails instead of silently skipping.

## Suites

| File | Covers |
| --- | --- |
| `version.test.js` | `version.txt` format, base code, per-ABI codes, Gradle/Node agreement |
| `common.test.js` | `compareVersionsDesc`, `parseCli`, path helpers, `versionCodeFor` |
| `build-config.test.js` | SDK levels, ABI splits, signing, locale filters, dependencies, buildSrc language generation |
| `manifest.test.js` | permissions, exported activities, deep links, services, widget receivers |
| `proguard.test.js` | readability attributes, removal of the old refresh-library keep rules, SwipeRefreshLayout migration |
| `apk.test.js` | five APKs, badging, version codes, native libs, Cronet, signatures, dex classes, Brotli decoder/interceptor survival, packaged manifest |
| `source.test.js` | Cronet/OkHttp stack, Brotli/HTTP2/QUIC wiring, five-minute cache, storage fallback, no ad/analytics SDKs, no secrets, resource-only XML defaults, string/integer default sync, About-screen preference wiring, removed legacy refresh module, removed store/donation code |
| `menus.test.js` | every menu resource and item, Java handler coverage, submenu/inflate wiring, NSFW/theme/font/autoload dialog routing |
| `device.test.js` | release install, Popular/board/invalid deep links, overflow menu, NSFW/theme `recreate()`, crash-free logcat, debug cache |
| `gradle.test.js` | JVM unit tests and instrumented tests through the existing wrappers |
| `repo-hygiene.test.js` | CRLF batch files, LF `gradlew`, `.gitattributes`, tools layout, docs |
| `tools.test.js` | process/filesystem/wait helpers and `node --check` over every tool script |

## Adding a test

Create or extend a `*.test.js` file under `suites\`:

```js
const { assert, describe, test } = require('../lib/harness');

describe('my feature', { tag: 'build' }, () => {
    test('does the thing', () => {
        assert.strictEqual(2 + 2, 4);
    });
});
```

`describe` accepts `{ tag }`, and tests inherit it unless they pass their own
`{ tag, timeoutMs }`. Suites are discovered automatically; nothing else needs
to be registered.

## Helpers

| Module | Purpose |
| --- | --- |
| `lib/harness.js` | `describe`, `test`, `assert` and the registry |
| `lib/apk.js` | aapt/aapt2/dexdump/apksigner wrappers with per-APK caching |
| `lib/device.js` | adb install, launch, logcat, top-activity and process helpers, plus UI dump/tap/text-bounds helpers |

`lib/apk.js` finds the newest `build-tools` under `ANDROID_SDK_ROOT` (or the
default `%LOCALAPPDATA%\Android\Sdk`), so there is no hard-coded version.

## Menu coverage

The app has a large action-bar and context-menu surface. `menus.test.js` parses
every `res/menu/*.xml` file after stripping XML comments, records each `<item>`
id together with whether it is hidden or a submenu container, and then checks:

- every visible, clickable item is referenced as `R.id.<id>` somewhere in Java;
- every `R.id.*_menu` used by Java exists in at least one menu resource;
- every non-empty menu resource is inflated through `R.menu.<name>`;
- submenu containers really group child items;
- the deliberately duplicated hidden top-level `scroll_to_bottom_menu` and the
  visible one inside **Jump** still coexist.

The device suite then exercises the real menu. It opens the board overflow menu,
asserts the expected labels are present, expands **View Options**, toggles
**NSFW Boards** in both directions and changes the theme. After each action it
waits for `BoardActivity` to come back, checks that the process is still alive,
and fails if logcat contains a `FATAL EXCEPTION`. This is the regression test for
the crash caused by `Activity.recreate()` inside `PreferenceDialogs`: the old
decor-view hack added a `null` child and threw
`Cannot add a null child view to a ViewGroup`.

`lib/device.js` exposes the small UI helpers used by those tests:
`dumpUi()`, `textBounds()`, `contentDescBounds()`, `tapText()`,
`tapContentDesc()`, `waitForText()`, `waitForAnyText()` and `waitForNoText()`.
They work through `uiautomator dump`, so no extra Appium or UIAutomator test
dependency is needed.

## Resource extraction

Hard-coded values are moving into `res/values` only where Android resources can
express them safely. `source.test.js` enforces the parts that are easy to regress:

- **Strings.** `strings.xml` must contain the extracted UI text
  (`media_no_video_app`, `post_attached_image`, `board_up_to_date`,
  `directory_parent`, `post_email_sage`) and Java must reference the `R.string`
  ids instead of the literals.
- **Booleans.** `preferences.xml` and `pass_preferences.xml` must not contain a
  literal `android:defaultValue="true"` or `"false"`; they use `@bool/...` from
  `bools.xml`. Java reads the same defaults through `ResConfig.bool(context, …)`.
- **Integers.** Network, cache, timeout, delay, retention, gallery and widget
  values live in `integers.xml` and are read through `ResConfig.integer(...)`.
  The suite checks that the values the code relies on are present.
- **String/integer sync.** `EditTextPreference` stores strings, so its numeric
  default must be a `@string/...` resource; the suite compares that string with
  the matching `@integer/...` so the two cannot drift apart.

Values that are not safe as resources stay in Java, and the suite documents
that boundary: resource ids are not compile-time constants, so they cannot
appear in `switch` labels, annotations, `startActivityForResult` request codes,
loader/message ids, database column indexes or bit flags. Static-initializer
capacities also stay in Java because no `Context` exists at class-load time.

## Cleanup guards

`source.test.js` also guards the dead-code cleanup:

- **About screen wiring.** Every preference passed to `linkPreference(...)` in
  `AboutFragment` must exist in `about_preferences.xml`. The About screen used
  to call `findPreference("pref_about_data_glide")` while the XML only had the
  removed ActionBar-PullToRefresh entry, so the call returned `null` and could
  crash. The test fails if a link and its XML key drift apart again.
- **Legacy refresh library.** `libs/pulltorefresh` must not exist and
  `settings.gradle.kts` must not mention it. The module was fully removed, not
  just excluded from the build.
- **Credits.** The About screen must link both the modernized rebuild
  (`github.com/eladkarako/chanu`) and the original project
  (`github.com/grzegorznittner/chanu`).
- **Store and donation leftovers.** `skreened.com`, `PurchaseFragment`,
  `purchase_preferences`, `pref_about_store_chanapps`, `purchase_error`,
  `purchase_success` and the related About keys must not appear in any app text
  file. The deleted purchase files must stay deleted. A donation/sponsorship
  pattern scan (`paypal`, `patreon`, `ko-fi`, `bitcoin`, `tip jar`, …) must stay
  empty. The 4chan Pass `purchase_menu` string and the feedback email are
  explicitly allowed and asserted to remain.

## Compression and transport

`source.test.js` and `apk.test.js` guard the network compression work:

- `ChanHttpClient` must import and use `okhttp3.brotli.BrotliInterceptor`; no
  OkHttp call site may bypass the derived client (`okHttpClient().newCall`).
- Cronet must keep `enableBrotli`, `enableHttp2` and `enableQuic` wired to
  `ChanNetworkSettings`.
- `gradle/libs.versions.toml` must declare `okhttp-brotli` and
  `app/build.gradle.kts` must depend on it.
- Brotli, HTTP/2 and QUIC must default to `true` in `bools.xml` and remain
  exposed as `CheckBoxPreference` entries in `preferences.xml`.
- The release dex must still contain `okhttp3/brotli` and `org/brotli/dec`
  classes after R8, and must not contain the removed `skreened` string.


