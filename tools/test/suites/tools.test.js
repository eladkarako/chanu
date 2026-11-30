'use strict';

/**
 * Tests for the Node tooling itself: process helpers, filesystem helpers and
 * a syntax check over every script so a typo cannot hide in an unused tool.
 */

const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const {
    REPO_ROOT,
    ensureDir,
    isFile,
    run,
    sleep,
    waitFor,
    waitUntilGone,
    which,
} = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

function walk(directory, files = []) {
    for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        if (entry.name === 'node_modules') continue;
        const full = path.join(directory, entry.name);
        if (entry.isDirectory()) walk(full, files);
        else if (entry.name.endsWith('.js')) files.push(full);
    }
    return files;
}

describe('process helpers', () => {
    test('run returns stdout for a successful command', () => {
        const result = run(process.execPath, ['-e', 'process.stdout.write("ok")']);
        assert.strictEqual(result.status, 0);
        assert.strictEqual(result.stdout, 'ok');
    });

    test('run throws on a non-zero exit by default', () => {
        assert.throws(() => run(process.execPath, ['-e', 'process.exit(3)']), /failed \(3\)/);
    });

    test('run can return a failure when allowFailure is set', () => {
        const result = run(process.execPath, ['-e', 'process.stderr.write("boom"); process.exit(2)'], {
            allowFailure: true,
        });
        assert.strictEqual(result.status, 2);
        assert.includes(result.stderr, 'boom');
    });
});

describe('filesystem helpers', () => {
    test('ensureDir creates nested directories', () => {
        const directory = path.join(REPO_ROOT, 'build', 'reports', 'tests', 'tmp-check');
        ensureDir(directory);
        assert.ok(fs.statSync(directory).isDirectory());
        fs.rmdirSync(directory);
    });

    test('isFile distinguishes files from directories', () => {
        assert.ok(isFile(path.join(REPO_ROOT, 'version.txt')));
        assert.notOk(isFile(path.join(REPO_ROOT, 'tools')));
        assert.notOk(isFile(path.join(REPO_ROOT, 'does-not-exist')));
    });

    test('which finds node on PATH', () => {
        assert.ok(which('node'), 'node should be on PATH');
    });
});

describe('wait helpers', () => {
    test('waitFor returns the first truthy value', () => {
        let attempts = 0;
        const value = waitFor(() => {
            attempts += 1;
            return attempts >= 3 ? 'ready' : null;
        }, { timeoutMs: 2000, intervalMs: 10 });
        assert.strictEqual(value, 'ready');
        assert.strictEqual(attempts, 3);
    });

    test('waitFor times out with a label', () => {
        assert.throws(
            () => waitFor(() => null, { timeoutMs: 50, intervalMs: 10, label: 'never' }),
            /Timed out waiting for never/,
        );
    });

    test('waitUntilGone returns false when the value never disappears', () => {
        assert.strictEqual(waitUntilGone(() => true, { timeoutMs: 50, intervalMs: 10 }), false);
    });

    test('sleep blocks for at least the requested time', () => {
        const started = Date.now();
        sleep(30);
        assert.greaterOrEqual(Date.now() - started, 25);
    });
});

describe('script syntax', () => {
    const scripts = [
        ...walk(path.join(REPO_ROOT, 'tools')),
        ...walk(path.join(REPO_ROOT, 'buildSrc')).filter((file) => file.endsWith('.js')),
    ];

    test('every tools JavaScript file parses', () => {
        assert.greater(scripts.length, 10, 'expected the tools scripts');
        for (const file of scripts) {
            const source = fs.readFileSync(file, 'utf8');
            try {
                // Same V8 parser as `node --check`, without spawning a child per
                // file (which intermittently deadlocks on Windows).
                new vm.Script(source, { filename: file });
            } catch (error) {
                assert.ok(false,
                    `${path.relative(REPO_ROOT, file)} has a syntax error:\n${error.message}`);
            }
        }
    });
});
