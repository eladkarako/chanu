'use strict';

/**
 * Source-level invariants for the app and the vendored pull-to-refresh module.
 *
 * These catch the "works on the developer machine, breaks on a modern phone"
 * class of mistakes: missing storage fallbacks, accidental Play Services or ad
 * SDK imports, hard-coded secrets, and the network stack quietly losing Cronet.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

const ROOTS = [
    path.join(REPO_ROOT, 'app', 'src', 'main', 'java'),
];

function sourceFiles() {
    const files = [];
    const walk = (directory) => {
        for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
            const full = path.join(directory, entry.name);
            if (entry.isDirectory()) walk(full);
            else if (entry.name.endsWith('.java') || entry.name.endsWith('.kt')) files.push(full);
        }
    };
    for (const root of ROOTS) {
        if (fs.existsSync(root)) walk(root);
    }
    return files;
}

function readSource(relative) {
    return fs.readFileSync(path.join(REPO_ROOT, 'app', 'src', 'main', 'java', ...relative.split('/')), 'utf8');
}

const sources = sourceFiles().map((file) => ({
    file,
    relative: path.relative(REPO_ROOT, file).replace(/\\/g, '/'),
    text: fs.readFileSync(file, 'utf8'),
}));

describe('application lifecycle', () => {
    const app = readSource('com/karako/chanu/ChanuApp.java');

    test('ChanuApp is an Application and initialises the image loader', () => {
        assert.includes(app, 'extends Application');
        assert.includes(app, 'ImageLoader.getInstance().init(this)');
    });

    test('ChanuApp migrates legacy storage and applies the saved locale', () => {
        assert.includes(app, 'ChanFileStorage.migrateIfNecessary');
        assert.includes(app, 'LocaleConfig.install(this)');
        assert.includes(app, 'LocaleConfig.apply(this)');
        assert.includes(app, 'onConfigurationChanged');
        assert.includes(app, 'LocaleConfig.isFollowingSystem(this)');
    });

    test('the locale override is applied without restarting the process', () => {
        const localeConfig = readSource('com/karako/chanu/util/LocaleConfig.java');
        assert.includes(localeConfig, 'PREF_LANGUAGE = "pref_language"');
        assert.includes(localeConfig, 'PREF_LAYOUT_DIRECTION = "pref_layout_direction"');
        assert.includes(localeConfig, 'updateConfiguration');
        assert.includes(localeConfig, 'Locale.setDefault');
        assert.includes(localeConfig, 'activity.recreate()');
        assert.includes(localeConfig, 'setLayoutDirection');
        assert.notIncludes(localeConfig, 'System.exit');
        assert.notIncludes(localeConfig, 'AlarmManager');
    });

    test('the language picker lists every shipped translation', () => {
        const arrays = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'arrays.xml'), 'utf8');
        for (const name of [
            'Arabic', 'Chinese (Simplified)', 'Dutch', 'English',
            'English (Australia)', 'English (Canada)', 'English (United Kingdom)',
            'English (Ireland)', 'English (India)', 'English (New Zealand)',
            'English (Singapore)', 'English (South Africa)', 'French',
            'French (Canada)', 'German', 'Hebrew', 'Hindi', 'Italian', 'Japanese',
            'Korean', 'Polish', 'Portuguese', 'Portuguese (Brazil)',
            'Portuguese (Portugal)', 'Romanian', 'Russian', 'Spanish',
            'Spanish (Mexico)', 'Spanish (Spain)', 'Swedish', 'Turkish',
            'Ukrainian', 'Vietnamese',
        ]) {
            assert.includes(arrays, `<item>${name}</item>`);
        }
        for (const value of [
            'system', 'ar', 'zh-CN', 'nl', 'en', 'en-AU', 'en-CA', 'en-GB',
            'en-IE', 'en-IN', 'en-NZ', 'en-SG', 'en-ZA', 'fr', 'fr-CA', 'de',
            'iw', 'hi', 'it', 'ja', 'ko', 'pl', 'pt', 'pt-BR', 'pt-PT', 'ro',
            'ru', 'es', 'es-MX', 'es-ES', 'sv', 'tr', 'uk', 'vi',
        ]) {
            assert.includes(arrays, `<item>${value}</item>`);
        }
    });

    test('an instrumented test covers a live device-language change', () => {
        const file = path.join(REPO_ROOT, 'app', 'src', 'androidTest', 'java',
            'com', 'karako', 'chanu', 'LocaleConfigInstrumentedTest.java');
        assert.ok(fs.existsSync(file), 'LocaleConfigInstrumentedTest is missing');
        const text = fs.readFileSync(file, 'utf8');
        assert.includes(text, 'deviceLanguageChangeIsFollowedWithoutProcessRestart');
        assert.includes(text, 'onConfigurationChanged');
        assert.includes(text, 'Process.myPid()');
        assert.includes(text, 'PREF_LANGUAGE');
        assert.includes(text, 'LAYOUT_DIRECTION_RTL');
    });
});

describe('network stack', () => {
    const client = readSource('com/karako/chanu/net/ChanHttpClient.java');

    test('uses bundled Cronet for API GETs with an OkHttp fallback', () => {
        assert.includes(client, 'org.chromium.net.CronetEngine');
        assert.includes(client, 'org.chromium.net.UrlRequest');
        assert.includes(client, 'okhttp3.OkHttpClient');
        assert.includes(client, 'falling back to OkHttp');
    });

    test('enables QUIC, HTTP/2 and Brotli', () => {
        assert.includes(client, 'enableQuic');
        assert.includes(client, 'enableHttp2');
        assert.includes(client, 'enableBrotli');
    });

    test('routes API responses through the five-minute cache', () => {
        assert.includes(client, 'ChanApiCache');
        assert.includes(client, 'getApiCacheTtlMs');
        assert.includes(client, 'If-None-Match');
        assert.includes(client, 'If-Modified-Since');
    });

    test('survives a missing Cronet native library', () => {
        assert.includes(client, 'catch (LinkageError');
        assert.includes(client, 'cronetFailed = true');
    });

    test('does not depend on Google Play Services Cronet', () => {
        assert.notIncludes(client, 'CronetProviderInstaller');
        assert.notIncludes(client, 'com.google.android.gms.net');
    });
});

describe('API cache', () => {
    const cache = readSource('com/karako/chanu/net/ChanApiCache.java');

    test('stores a body and metadata per URL under api_cache', () => {
        assert.includes(cache, 'DIR = "api_cache"');
        assert.includes(cache, '".meta"');
        assert.includes(cache, '".body"');
        assert.includes(cache, 'MessageDigest.getInstance("SHA-1")');
    });

    test('supports freshness, validators and eviction', () => {
        assert.includes(cache, 'boolean isFresh(long ttlMs)');
        assert.includes(cache, 'etag');
        assert.includes(cache, 'lastModified');
        assert.includes(cache, 'maxBytes');
    });
});

describe('network settings', () => {
    const settings = readSource('com/karako/chanu/net/ChanNetworkSettings.java');

    test('defaults to Cronet with a five-minute API cache', () => {
        assert.includes(settings, 'R.integer.default_api_cache_ttl_minutes');
        assert.includes(settings, 'ENGINE_CRONET = "cronet"');
        assert.includes(settings, 'getString(PREF_NETWORK_ENGINE, ENGINE_CRONET)');
    });

    test('network defaults live in integers.xml', () => {
        const integers = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'integers.xml'),
            'utf8',
        );
        assert.match(integers, /<integer name="default_api_cache_ttl_minutes">5<\/integer>/);
        assert.match(integers, /<integer name="default_api_cache_size_mb">32<\/integer>/);
        assert.match(integers, /<integer name="default_http_cache_size_mb">64<\/integer>/);
        assert.match(integers, /<integer name="default_glide_disk_cache_mb">512<\/integer>/);
        assert.match(integers, /<integer name="default_read_timeout_seconds">30<\/integer>/);
        assert.match(integers, /<integer name="default_connect_timeout_seconds">15<\/integer>/);
    });

    test('preference XML defaults are resources, not literals', () => {
        const preferences = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'xml', 'preferences.xml'),
            'utf8',
        );
        const active = preferences.replace(/<!--[\s\S]*?-->/g, '');
        const literalBooleans = active.match(/android:defaultValue="(?:true|false)"/g) || [];
        const literalNumbers = active.match(/android:defaultValue="\d+"/g) || [];
        assert.deepEqual(literalBooleans, [], 'boolean defaults should use @bool/');
        assert.deepEqual(literalNumbers, [], 'numeric defaults should use @string/ or @integer/');
        assert.includes(active, 'android:defaultValue="@bool/pref_default_notifications"');
        assert.includes(active, 'android:defaultValue="@string/pref_default_api_cache_ttl_minutes"');
        assert.includes(active, 'android:defaultValue="@string/pref_default_network_engine"');
    });

    test('string and integer network defaults stay in sync', () => {
        const strings = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'strings.xml'),
            'utf8',
        );
        const integers = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'integers.xml'),
            'utf8',
        );
        const defaults = {
            pref_default_api_cache_ttl_minutes: 5,
            pref_default_api_cache_size_mb: 32,
            pref_default_http_cache_size_mb: 64,
            pref_default_glide_disk_cache_mb: 512,
            pref_default_glide_memory_percent: 25,
            pref_default_read_timeout_seconds: 30,
            pref_default_connect_timeout_seconds: 15,
        };
        for (const [name, value] of Object.entries(defaults)) {
            const integerName = name.replace('pref_default_', 'default_');
            assert.match(strings, new RegExp(`<string name="${name}"[^>]*>${value}</string>`));
            assert.match(integers, new RegExp(`<integer name="${integerName}">${value}</integer>`));
        }
        assert.match(strings, /<string name="pref_default_network_engine"[^>]*>cronet<\/string>/);
    });

    test('clamps the Glide memory cache to a safe range', () => {
        assert.includes(settings, 'Math.max(5, Math.min(50, percent))');
    });
});

describe('storage on modern Android', () => {
    const storage = readSource('com/karako/chanu/data/ChanFileStorage.java');

    test('uses app-private external cache with an internal fallback', () => {
        assert.includes(storage, 'context.getExternalCacheDir()');
        assert.includes(storage, 'base = context.getCacheDir()');
    });

    test('downloads fall back to app-specific Pictures when shared storage is blocked', () => {
        assert.includes(storage, 'ensureWritableDirectory');
        assert.includes(storage, 'context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)');
        assert.includes(storage, 'is not writable; using');
    });
});

describe('gallery and image loading', () => {
    const glideModule = readSource('com/karako/chanu/ChanuGlideModule.java');
    const gallery = readSource('com/karako/chanu/activity/GalleryViewActivity.java');

    test('declares a Glide AppGlideModule', () => {
        assert.includes(glideModule, 'AppGlideModule');
        assert.includes(glideModule, '@GlideModule');
    });

    test('the gallery loads images through Glide', () => {
        assert.includes(gallery, 'Glide.with');
    });
});

describe('source hygiene', () => {
    test('no source imports Play Services, Firebase or an ad/analytics SDK', () => {
        const forbidden = [
            'com.google.android.gms',
            'com.google.firebase',
            'com.google.android.ads',
            'com.applovin',
            'com.mopub',
            'com.unity3d.ads',
            'com.facebook.ads',
            'com.crashlytics',
            'io.branch',
        ];
        const hits = sources.filter(({ text }) => forbidden.some((token) => text.includes(token)));
        assert.deepEqual(
            hits.map(({ relative }) => relative),
            [],
            'unexpected SDK imports found',
        );
    });

    test('no hard-coded API keys or private key material', () => {
        const patterns = [/AIza[0-9A-Za-z_\-]{20,}/, /-----BEGIN [A-Z ]*PRIVATE KEY-----/];
        const hits = [];
        for (const { relative, text } of sources) {
            if (patterns.some((pattern) => pattern.test(text))) hits.push(relative);
        }
        assert.deepEqual(hits, [], 'secret-looking material in source');
    });

    test('does not shell out or load code from the network', () => {
        for (const { relative, text } of sources) {
            assert.notIncludes(text, 'Runtime.getRuntime().exec', `${relative} executes a process`);
            assert.notIncludes(text, 'DexClassLoader', `${relative} loads external code`);
        }
    });

    test('every Java source is valid UTF-8 without a BOM', () => {
        for (const { file } of sources) {
            const buffer = fs.readFileSync(file);
            assert.notEqual(buffer[0], 0xEF, `${file} starts with a BOM`);
            assert.ok(buffer.includes(Buffer.from('package ')), `${file} has no package declaration`);
        }
    });
});

describe('about screen', () => {
    const aboutXml = fs.readFileSync(
        path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'xml', 'about_preferences.xml'),
        'utf8',
    );
    const aboutFragment = readSource('com/karako/chanu/fragment/AboutFragment.java');

    test('every preference linked from AboutFragment exists in the XML', () => {
        const keys = new Set();
        for (const match of aboutXml.matchAll(/android:key="([^"]+)"/g)) keys.add(match[1]);
        const linked = [...aboutFragment.matchAll(/linkPreference\("([^"]+)"/g)].map((match) => match[1]);
        assert.ok(linked.length > 0, 'no linkPreference calls found');
        assert.deepEqual(
            linked.filter((key) => !keys.has(key)),
            [],
            'AboutFragment links a preference that is not in about_preferences.xml',
        );
    });

    test('credits Glide instead of the removed refresh library', () => {
        assert.includes(aboutXml, 'android:key="pref_about_data_glide"');
        assert.notIncludes(aboutXml, 'pref_about_data_pulltorefresh');
        assert.includes(aboutFragment, 'GITHUB_GLIDE_URL');
        assert.notIncludes(aboutFragment, 'GITHUB_ABPTR_URL');
    });

    test('credits the rebuild repository and the original creator', () => {
        assert.includes(aboutXml, 'android:key="pref_about_credit_rebuild"');
        assert.includes(aboutXml, 'android:key="pref_about_credit_original"');
        assert.includes(aboutFragment, 'GITHUB_CHANU_REBUILD_URL');
        assert.includes(aboutFragment, 'GITHUB_CHANU_ORIGINAL_URL');
        const urls = readSource('com/karako/chanu/component/URLFormatComponent.java');
        assert.includes(urls, 'github.com/eladkarako/chanu');
        assert.includes(urls, 'github.com/grzegorznittner/chanu');
    });
});

describe('legacy refresh library', () => {
    test('the source tree and Gradle configuration are gone', () => {
        assert.notOk(
            fs.existsSync(path.join(REPO_ROOT, 'libs', 'pulltorefresh')),
            'libs/pulltorefresh still exists',
        );
        const settings = fs.readFileSync(path.join(REPO_ROOT, 'settings.gradle.kts'), 'utf8');
        assert.notIncludes(settings, 'pulltorefresh');
    });
});

const APP_TEXT_EXTENSIONS = new Set(['.java', '.kt', '.xml', '.pro', '.kts']);

function appTextFiles() {
    const files = [];
    const walk = (directory) => {
        for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
            const full = path.join(directory, entry.name);
            if (entry.isDirectory()) walk(full);
            else if (APP_TEXT_EXTENSIONS.has(path.extname(entry.name).toLowerCase())) files.push(full);
        }
    };
    walk(path.join(REPO_ROOT, 'app', 'src', 'main'));
    return files.map((file) => ({
        relative: path.relative(REPO_ROOT, file).replace(/\\/g, '/'),
        text: fs.readFileSync(file, 'utf8'),
    }));
}

describe('removed store and donation code', () => {
    const appText = appTextFiles();

    test('the legacy Chanapps Store purchase flow is fully gone', () => {
        const forbidden = [
            'skreened',
            'PurchaseFragment',
            'purchase_preferences',
            'pref_about_developer_category',
            'pref_about_developer_chanapps',
            'pref_about_store_chanapps',
            'pref_about_contact_us',
            'purchase_error',
            'purchase_success',
        ];
        const hits = [];
        for (const { relative, text } of appText) {
            for (const token of forbidden) {
                if (text.includes(token)) hits.push(`${relative}: ${token}`);
            }
        }
        assert.deepEqual(hits, [], 'removed purchase/store code is still referenced');
    });

    test('the deleted purchase files stay deleted', () => {
        const removed = [
            'app/src/main/java/com/karako/chanu/fragment/PurchaseFragment.java',
            'app/src/main/res/xml/purchase_preferences.xml',
            'app/src/main/res/menu/purchase_menu.xml',
        ];
        for (const relative of removed) {
            assert.notOk(fs.existsSync(path.join(REPO_ROOT, relative)), `${relative} still exists`);
        }
    });

    test('no donation, sponsorship or tipping links remain in app text', () => {
        const patterns = [
            /donat(e|ion)/i,
            /paypal/i,
            /patreon/i,
            /ko-?fi/i,
            /buymeacoffee/i,
            /liberapay/i,
            /flattr/i,
            /gratipay/i,
            /venmo/i,
            /cash\.app/i,
            /bitcoin/i,
            /ethereum/i,
            /tip\s*jar/i,
            /sponsor/i,
        ];
        const hits = [];
        for (const { relative, text } of appText) {
            if (patterns.some((pattern) => pattern.test(text))) hits.push(relative);
        }
        assert.deepEqual(hits, [], 'a donation or sponsorship link survived');
    });

    test('the 4chan Pass purchase entry and feedback email stay available', () => {
        const strings = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'strings.xml'),
            'utf8',
        );
        const dimens = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'dimens.xml'),
            'utf8',
        );
        const pass = fs.readFileSync(
            path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'xml', 'pass_preferences.xml'),
            'utf8',
        );
        assert.includes(strings, '<string name="purchase_menu">');
        assert.includes(pass, '@string/purchase_menu');
        assert.includes(strings, '<string name="pref_about_send_email">');
        assert.includes(dimens, '<string name="pref_about_contact_email">');
    });
});

describe('Brotli, HTTP/2 and QUIC', () => {
    const httpClient = readSource('com/karako/chanu/net/ChanHttpClient.java');
    const networkSettings = readSource('com/karako/chanu/net/ChanNetworkSettings.java');
    const catalog = fs.readFileSync(path.join(REPO_ROOT, 'gradle', 'libs.versions.toml'), 'utf8');
    const gradle = fs.readFileSync(path.join(REPO_ROOT, 'app', 'build.gradle.kts'), 'utf8');
    const bools = fs.readFileSync(
        path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'values', 'bools.xml'),
        'utf8',
    );
    const preferences = fs.readFileSync(
        path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'xml', 'preferences.xml'),
        'utf8',
    );

    test('OkHttp advertises Brotli through the official interceptor', () => {
        assert.includes(httpClient, 'import okhttp3.brotli.BrotliInterceptor;');
        assert.includes(httpClient, 'BrotliInterceptor.INSTANCE');
        assert.includes(httpClient, 'okHttpClient.newBuilder()');
    });

    test('every OkHttp call site uses the Brotli-capable client', () => {
        const baseCalls = httpClient.match(/okHttpClient\.newCall\(/g) || [];
        assert.deepEqual(baseCalls, [], 'an OkHttp call still bypasses the Brotli interceptor');
        assert.includes(httpClient, 'okHttpClient().newCall');
    });

    test('Cronet enables Brotli, HTTP/2 and QUIC from the same settings', () => {
        assert.includes(httpClient, '.enableQuic(ChanNetworkSettings.isQuicEnabled(context))');
        assert.includes(httpClient, '.enableHttp2(ChanNetworkSettings.isHttp2Enabled(context))');
        assert.includes(httpClient, '.enableBrotli(ChanNetworkSettings.isBrotliEnabled(context))');
        assert.includes(networkSettings, 'public static boolean isBrotliEnabled');
        assert.includes(networkSettings, 'public static boolean isQuicEnabled');
        assert.includes(networkSettings, 'public static boolean isHttp2Enabled');
    });

    test('the okhttp-brotli artifact is declared once and packaged', () => {
        assert.includes(catalog, 'okhttp-brotli = { module = "com.squareup.okhttp3:okhttp-brotli"');
        assert.includes(gradle, 'implementation(libs.okhttp.brotli)');
    });

    test('Brotli, HTTP/2 and QUIC default to on and are user-visible', () => {
        for (const name of [
            'pref_default_enable_brotli',
            'pref_default_prefer_http2',
            'pref_default_enable_quic',
        ]) {
            assert.match(bools, new RegExp(`<bool name="${name}">true</bool>`));
        }
        for (const key of ['pref_enable_brotli', 'pref_prefer_http2', 'pref_enable_quic']) {
            assert.includes(preferences, `android:key="${key}"`);
        }
    });
});

describe('resources', () => {
    const RES = path.join(REPO_ROOT, 'app', 'src', 'main', 'res');

    function resourceXmlFiles() {
        const files = [];
        const walk = (directory) => {
            for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
                const full = path.join(directory, entry.name);
                if (entry.isDirectory()) {
                    // values/ holds the definitions themselves.
                    if (!entry.name.startsWith('values')) walk(full);
                } else if (entry.name.endsWith('.xml')) {
                    files.push(full);
                }
            }
        };
        walk(RES);
        return files;
    }

    test('layouts and drawables use dimens instead of literal sizes', () => {
        const offenders = [];
        for (const file of resourceXmlFiles()) {
            const text = fs.readFileSync(file, 'utf8');
            // valueFrom/valueTo are floats even when written with a unit.
            const matches = text.match(/android:(?!valueFrom|valueTo)[A-Za-z0-9_]+="(?!0(?:dp|dip|sp)")-?\d+(?:\.\d+)?(?:dp|dip|sp)"/g);
            if (matches) offenders.push(`${path.relative(REPO_ROOT, file)}: ${matches[0]}`);
        }
        assert.deepEqual(offenders, [], 'literal dimensions belong in dimens.xml');
    });

    test('layouts and drawables use colors instead of literal hex values', () => {
        const offenders = [];
        for (const file of resourceXmlFiles()) {
            const text = fs.readFileSync(file, 'utf8');
            const matches = text.match(/android:[A-Za-z0-9_]+="#[0-9a-fA-F]{3,8}"/g);
            if (matches) offenders.push(`${path.relative(REPO_ROOT, file)}: ${matches[0]}`);
        }
        assert.deepEqual(offenders, [], 'literal colors belong in colors.xml');
    });

    test('user-facing layout text uses string resources', () => {
        const offenders = [];
        for (const file of resourceXmlFiles()) {
            // Comments and format-only templates ("%s") are not user-facing text.
            const text = fs.readFileSync(file, 'utf8').replace(/<!--[\s\S]*?-->/g, '');
            const matches = text.match(
                /android:(?:text|hint|title|summary|contentDescription)="(?!@|\?|%)([^"\r\n]*\S[^"\r\n]*)"/g);
            if (matches) offenders.push(`${path.relative(REPO_ROOT, file)}: ${matches[0]}`);
        }
        assert.deepEqual(offenders, [], 'user-facing layout text belongs in strings.xml');
    });

    test('the extracted color and dimension tokens exist', () => {
        const colors = fs.readFileSync(path.join(RES, 'values', 'colors.xml'), 'utf8');
        const dimens = fs.readFileSync(path.join(RES, 'values', 'dimens.xml'), 'utf8');
        for (const name of [
            'PaletteTransparent', 'PalettePureWhite', 'color_picker_background',
            'progress_track', 'progress_gradient_start', 'progress_gradient_end',
            'PaletteRed',
        ]) {
            assert.includes(colors, `name="${name}"`);
        }
        for (const name of [
            'padding_top_6dp', 'layout_width_256dp', 'text_size_16dp',
            'radius_25dip', 'width_1dp',
        ]) {
            assert.includes(dimens, `name="${name}"`);
        }
    });
});

describe('asynchronous work', () => {
    // Block comments and line comments may still mention the old APIs.
    function codeOnly(text) {
        return text
            .replace(/\/\*[\s\S]*?\*\//g, '')
            .replace(/(^|[^:])\/\/[^\r\n]*/g, '$1');
    }

    test('ChanuCoroutines is the single coroutine entry point', () => {
        const kotlin = readSource('com/karako/chanu/util/ChanuCoroutines.kt');
        for (const entry of [
            'fun background(', 'fun compute(', 'fun mainThread(',
            'fun backgroundThenMain(', 'fun delayMain(', 'fun delayBackground(',
            'fun ioExecutor(', 'parallelMap(', 'fun cancel(',
        ]) {
            assert.includes(kotlin, entry);
        }
        assert.includes(kotlin, 'Dispatchers.IO');
        assert.includes(kotlin, 'Dispatchers.Main.immediate');
        assert.includes(kotlin, 'SupervisorJob');
    });

    test('no AsyncTask, raw Thread, Timer or Thread.sleep remains', () => {
        const offenders = [];
        for (const { relative, text } of sources) {
            const code = codeOnly(text);
            for (const token of [
                'extends AsyncTask<', 'new AsyncTask<',
                'new Thread(', 'Thread.sleep(', 'new Timer(',
            ]) {
                if (code.includes(token)) offenders.push(`${relative}: ${token}`);
            }
        }
        assert.deepEqual(offenders, [], 'legacy async constructs remain');
    });

    test('Cronet and the popular-thread scraper use the coroutine pools', () => {
        const client = readSource('com/karako/chanu/net/ChanHttpClient.java');
        assert.includes(client, 'ChanuCoroutines.ioExecutor()');
        assert.notIncludes(client, 'newCachedThreadPool');

        const scraper = readSource('com/karako/chanu/service/PopularThreadsScraper.java');
        assert.includes(scraper, 'ChanuCoroutines.parallelMap');
        assert.notIncludes(scraper, 'Executors.newFixedThreadPool');

        const downloads = readSource('com/karako/chanu/service/ThreadImageDownloadService.java');
        assert.includes(downloads, 'ChanuCoroutines.delayBackground');
        assert.notIncludes(downloads, 'new TimerTask');
    });
});
