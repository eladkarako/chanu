'use strict';

/**
 * Version and version-code rules shared by Gradle, the Node tools and the APK.
 *
 * The scheme is:
 *   base = major * 10000 + minor * 100 + patch
 *   code = base * 10 + abiSuffix
 *
 * A mistake here ships an APK that cannot be installed over the previous one,
 * so these checks are deliberately strict.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT, readVersion, versionCodeFor } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');
const { parseVersion, readVersionFile } = require('../lib/apk');

const SUFFIXES = {
    universal: 0,
    'armeabi-v7a': 1,
    'arm64-v8a': 2,
    x86: 3,
    x86_64: 4,
};

describe('version.txt', () => {
    test('has three non-negative numeric parts', () => {
        const version = readVersionFile();
        assert.match(version, /^\d+\.\d+\.\d+$/, `unexpected version '${version}'`);
    });

    test('minor and patch fit the two-digit fields used by the scheme', () => {
        const { minor, patch } = parseVersion(readVersionFile());
        assert.greaterOrEqual(minor, 0);
        assert.less(minor, 100);
        assert.greaterOrEqual(patch, 0);
        assert.less(patch, 100);
    });

    test('base code is major*10000 + minor*100 + patch', () => {
        const version = readVersionFile();
        const parsed = parseVersion(version);
        assert.strictEqual(parsed.base, parsed.major * 10_000 + parsed.minor * 100 + parsed.patch);
        assert.greater(parsed.base, 0, 'base code must be positive');
    });

    test('Node and Gradle read the same file', () => {
        assert.strictEqual(readVersion(), readVersionFile());
        const gradle = fs.readFileSync(path.join(REPO_ROOT, 'app', 'build.gradle.kts'), 'utf8');
        assert.includes(gradle, 'rootProject.file("version.txt")');
    });
});

describe('version codes', () => {
    test('every ABI has a distinct code', () => {
        const codes = Object.keys(SUFFIXES).map((abi) => versionCodeFor(abi));
        assert.strictEqual(new Set(codes).size, codes.length, `duplicate codes: ${codes.join(', ')}`);
    });

    test('codes follow base*10 + suffix', () => {
        const base = parseVersion(readVersionFile()).base;
        for (const [abi, suffix] of Object.entries(SUFFIXES)) {
            assert.strictEqual(versionCodeFor(abi), base * 10 + suffix, `wrong code for ${abi}`);
        }
    });

    test('universal is lower than every split', () => {
        const universal = versionCodeFor('universal');
        for (const abi of ['armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64']) {
            assert.less(universal, versionCodeFor(abi), `${abi} must sort above universal`);
        }
    });

    test('ABI order matches the suffix order', () => {
        const ordered = ['armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64'].map((abi) => versionCodeFor(abi));
        for (let index = 1; index < ordered.length; index += 1) {
            assert.less(ordered[index - 1], ordered[index], 'suffix order must increase');
        }
    });

    test('rejects an unknown ABI', () => {
        assert.throws(() => versionCodeFor('mips'), /Unknown ABI/);
    });

    test('Gradle abiCodes map matches the Node suffixes', () => {
        const gradle = fs.readFileSync(path.join(REPO_ROOT, 'app', 'build.gradle.kts'), 'utf8');
        const block = /val abiCodes = mapOf\(([\s\S]*?)\)/.exec(gradle);
        assert.ok(block, 'abiCodes map not found in app/build.gradle.kts');
        const entries = [...block[1].matchAll(/"([^"]+)" to (\d+)/g)]
            .map((match) => [match[1], Number(match[2])]);
        const expected = { ...SUFFIXES };
        delete expected.universal;
        assert.deepEqual(Object.fromEntries(entries), expected);
        assert.includes(gradle, 'val universalCode = 0');
    });
});
