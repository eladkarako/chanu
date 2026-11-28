# Chanu test sources (JVM)

These tests run on the development machine, not on a device:

```bat
gradlew :app:testDebugUnitTest
:: or
tools\run-unit-tests.bat
```

They deliberately avoid Android framework calls, so they need no emulator and
no network.

| File | What it covers |
| --- | --- |
| `component/AlphanumComparatorTest.java` | Numeric-aware board and file ordering used by the picker and gallery |
| `net/ChanHttpRequestTest.java` | Immutable request builder: method, URL, ordered headers, body and force-refresh flag |
| `data/BoardTypeTest.java` | Stable virtual-board codes, unique codes, category and SFW flags |

The tests read the same production objects the app uses (`BoardType`,
`AlphanumComparator`, `ChanHttpRequest`), so a behaviour change fails the suite
instead of silently diverging from a duplicate value in a test.

Run one class or one method:

```bat
tools\run-unit-tests.bat com.karako.chanu.component.AlphanumComparatorTest
tools\run-unit-tests.bat com.karako.chanu.net.ChanHttpRequestTest#getBuildsARequestWithDefaults
```
