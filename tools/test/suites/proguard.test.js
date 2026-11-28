'use strict';

/**
 * Guards the release keep rules.
 *
 * The release APK crashed on launch because R8 removed the no-arg constructors
 * that the vendored pull-to-refresh library resolves by reflection. These tests
 * pin both the readability rules and the specific keep rules that fixed it.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

const rules = fs.readFileSync(path.join(REPO_ROOT, 'app', 'proguard-rules.pro'), 'utf8');

describe('proguard-rules.pro readability', () => {
    test('keeps original class and member names', () => {
        assert.includes(rules, '-dontobfuscate');
    });

    test('keeps signatures, nested classes and exceptions', () => {
        for (const attribute of ['Signature', 'InnerClasses', 'EnclosingMethod', 'Exceptions']) {
            assert.includes(rules, attribute);
        }
    });

    test('keeps source file and line number attributes', () => {
        assert.includes(rules, 'SourceFile');
        assert.includes(rules, 'LineNumberTable');
    });

    test('keeps JNI member names', () => {
        assert.includes(rules, 'native <methods>');
    });
});

describe('removed pull-to-refresh library', () => {
    test('no keep rules remain for the deleted vendored library', () => {
        assert.notIncludes(rules, 'uk.co.senab.actionbarpulltorefresh');
    });

    test('the app sources no longer import the old attacher', () => {
        const root = path.join(REPO_ROOT, 'app', 'src', 'main', 'java');
        const offenders = [];
        const walk = (directory) => {
            for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
                const full = path.join(directory, entry.name);
                if (entry.isDirectory()) walk(full);
                else if (entry.name.endsWith('.java')) {
                    const text = fs.readFileSync(full, 'utf8');
                    if (text.includes('uk.co.senab.actionbarpulltorefresh')) offenders.push(full);
                }
            }
        };
        walk(root);
        assert.deepEqual(offenders, [], `old library still imported by: ${offenders.join(', ')}`);
    });

    test('BoardActivity uses SwipeRefreshLayout instead of the decor-view attacher', () => {
        const board = fs.readFileSync(path.join(
            REPO_ROOT, 'app', 'src', 'main', 'java',
            'com', 'karako', 'chanu', 'activity', 'BoardActivity.java',
        ), 'utf8');
        assert.includes(board, 'androidx.swiperefreshlayout.widget.SwipeRefreshLayout');
        assert.includes(board, 'R.id.swipe_refresh');
        assert.notIncludes(board, 'PullToRefreshAttacher');
    });
});

describe('library keep rules', () => {
    test('keeps Jackson model binding', () => {
        assert.includes(rules, '-keep class com.fasterxml.jackson.** { *; }');
        assert.includes(rules, '-dontwarn com.fasterxml.jackson.**');
    });

    test('keeps the bundled Cronet classes', () => {
        assert.includes(rules, '-keep class org.chromium.net.** { *; }');
    });

    test('keeps Glide modules and image header parsers', () => {
        assert.includes(rules, 'com.bumptech.glide.module.GlideModule');
        assert.includes(rules, 'com.bumptech.glide.module.AppGlideModule');
        assert.includes(rules, 'com.bumptech.glide.load.ImageHeaderParser$**');
    });

    test('keeps serialized model fields for the caches', () => {
        assert.includes(rules, 'java.io.Serializable');
        assert.includes(rules, 'serialVersionUID');
    });

    test('suppresses warnings from the optional TLS providers', () => {
        for (const token of ['okhttp3.**', 'okio.**', 'org.conscrypt.**', 'org.bouncycastle.**', 'org.openjsse.**']) {
            assert.includes(rules, `-dontwarn ${token}`);
        }
    });
});
