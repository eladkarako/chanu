'use strict';

/**
 * Static checks on the Gradle build, dependency catalogue and buildSrc.
 *
 * These run without Gradle, so a mistake in the build configuration fails in a
 * second instead of after a three-minute build.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

function read(...parts) {
    return fs.readFileSync(path.join(REPO_ROOT, ...parts), 'utf8');
}

const appGradle = read('app', 'build.gradle.kts');
const versions = read('gradle', 'libs.versions.toml');
const settings = read('settings.gradle.kts');

describe('app/build.gradle.kts', () => {
    test('targets SDK 37 with build-tools 37.0.0', () => {
        assert.includes(appGradle, 'compileSdk = 37');
        assert.includes(appGradle, 'targetSdk = 37');
        assert.includes(appGradle, 'buildToolsVersion = "37.0.0"');
    });

    test('keeps minSdk at 24 for the Holo-era device range', () => {
        assert.includes(appGradle, 'minSdk = 24');
    });

    test('uses the com.karako.chanu namespace and release id', () => {
        assert.includes(appGradle, 'namespace = "com.karako.chanu"');
        assert.includes(appGradle, 'applicationId = "com.karako.chanu"');
    });

    test('debug builds are suffixed and release builds are not', () => {
        assert.includes(appGradle, 'applicationIdSuffix = ".debug"');
        assert.includes(appGradle, 'versionNameSuffix = "-debug"');
    });

    test('enables Java 17 and core-library desugaring', () => {
        assert.includes(appGradle, 'JavaVersion.VERSION_17');
        assert.includes(appGradle, 'isCoreLibraryDesugaringEnabled = true');
        assert.includes(appGradle, 'libs.desugar.jdk.libs');
    });

    test('splits all four ABIs and keeps a universal APK', () => {
        assert.includes(appGradle, 'isUniversalApk = true');
        for (const abi of ['armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64']) {
            assert.includes(appGradle, `"${abi}"`);
        }
    });

    test('release shrinks code and resources', () => {
        assert.match(appGradle, /release\s*\{[\s\S]*?isMinifyEnabled = true/);
        assert.match(appGradle, /release\s*\{[\s\S]*?isShrinkResources = true/);
    });

    test('release uses the optimise profile plus the project rules', () => {
        assert.includes(appGradle, 'proguard-android-optimize.txt');
        assert.includes(appGradle, '"proguard-rules.pro"');
    });

    test('writes outputs under <repo>/build/app', () => {
        assert.includes(appGradle, 'layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("build/app"))');
    });

    test('mirrors release artifacts into build/release', () => {
        assert.includes(appGradle, 'collectReleaseArtifacts');
        assert.includes(appGradle, 'dir("build/release")');
    });

    test('filters resources to the shipped languages', () => {
        const block = /localeFilters \+= listOf\(([\s\S]*?)\)/.exec(appGradle);
        assert.ok(block, 'localeFilters list not found');
        const locales = [...block[1].matchAll(/"([^"]+)"/g)].map((match) => match[1]);
        assert.deepEqual(locales, [
            'ar', 'de', 'en', 'en-rAU', 'en-rCA', 'en-rGB', 'en-rIE', 'en-rIN',
            'en-rNZ', 'en-rSG', 'en-rZA', 'es', 'es-rES', 'es-rMX', 'fr',
            'fr-rCA', 'hi', 'it', 'iw', 'ja', 'ko', 'nl', 'pl', 'pt', 'pt-rBR',
            'pt-rPT', 'ro', 'ru', 'sv', 'tr', 'uk', 'vi', 'zh', 'zh-rCN',
        ]);
    });

    test('excludes licence and metadata noise from the APK', () => {
        assert.includes(appGradle, 'META-INF/LICENSE');
        assert.includes(appGradle, 'META-INF/NOTICE');
        assert.includes(appGradle, 'META-INF/*.kotlin_module');
    });

    test('declares the bundled Cronet, Glide, OkHttp and Jackson dependencies', () => {
        for (const dependency of ['libs.cronet', 'libs.glide', 'libs.glide.okhttp3', 'libs.okhttp', 'libs.jackson.databind']) {
            assert.includes(appGradle, dependency);
        }
    });

    test('wires the JVM and instrumented test dependencies', () => {
        for (const dependency of [
            'testImplementation(libs.junit)',
            'androidTestImplementation(libs.androidx.test.runner)',
            'androidTestImplementation(libs.androidx.test.rules)',
            'androidTestImplementation(libs.androidx.test.core)',
            'androidTestImplementation(libs.androidx.test.ext.junit)',
        ]) {
            assert.includes(appGradle, dependency);
        }
    });

    test('declares the AndroidX SwipeRefreshLayout dependency', () => {
        assert.includes(appGradle, 'implementation(libs.androidx.swiperefreshlayout)');
        assert.notIncludes(appGradle, 'project(":pulltorefresh")');
    });

    test('does not hard-code keystore passwords', () => {
        assert.notMatch(appGradle, /storePassword\s*=\s*"/);
        assert.notMatch(appGradle, /keyPassword\s*=\s*"/);
        assert.includes(appGradle, 'CHANU_STORE_PASSWORD');
        assert.includes(appGradle, 'CHANU_KEY_PASSWORD');
    });

    test('has no advertising, analytics or Play Services dependency', () => {
        const forbidden = [
            'play-services', 'firebase', 'crashlytics', 'applovin', 'admob',
            'mopub', 'unity3d.ads', 'facebook.ads', 'analytics',
        ];
        for (const token of forbidden) {
            assert.notIncludes(appGradle.toLowerCase(), token);
        }
    });
});

describe('gradle/libs.versions.toml', () => {
    test('uses the bundled Cronet artifact', () => {
        assert.includes(versions, 'org.chromium.net:cronet-bundled');
    });

    test('pins JUnit 4 and the AndroidX test stack', () => {
        assert.includes(versions, 'junit:junit');
        assert.includes(versions, 'androidx.test:runner');
        assert.includes(versions, 'androidx.test.ext:junit');
    });

    test('pins AndroidX SwipeRefreshLayout', () => {
        assert.includes(versions, 'androidx.swiperefreshlayout:swiperefreshlayout');
        assert.includes(versions, 'swiperefreshlayout = "1.1.0"');
    });

    test('contains no Play Services or ad SDK coordinates', () => {
        for (const token of ['com.google.android.gms', 'com.google.firebase', 'com.applovin', 'com.mopub']) {
            assert.notIncludes(versions, token);
        }
    });
});

describe('settings.gradle.kts', () => {
    test('includes only the app module after removing the vendored refresh library', () => {
        assert.includes(settings, 'include(":app")');
        assert.notIncludes(settings, 'pulltorefresh');
        assert.notIncludes(settings, 'libs/pulltorefresh');
    });

    test('repositories are centralised', () => {
        assert.includes(settings, 'RepositoriesMode.FAIL_ON_PROJECT_REPOS');
    });
});

describe('buildSrc language generation', () => {
    const generator = read('buildSrc', 'src', 'main', 'kotlin', 'buildlogic', 'GenerateLanguageResources.kt');

    test('reads the values-* folders instead of a hand-written list', () => {
        assert.includes(generator, 'resDirectory.get().asFile.listFiles()');
        assert.includes(generator, 'strings.xml');
    });

    test('maps the base values folder to en', () => {
        assert.includes(generator, 'if (folder == "values") return "en"');
    });

    test('understands BCP-47 b+ tags and region qualifiers', () => {
        assert.includes(generator, 'startsWith("b+")');
        assert.includes(generator, 'Regex("^([a-z]{2,3})(?:-r([A-Z]{2}))?$")');
    });

    test('normalises legacy iw to he', () => {
        assert.includes(generator, '"iw" -> "he"');
    });

    test('ignores non-language qualifiers such as land and sw600dp', () => {
        assert.includes(generator, 'values-land');
        assert.includes(generator, 'matchEntire(qualifier) ?: return null');
    });

    test('writes both the platform locale config and the in-app tag list', () => {
        assert.includes(generator, 'locales_config.xml');
        assert.includes(generator, 'supported_language_tags');
    });

    test('every translated folder is covered by localeFilters', () => {
        const block = /localeFilters \+= listOf\(([\s\S]*?)\)/.exec(appGradle);
        assert.ok(block, 'localeFilters list not found');
        const filters = [...block[1].matchAll(/"([^"]+)"/g)].map((match) => match[1]);

        const res = path.join(REPO_ROOT, 'app', 'src', 'main', 'res');
        const folders = fs.readdirSync(res)
            .filter((name) => name.startsWith('values-') && fs.existsSync(path.join(res, name, 'strings.xml')));

        const tags = new Map();
        for (const folder of folders) {
            const qualifier = folder.slice('values-'.length);
            const tag = qualifier.startsWith('b+')
                ? qualifier.slice(2).replace(/\+/g, '-')
                : qualifier.replace(/-r([A-Z]{2})$/, '-$1');
            tags.set(folder, { qualifier, tag });
        }

        const languages = new Set();
        for (const { tag } of tags.values()) {
            const language = tag.split('-')[0];
            languages.add(language === 'iw' ? 'he' : language);
        }
        assert.greater(languages.size, 15, 'expected every shipped translation');
        const shipped = [
            'ar', 'de', 'en', 'es', 'fr', 'he', 'hi', 'it', 'ja', 'ko',
            'nl', 'pl', 'pt', 'ro', 'ru', 'sv', 'tr', 'uk', 'vi', 'zh',
        ];
        for (const language of languages) {
            assert.ok(shipped.includes(language),
                `unexpected translation folder language '${language}'`);
        }

        // localeFilters is an exact resource-qualifier list: a regional folder
        // needs its full "xx-rYY" qualifier, otherwise the filter silently
        // drops it from the APK.
        for (const [folder, { qualifier }] of tags) {
            assert.ok(filters.includes(qualifier),
                `${folder} (${qualifier}) is not covered by localeFilters`);
        }
    });
});
