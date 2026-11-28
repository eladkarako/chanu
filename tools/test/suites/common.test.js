'use strict';

/**
 * In-process tests for tools/lib/common.js. These are the helpers every other
 * tool depends on, so they get the same treatment as production code.
 */

const {
    ABI_ORDER,
    APP_ID_DEBUG,
    APP_ID_RELEASE,
    compareVersionsDesc,
    debugApk,
    formatBytes,
    isFile,
    parseCli,
    releaseApk,
    testApk,
    versionCodeFor,
} = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

describe('compareVersionsDesc', () => {
    test('sorts semantic versions newest first', () => {
        const sorted = ['1.2.0', '1.10.0', '1.9.5', '2.0.0'].sort(compareVersionsDesc);
        assert.deepEqual(sorted, ['2.0.0', '1.10.0', '1.9.5', '1.2.0']);
    });

    test('treats missing parts as zero', () => {
        assert.strictEqual(compareVersionsDesc('1.2', '1.2.0'), 0);
    });

    test('is stable for equal versions', () => {
        assert.strictEqual(compareVersionsDesc('26.11.28', '26.11.28'), 0);
    });
});

describe('parseCli', () => {
    const spec = {
        Name: { type: 'string', default: 'default' },
        RamMb: { type: 'int', default: 1500 },
        Force: { type: 'bool', default: false },
        Tag: { type: 'list', default: [] },
    };

    test('accepts PowerShell-style -Name value', () => {
        assert.strictEqual(parseCli(['-Name', 'chanu_test'], spec).Name, 'chanu_test');
    });

    test('accepts --name=value and case/dash-insensitive names', () => {
        assert.strictEqual(parseCli(['--name=other'], spec).Name, 'other');
        assert.strictEqual(parseCli(['-ram-mb', '900'], spec).RamMb, 900);
    });

    test('bare switches mean true and can be disabled explicitly', () => {
        assert.strictEqual(parseCli(['-Force'], spec).Force, true);
        assert.strictEqual(parseCli(['-Force', 'false'], spec).Force, false);
    });

    test('parses integer and comma-separated list options', () => {
        const parsed = parseCli(['-RamMb', '1200', '-Tag', 'static,unit'], spec);
        assert.strictEqual(parsed.RamMb, 1200);
        assert.deepEqual(parsed.Tag, ['static', 'unit']);
    });

    test('keeps positional arguments', () => {
        assert.deepEqual(parseCli(['one', 'two'], spec)._positional, ['one', 'two']);
    });

    test('rejects a non-numeric integer', () => {
        assert.throws(() => parseCli(['-RamMb', 'lots'], spec), /whole number/);
    });

    test('rejects a missing value', () => {
        assert.throws(() => parseCli(['-Name'], spec), /needs a value/);
    });

    test('falls back to defaults', () => {
        const parsed = parseCli([], spec);
        assert.strictEqual(parsed.Name, 'default');
        assert.strictEqual(parsed.RamMb, 1500);
        assert.strictEqual(parsed.Force, false);
        assert.deepEqual(parsed.Tag, []);
    });
});

describe('path helpers', () => {
    test('application ids stay distinct', () => {
        assert.strictEqual(APP_ID_DEBUG, 'com.karako.chanu.debug');
        assert.strictEqual(APP_ID_RELEASE, 'com.karako.chanu');
        assert.notEqual(APP_ID_DEBUG, APP_ID_RELEASE);
    });

    test('debug APK path is under build/app', () => {
        assert.includes(debugApk('arm64-v8a'), 'build\\app\\outputs\\apk\\debug\\app-arm64-v8a-debug.apk');
    });

    test('release APK path defaults to arm64', () => {
        assert.includes(releaseApk(), 'build\\app\\outputs\\apk\\release\\app-arm64-v8a-release.apk');
        assert.includes(releaseApk('universal'), 'app-universal-release.apk');
    });

    test('testApk returns null or an existing file', () => {
        const apk = testApk('x86_64');
        assert.ok(apk === null || isFile(apk), `unexpected test APK path: ${apk}`);
    });

    test('ABI order is stable and excludes universal', () => {
        assert.deepEqual(ABI_ORDER, ['armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64']);
        assert.notIncludes(ABI_ORDER, 'universal');
    });
});

describe('formatBytes', () => {
    test('groups thousands with commas', () => {
        assert.strictEqual(formatBytes(1234567), '1,234,567');
    });

    test('leaves small numbers alone', () => {
        assert.strictEqual(formatBytes(42), '42');
    });
});

describe('versionCodeFor', () => {
    test('is monotonic across the ABI list', () => {
        const codes = ABI_ORDER.map((abi) => versionCodeFor(abi));
        assert.strictEqual(codes.length, new Set(codes).size);
        for (let index = 1; index < codes.length; index += 1) {
            assert.greater(codes[index], codes[index - 1]);
        }
    });
});
