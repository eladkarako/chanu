'use strict';

/**
 * Static checks on the source AndroidManifest.xml.
 *
 * The APK-level manifest is checked separately in apk.test.js; this file makes
 * a bad permission or export flag fail before a build is even started.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

const manifest = fs.readFileSync(
    path.join(REPO_ROOT, 'app', 'src', 'main', 'AndroidManifest.xml'),
    'utf8',
);

function activity(name) {
    const pattern = new RegExp(`<activity\\s+[^>]*android:name="\\.activity\\.${name}"[\\s\\S]*?</activity>`);
    const match = pattern.exec(manifest);
    assert.ok(match, `activity ${name} not found`);
    return match[0];
}

describe('manifest permissions', () => {
    test('declares the network permissions the app needs', () => {
        assert.includes(manifest, 'android.permission.INTERNET');
        assert.includes(manifest, 'android.permission.ACCESS_NETWORK_STATE');
    });

    test('keeps wallpaper and boot features', () => {
        assert.includes(manifest, 'android.permission.SET_WALLPAPER');
        assert.includes(manifest, 'android.permission.RECEIVE_BOOT_COMPLETED');
    });

    test('asks for notifications on modern Android', () => {
        assert.includes(manifest, 'android.permission.POST_NOTIFICATIONS');
    });

    test('caps legacy storage permissions instead of requesting them everywhere', () => {
        assert.match(manifest, /android:name="android\.permission\.WRITE_EXTERNAL_STORAGE"\s+android:maxSdkVersion="28"/);
        assert.match(manifest, /android:name="android\.permission\.READ_EXTERNAL_STORAGE"\s+android:maxSdkVersion="32"/);
    });

    test('does not request broad or dangerous modern storage access', () => {
        for (const permission of [
            'MANAGE_EXTERNAL_STORAGE',
            'READ_MEDIA_IMAGES',
            'READ_MEDIA_VIDEO',
            'REQUEST_INSTALL_PACKAGES',
            'SYSTEM_ALERT_WINDOW',
        ]) {
            assert.notIncludes(manifest, permission);
        }
    });

    test('does not request the advertising id permission', () => {
        assert.notIncludes(manifest, 'com.google.android.gms.permission.AD_ID');
    });
});

describe('manifest application', () => {
    test('uses ChanuApp and the platform per-app language config', () => {
        assert.includes(manifest, 'android:name=".ChanuApp"');
        assert.includes(manifest, 'android:localeConfig="@xml/locales_config"');
    });

    test('has a network security config and disables cleartext at the app level', () => {
        assert.includes(manifest, 'android:networkSecurityConfig="@xml/network_security_config"');
        assert.includes(manifest, 'android:usesCleartextTraffic="false"');
    });

    test('keeps the Holo look and large-heap flags', () => {
        assert.includes(manifest, 'android:theme="@style/AppTheme"');
        assert.includes(manifest, 'android:largeHeap="true"');
        assert.includes(manifest, 'android:hardwareAccelerated="true"');
        assert.includes(manifest, 'android:supportsRtl="true"');
    });

    test('keeps the launcher icon and action-bar logo', () => {
        assert.includes(manifest, 'android:icon="@drawable/launcher_icon"');
        assert.includes(manifest, 'android:logo="@drawable/app_icon_actionbar"');
    });
});

describe('manifest activities', () => {
    test('StartupActivity is the exported launcher', () => {
        const startup = activity('StartupActivity');
        assert.includes(startup, 'android:exported="true"');
        assert.includes(startup, 'android.intent.action.MAIN');
        assert.includes(startup, 'android.intent.category.LAUNCHER');
    });

    test('StartupActivity handles 4chan http and https deep links', () => {
        const startup = activity('StartupActivity');
        assert.includes(startup, 'android.intent.action.VIEW');
        assert.includes(startup, 'android.intent.category.BROWSABLE');
        for (const host of ['4chan.org', 'www.4chan.org', 'boards.4chan.org']) {
            assert.includes(startup, `android:host="${host}"`);
        }
        assert.includes(startup, 'android:scheme="https"');
    });

    test('board, thread and settings screens stay unexported', () => {
        for (const name of ['BoardActivity', 'ThreadActivity', 'SettingsActivity']) {
            const body = activity(name);
            assert.includes(body, 'android:exported="false"', `${name} must not be exported`);
        }
    });

    test('SearchActivity is exported for the system search action', () => {
        const search = activity('SearchActivity');
        assert.includes(search, 'android:exported="true"');
        assert.includes(search, 'android.intent.action.SEARCH');
        assert.includes(search, 'android.app.searchable');
    });

    test('PostReplyShareActivity accepts shared images', () => {
        const share = activity('PostReplyShareActivity');
        assert.includes(share, 'android:exported="true"');
        assert.includes(share, 'android.intent.action.SEND');
        assert.includes(share, 'image/*');
    });

    test('every background service is unexported', () => {
        const services = manifest.match(/<service\s+[^>]*>/g) || [];
        assert.greater(services.length, 8, 'expected the parser and download services');
        for (const service of services) {
            assert.includes(service, 'android:exported="false"', `unexported service expected: ${service}`);
        }
    });

    test('widget receivers are exported but the alarm receiver is not', () => {
        assert.match(manifest, /android:name="\.widget\.BoardWidgetProvider"[\s\S]*?android:exported="true"/);
        assert.match(manifest, /android:name="\.component\.GlobalAlarmReceiver"[\s\S]*?android:exported="false"/);
    });

    test('widget providers declare their appwidget metadata', () => {
        assert.includes(manifest, 'android.appwidget.provider');
        for (const info of ['widget_board_info', 'widget_board_oneimage_info', 'widget_board_coverflow_info']) {
            assert.includes(manifest, info);
        }
    });
});

describe('manifest screen support', () => {
    test('supports normal, large and any-density screens', () => {
        assert.includes(manifest, 'android:anyDensity="true"');
        assert.includes(manifest, 'android:largeScreens="true"');
        assert.includes(manifest, 'android:normalScreens="true"');
        assert.includes(manifest, 'android:smallScreens="false"');
    });

    test('declares the modern target API for tools', () => {
        assert.includes(manifest, 'tools:targetApi="37"');
    });
});
