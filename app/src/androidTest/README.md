# Chanu instrumented tests (device)

These tests run on an emulator or a real device. They need no fixtures and no
network access: the cache test writes its own entries and the manifest test only
reads the installed package.

```bat
tools\create-test-avd.bat
tools\start-emulator.bat
tools\install-debug.bat
tools\run-instrumented-tests.bat
```

Run one class or one test:

```bat
tools\run-instrumented-tests.bat com.karako.chanu.ChanuManifestInstrumentedTest
adb shell am instrument -w -e class com.karako.chanu.net.ChanApiCacheInstrumentedTest#roundTripKeepsBodyAndValidators com.karako.chanu.debug.test/androidx.test.runner.AndroidJUnitRunner
```

## Files

| File | Purpose |
| --- | --- |
| `ChanuManifestInstrumentedTest.java` | `ChanuApp` is the application, the 4chan deep link resolves to `StartupActivity`, and the generated language list contains real BCP-47 tags only |
| `LocaleConfigInstrumentedTest.java` | A long device-language walk-through: on "System default" the app follows German, Spanish and Hebrew without a restart, explicit language and direction overrides win, and the PID/Application instance survive |
| `AboutActivityInstrumentedTest.java` | The real About screen inflates with the rebuild and original-creator credits, the Glide credit, and no legacy Chanapps Store or purchase category |
| `net/ChanApiCacheInstrumentedTest.java` | Five-minute API cache round-trip, validators, touch, replacement and clear on the real cache directory |
| `util/ChanuCoroutinesInstrumentedTest.java` | The async contract: `background` never touches the main thread, `backgroundThenMain` returns on it, `delayMain` waits, cancelled jobs never run, and `parallelMap` keeps order |
| `data/ChanFileStorageInstrumentedTest.java` | The download folder is created writable, a thread round-trips through Jackson to disk, and the startup migration can run twice |
| `component/NotificationProgressInstrumentedTest.java` | Download progress honours the throttle, refresh posts after the window, and a cancelled download stops updating its notification |
| `net/ChanHttpClientInstrumentedTest.java` | The shared client still builds its disk cache, and the Cronet-facing `ioExecutor()` runs queued work off the coroutine IO pool |

The test package is `com.karako.chanu.debug.test` because the debug build uses
the `com.karako.chanu.debug` application id.
