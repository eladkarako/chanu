'use strict';

/**
 * Device integration tests: install the real release APK, open it through the
 * exported deep link and prove that the launch path no longer crashes.
 *
 * The runner skips these when no adb device is attached. They are deliberately
 * sequential because they install, force-stop and launch the same package.
 */

const fs = require('node:fs');
const path = require('node:path');

const { APP_ID_DEBUG, APP_ID_RELEASE, REPO_ROOT, readVersion } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');
const device = require('../lib/device');

const RELEASE_APK = device.releaseApkForDevice();
const DEBUG_APK = path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'debug', 'app-universal-debug.apk');

function launchPopular() {
    device.clearLogcat();
    device.forceStop(APP_ID_RELEASE);
    device.launch(APP_ID_RELEASE, 'com.karako.chanu.activity.StartupActivity', 'https://boards.4chan.org/popular/');
}

function crashLines() {
    return device.logcat(600)
        .split(/\r?\n/)
        .filter((line) => /FATAL EXCEPTION|No view handler found|AndroidRuntime.*com\.karako\.chanu/.test(line));
}

describe('device', { tag: 'device' }, () => {
    test('runs Android 7.0 or newer', () => {
        const sdk = Number(device.shellText(['getprop', 'ro.build.version.sdk']));
        assert.greaterOrEqual(sdk, 24, `device SDK ${sdk} is below minSdk 24`);
    });

    test('the device ABI has a matching release split', () => {
        const abi = device.abiOrNull();
        assert.ok(abi, 'could not read ro.product.cpu.abi');
        assert.ok(fs.existsSync(RELEASE_APK), `no release APK for ${abi}`);
    });
});

describe('release install', { tag: 'device' }, () => {
    test('installs the release APK for the device ABI', () => {
        device.install(RELEASE_APK);
        const version = device.packageVersion(APP_ID_RELEASE);
        assert.ok(version.versionName, 'the package was not registered after install');
    });

    test('the installed package reports the version from version.txt', () => {
        const version = device.packageVersion(APP_ID_RELEASE);
        assert.strictEqual(version.versionName, readVersion());
    });

    test('the release build is not debuggable', () => {
        const output = device.shell(['dumpsys', 'package', APP_ID_RELEASE], { allowFailure: true });
        assert.includes(output, 'pkgFlags=');
        assert.notIncludes(output, 'DEBUGGABLE');
    });
});

describe('release launch', { tag: 'device' }, () => {
    test('opens the Popular deep link without crashing', () => {
        launchPopular();
        const pid = device.waitForProcess(APP_ID_RELEASE);
        assert.ok(pid, 'the app process did not stay alive');

        const top = device.waitForTopActivity('BoardActivity');
        assert.includes(top, 'BoardActivity');
    });

    test('does not log the pull-to-refresh crash', () => {
        const lines = crashLines();
        const handler = lines.filter((line) => line.includes('No view handler found'));
        assert.deepEqual(handler, [], 'the release build still fails to find a view delegate');
    });

    test('does not log a fatal exception for the app', () => {
        const fatal = crashLines().filter((line) => line.includes('FATAL EXCEPTION'));
        assert.deepEqual(fatal, [], 'the app logged a fatal exception');
    });

    test('stays alive after ten seconds of idle time', () => {
        device.sleepSeconds(10);
        assert.ok(device.pidOf(APP_ID_RELEASE), 'the app process exited while idling');
    });

    test('opens a normal board deep link', () => {
        device.clearLogcat();
        device.forceStop(APP_ID_RELEASE);
        device.launch(APP_ID_RELEASE, 'com.karako.chanu.activity.StartupActivity', 'https://boards.4chan.org/g/');
        const top = device.waitForTopActivity('BoardActivity');
        assert.includes(top, 'BoardActivity');
    });

    test('an invalid deep link falls back to the board selector', () => {
        device.clearLogcat();
        device.forceStop(APP_ID_RELEASE);
        device.launch(APP_ID_RELEASE, 'com.karako.chanu.activity.StartupActivity', 'https://boards.4chan.org/');
        const top = device.waitForTopActivity('BoardSelectorActivity');
        assert.includes(top, 'BoardSelectorActivity');
    });
});

