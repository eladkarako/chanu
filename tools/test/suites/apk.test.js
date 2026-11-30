'use strict';

/**
 * Artifact-level checks on the release APKs: packaging, version codes, ABI
 * splits, signing, bundled Cronet libraries and the classes that R8 must keep.
 *
 * These are tagged `build`, so the runner skips them (or fails with
 * -RequireArtifacts) when no APK has been produced yet.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT, releaseApk, versionCodeFor } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');
const {
    parseVersion,
    readBadging,
    readDexClasses,
    readDexText,
    readEntries,
    readManifestTree,
    readSignature,
    readVersionFile,
} = require('../lib/apk');

const ABIS = ['armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64'];
const SPLITS = [
    { abi: 'universal', native: ABIS },
    ...ABIS.map((abi) => ({ abi, native: [abi] })),
];
const VERSION = readVersionFile();
const BASE = parseVersion(VERSION).base;

function apkFor(abi) {
    return releaseApk(abi);
}

function classBlock(dexText, descriptor) {
    const start = dexText.indexOf(descriptor);
    if (start === -1) return '';
    const end = dexText.indexOf('Class #', start + descriptor.length);
    return dexText.slice(start, end === -1 ? undefined : end);
}

describe('release artifacts', { tag: 'build' }, () => {
    test('all five APKs exist and are non-trivial', () => {
        for (const { abi } of SPLITS) {
            const file = apkFor(abi);
            assert.ok(fs.existsSync(file), `missing ${abi} APK: ${file}`);
            const size = fs.statSync(file).size;
            assert.greater(size, 5 * 1024 * 1024, `${abi} APK looks truncated (${size} bytes)`);
        }
    });

    test('the release mirror in build/release is populated', () => {
        const mirror = path.join(REPO_ROOT, 'build', 'release');
        assert.ok(fs.existsSync(mirror), 'build/release was not created by collectReleaseArtifacts');
        const names = fs.readdirSync(mirror).filter((name) => name.endsWith('.apk'));
        assert.greaterOrEqual(names.length, 5, `expected five mirrored APKs, found ${names.join(', ')}`);
    });

    test('output-metadata.json agrees with the APK version codes', () => {
        const file = path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'release', 'output-metadata.json');
        assert.ok(fs.existsSync(file), 'output-metadata.json missing');
        const metadata = JSON.parse(fs.readFileSync(file, 'utf8'));
        assert.strictEqual(metadata.applicationId, 'com.karako.chanu');
        assert.strictEqual(metadata.variantName, 'release');

        const byAbi = new Map();
        for (const element of metadata.elements) {
            const filter = (element.filters || []).find((entry) => entry.filterType === 'ABI');
            const abi = filter ? filter.value : 'universal';
            byAbi.set(abi, element);
        }

        for (const { abi } of SPLITS) {
            const element = byAbi.get(abi);
            assert.ok(element, `no metadata entry for ${abi}`);
            assert.strictEqual(element.versionCode, versionCodeFor(abi), `wrong metadata code for ${abi}`);
            assert.strictEqual(element.versionName, VERSION);
            assert.ok(fs.existsSync(path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'release', element.outputFile)),
                `${element.outputFile} listed in metadata but missing`);
        }
    });

    test('baseline profiles are generated for every APK', () => {
        const directory = path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'release', 'baselineProfiles');
        assert.ok(fs.existsSync(directory), 'baselineProfiles directory missing');
        const profiles = [];
        for (const folder of fs.readdirSync(directory)) {
            for (const name of fs.readdirSync(path.join(directory, folder))) {
                if (name.endsWith('.dm')) profiles.push(name);
            }
        }
        for (const { abi } of SPLITS) {
            assert.ok(profiles.some((name) => name.includes(`app-${abi}-release.dm`)),
                `no baseline profile for ${abi}`);
        }
    });
});

describe('release badging', { tag: 'build' }, () => {
    for (const { abi } of SPLITS) {
        test(`${abi}: package, version name and version code`, () => {
            const badging = readBadging(apkFor(abi));
            assert.strictEqual(badging.package.name, 'com.karako.chanu');
            assert.strictEqual(badging.package.versionName, VERSION);
            assert.strictEqual(badging.package.versionCode, versionCodeFor(abi));
            assert.strictEqual(badging.package.versionCode, BASE * 10 + versionCodeFor(abi) % 10);
        });
    }

    test('minSdk is 24 and targetSdk is 37', () => {
        const badging = readBadging(apkFor('universal'));
        assert.strictEqual(badging.sdkVersion, 24);
        assert.strictEqual(badging.targetSdkVersion, 37);
        assert.strictEqual(badging.package.compileSdkVersion, 37);
    });

    test('the label is Chanu', () => {
        assert.strictEqual(readBadging(apkFor('universal')).applicationLabel, 'Chanu');
    });

    test('declares the expected permissions and no ad permission', () => {
        const names = readBadging(apkFor('universal')).permissions.map((permission) => permission.name);
        for (const permission of [
            'android.permission.INTERNET',
            'android.permission.ACCESS_NETWORK_STATE',
            'android.permission.POST_NOTIFICATIONS',
        ]) {
            assert.includes(names, permission);
        }
        assert.notIncludes(names, 'com.google.android.gms.permission.AD_ID');
        assert.notIncludes(names, 'android.permission.MANAGE_EXTERNAL_STORAGE');
    });

    test('legacy storage permissions keep their maxSdkVersion caps', () => {
        const permissions = readBadging(apkFor('universal')).permissions;
        const write = permissions.find((permission) => permission.name === 'android.permission.WRITE_EXTERNAL_STORAGE');
        const read = permissions.find((permission) => permission.name === 'android.permission.READ_EXTERNAL_STORAGE');
        assert.ok(write, 'WRITE_EXTERNAL_STORAGE missing');
        assert.ok(read, 'READ_EXTERNAL_STORAGE missing');
        assert.strictEqual(write.maxSdkVersion, 28);
        assert.strictEqual(read.maxSdkVersion, 32);
    });

    test('ships every translated language', () => {
        const locales = readBadging(apkFor('universal')).locales;
        const expected = [
            'ar', 'de', 'en-AU', 'en-CA', 'en-GB', 'en-IE', 'en-IN', 'en-NZ',
            'en-SG', 'en-ZA', 'es', 'es-ES', 'es-MX', 'fr', 'fr-CA', 'hi',
            'it', 'iw', 'ja', 'ko', 'nl', 'pl', 'pt', 'pt-BR', 'pt-PT', 'ro',
            'ru', 'sv', 'tr', 'uk', 'vi', 'zh', 'zh-CN',
        ];
        for (const language of expected) {
            // aapt may normalise the legacy Hebrew qualifier to either iw or he.
            const alternatives = language === 'iw' ? ['iw', 'he'] : [language];
            assert.ok(
                alternatives.some((code) => locales.some(
                    (locale) => locale === code || locale.startsWith(`${code}-`),
                )),
                `missing locale ${language} (got ${locales.join(', ')})`,
            );
        }
    });
});

describe('ABI splits', { tag: 'build' }, () => {
    for (const { abi, native } of SPLITS) {
        test(`${abi}: native-code is ${native.join('+')}`, () => {
            const badging = readBadging(apkFor(abi));
            assert.deepEqual([...badging.nativeCode].sort(), [...native].sort());
        });

        test(`${abi}: every native library matches the split ABI`, () => {
            const entries = readEntries(apkFor(abi));
            const libraries = entries.filter((entry) => entry.startsWith('lib/'));
            assert.greater(libraries.length, 0, 'no native libraries packaged');
            for (const entry of libraries) {
                const directory = entry.split('/')[1];
                assert.ok(native.includes(directory), `${abi} APK contains foreign library ${entry}`);
            }
        });
    }

    test('every split bundles the Cronet library for its ABI', () => {
        for (const { abi } of SPLITS) {
            const entries = readEntries(apkFor(abi));
            const cronet = entries.filter((entry) => /^lib\/[^/]+\/libcronet\..*\.so$/.test(entry));
            assert.greater(cronet.length, 0, `${abi} APK has no bundled Cronet library`);
        }
    });

    test('the universal APK bundles Cronet for all four ABIs', () => {
        const entries = readEntries(apkFor('universal'));
        const abis = new Set(entries
            .filter((entry) => /^lib\/[^/]+\/libcronet\..*\.so$/.test(entry))
            .map((entry) => entry.split('/')[1]));
        assert.deepEqual([...abis].sort(), [...ABIS].sort());
    });

    test('Cronet keeps its properties files', () => {
        const entries = readEntries(apkFor('arm64-v8a'));
        for (const name of ['cronet-bundled.properties', 'cronet-api.properties', 'cronet.properties']) {
            assert.includes(entries, name);
        }
    });
});

describe('signing', { tag: 'build' }, () => {
    for (const abi of ['universal', 'arm64-v8a', 'x86_64']) {
        test(`${abi}: signature verifies with the v2 scheme`, () => {
            const signature = readSignature(apkFor(abi));
            assert.ok(signature.ok, `apksigner rejected the APK:\n${signature.raw}`);
            // minSdk 24 means v2 is sufficient; v1 is optional and AGP may
            // omit it for modern minimum SDKs even when requested.
            assert.includes(signature.schemes, 'v2');
        });
    }
});

describe('R8 output', { tag: 'build' }, () => {
    const dexText = () => readDexText(apkFor('arm64-v8a'));
    const dexClasses = () => readDexClasses(apkFor('arm64-v8a'));

    test('keeps readable application class names', () => {
        const classes = dexClasses();
        assert.ok(classes.has('Lcom/karako/chanu/net/ChanHttpClient;'), 'ChanHttpClient was renamed or removed');
        assert.ok(classes.has('Lcom/karako/chanu/net/ChanApiCache;'), 'ChanApiCache was renamed or removed');
    });

    test('packages AndroidX SwipeRefreshLayout and drops the vendored refresh library', () => {
        const classes = dexClasses();
        assert.ok(
            classes.has('Landroidx/swiperefreshlayout/widget/SwipeRefreshLayout;'),
            'SwipeRefreshLayout missing from the release dex',
        );
        const legacy = [...classes].filter((name) => name.startsWith('Luk/co/senab/actionbarpulltorefresh/'));
        assert.deepEqual(legacy, [], `old refresh library still packaged: ${legacy.slice(0, 10).join(', ')}`);
    });

    test('keeps Jackson and Glide class names', () => {
        const classes = [...dexClasses()];
        assert.ok(classes.some((name) => name.startsWith('Lcom/fasterxml/jackson/databind/')), 'Jackson missing');
        assert.ok(classes.some((name) => name.startsWith('Lcom/bumptech/glide/')), 'Glide missing');
    });

    test('does not package Play Services, Firebase or ad SDK classes', () => {
        const forbidden = [
            'Lcom/google/android/gms/',
            'Lcom/google/firebase/',
            'Lcom/google/android/ads/',
            'Lcom/applovin/',
            'Lcom/mopub/',
            'Lcom/unity3d/ads/',
            'Lcom/facebook/ads/',
            'Lio/branch/',
        ];
        const found = [...dexClasses()].filter((name) => forbidden.some((prefix) => name.startsWith(prefix)));
        assert.deepEqual(found, [], `unexpected SDK classes: ${found.slice(0, 10).join(', ')}`);
    });
});

describe('packaged manifest', { tag: 'build' }, () => {
    const manifestTree = () => readManifestTree(apkFor('universal'));

    test('keeps the generated per-app language config', () => {
        assert.includes(manifestTree(), 'localeConfig');
    });

    test('disables cleartext traffic in the compiled manifest', () => {
        const tree = manifestTree();
        assert.includes(tree, 'usesCleartextTraffic');
        assert.match(tree, /usesCleartextTraffic\([^)]*\)=false/);
    });

    test('keeps the 4chan deep-link filter', () => {
        const tree = manifestTree();
        assert.includes(tree, 'android.intent.action.VIEW');
        assert.includes(tree, 'boards.4chan.org');
    });
});

describe('debug artifact', { tag: 'build' }, () => {
    const debug = path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'debug', 'app-universal-debug.apk');

    test('debug APK uses the .debug application id when present', () => {
        if (!fs.existsSync(debug)) return; // The suite may run after assembleRelease only.
        const badging = readBadging(debug);
        assert.strictEqual(badging.package.name, 'com.karako.chanu.debug');
        assert.match(badging.package.versionName, /-debug$/);
    });
});

describe('compression and transport classes', { tag: 'build' }, () => {
    const classes = () => [...readDexClasses(apkFor('universal'))];

    test('the Brotli decoder and OkHttp interceptor survive R8', () => {
        const names = classes();
        assert.ok(
            names.some((name) => name.startsWith('Lokhttp3/brotli/')),
            'okhttp-brotli classes are missing from the release dex',
        );
        assert.ok(
            names.some((name) => name.startsWith('Lorg/brotli/dec/')),
            'the Brotli decoder is missing from the release dex',
        );
    });

    test('the removed Chanapps Store URL is not in the release dex', () => {
        assert.notIncludes(readDexText(apkFor('universal')), 'skreened');
    });
});
