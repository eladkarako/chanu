# chanu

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
  - Selectable engine and QUIC toggle under **Settings → Network**.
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
- No Google Play Services, Chrome or system Cronet requirement: the bundled Cronet native
  library is used when it loads and OkHttp takes over otherwise.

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
# debug
.\gradlew.bat :app:assembleDebug

# release (unsigned unless keystore.properties is present)
.\gradlew.bat :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Release signing is optional and configured through an untracked `keystore.properties`:

```properties
storeFile=path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

(you can generate a password with `openssl rand -base64 24`, use same password for both `storePassword` and `keyPassword`)

<hr/>

## Project layout

| Path | Purpose |
| --- | --- |
| `app/src/main/java/com/karako/chanu/` | Activities, fragments, data model, services |
| `app/src/main/java/com/karako/chanu/net/` | OkHttp/Cronet client and 5-minute API cache |
| `app/src/main/java/com/karako/chanu/service/PopularThreadsScraper.java` | Catalog-based Popular/Latest board assembly |
| `app/src/main/java/com/karako/chanu/loader/` | Glide model, fetcher and disk cache |
| `app/src/main/java/com/karako/chanu/activity/GalleryViewActivity.java` | ViewPager2/RecyclerView gallery |
| `app/src/main/res/xml/preferences.xml` | Network and image-cache tuning |
| `libs/pulltorefresh/` | Vendored pull-to-refresh library module |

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