describe('release menu actions', { tag: 'device' }, () => {
    function openBoardMenu() {
        device.clearLogcat();
        device.forceStop(APP_ID_RELEASE);
        device.launch(APP_ID_RELEASE, 'com.karako.chanu.activity.StartupActivity', 'https://boards.4chan.org/g/');
        device.waitForTopActivity('BoardActivity');
        device.sleepSeconds(2);
        device.tapContentDesc('More options');
        return device.waitForText('NSFW Boards');
    }

    function positiveNsfwLabel() {
        const xml = device.waitForAnyText(['Enable', 'Disable (default)']);
        return device.textBounds(xml, 'Enable') ? 'Enable' : 'Disable (default)';
    }

    test('the overflow menu lists the user-facing board actions', () => {
        openBoardMenu();
        const xml = device.dumpUi();
        for (const label of [
            'Search', 'Refresh', 'New thread', 'Add to favorites',
            'Jump', 'View Options', 'NSFW Boards', 'Board rules', '4chan.org',
        ]) {
            assert.ok(device.textBounds(xml, label), `overflow menu is missing "${label}"`);
        }
        device.pressBack();
    });

    test('View Options opens a submenu with theme and layout entries', () => {
        openBoardMenu();
        device.tapText('View Options');
        const xml = device.waitForAnyText(['Theme', 'View as grid', 'Sort order', 'Blocklist']);
        for (const label of ['Theme', 'View as grid', 'Sort order', 'Blocklist']) {
            assert.ok(device.textBounds(xml, label), `View Options submenu is missing "${label}"`);
        }
        device.pressBack();
    });

    test('toggling NSFW recreates BoardActivity without crashing', () => {
        openBoardMenu();
        device.tapText('NSFW Boards');
        device.tapText(positiveNsfwLabel());
        device.waitForTopActivity('BoardActivity');
        device.sleepSeconds(3);
        assert.ok(device.pidOf(APP_ID_RELEASE), 'the app process died during recreate()');
        const fatal = crashLines().filter((line) => line.includes('FATAL EXCEPTION'));
        assert.deepEqual(fatal, [], 'recreate() logged a fatal exception');
    });

    test('toggling NSFW back also survives recreate()', () => {
        openBoardMenu();
        device.tapText('NSFW Boards');
        device.tapText(positiveNsfwLabel());
        device.waitForTopActivity('BoardActivity');
        device.sleepSeconds(3);
        assert.ok(device.pidOf(APP_ID_RELEASE), 'the app process died during the second recreate()');
        const fatal = crashLines().filter((line) => line.includes('FATAL EXCEPTION'));
        assert.deepEqual(fatal, [], 'the second recreate() logged a fatal exception');
    });

    test('changing the theme recreates BoardActivity without crashing', () => {
        openBoardMenu();
        device.tapText('View Options');
        // Submenus and preference dialogs take a moment to draw; tapping the
        // next label without waiting is a race against the window animation.
        device.waitForText('Theme');
        device.tapText('Theme');
        device.waitForText('Light');
        device.tapText('Light');
        device.waitForTopActivity('BoardActivity');
        device.sleepSeconds(3);
        assert.ok(device.pidOf(APP_ID_RELEASE), 'the app process died while changing the theme');
        const fatal = crashLines().filter((line) => line.includes('FATAL EXCEPTION'));
        assert.deepEqual(fatal, [], 'the theme change logged a fatal exception');
    });
});

describe('debug cache layout', { tag: 'device' }, () => {
    test('the API cache directory is created in app-private storage', () => {
        if (!fs.existsSync(DEBUG_APK)) {
            const { run } = require('../../lib/common');
            run(path.join(REPO_ROOT, 'gradlew.bat'), [':app:assembleDebug', '--console=plain']);
        }
        device.install(DEBUG_APK);
        device.forceStop(APP_ID_DEBUG);
        device.launch(APP_ID_DEBUG, 'com.karako.chanu.activity.StartupActivity', 'https://boards.4chan.org/popular/');
        device.waitForProcess(APP_ID_DEBUG);
        device.sleepSeconds(3);

        const output = device.shell(['run-as', APP_ID_DEBUG, 'ls', 'cache'], { allowFailure: true });
        assert.includes(output, 'api_cache');
    });
});
