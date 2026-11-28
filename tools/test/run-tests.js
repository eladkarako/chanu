#!/usr/bin/env node
'use strict';

/**
 * Runs the Chanu Node test suite.
 *
 *     node tools\test\run-tests.js
 *     node tools\test\run-tests.js -Tag static,unit
 *     node tools\test\run-tests.js -Filter version
 *     node tools\test\run-tests.js -List
 *     node tools\test\run-tests.js -RequireDevice
 *     node tools\test\run-tests.js -Build
 *
 * Tests live in `tools/test/suites/*.test.js`. Every test is registered with
 * the tiny harness in `tools/test/lib/harness.js`; this file only discovers,
 * filters, times and reports them.
 *
 * By default tests that need something unavailable (a release APK that has not
 * been built, or an adb device) are reported as skipped. Pass `-RequireDevice`
 * or `-RequireArtifacts` to turn those skips into failures, which is what CI
 * should use after `tools\__build.cmd`.
 */

const fs = require('node:fs');
const path = require('node:path');

const {
    REPO_ROOT,
    connectedDevice,
    ensureDir,
    parseCli,
    resolveAdb,
    runBatchTee,
    runMain,
    say,
    step,
} = require('../lib/common');
const { tests } = require('./lib/harness');

const options = parseCli(process.argv.slice(2), {
    Tag: { type: 'list', default: [] },
    Filter: { type: 'string', default: '' },
    List: { type: 'bool', default: false },
    RequireDevice: { type: 'bool', default: false },
    RequireArtifacts: { type: 'bool', default: false },
    Build: { type: 'bool', default: false },
    Json: { type: 'bool', default: false },
    LogFile: { type: 'string', default: path.join(REPO_ROOT, 'build', 'logs', 'node-tests.log') },
});

const suitesDir = path.join(__dirname, 'suites');
const reportDir = path.join(REPO_ROOT, 'build', 'reports', 'tests');

function loadSuites() {
    const files = fs.readdirSync(suitesDir)
        .filter((name) => name.endsWith('.test.js'))
        .sort();
    for (const file of files) {
        require(path.join(suitesDir, file));
    }
    return files;
}

function deviceAvailable() {
    try {
        const adb = resolveAdb();
        return Boolean(connectedDevice(adb));
    } catch {
        return false;
    }
}

function artifactsAvailable() {
    const release = path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'release');
    if (!fs.existsSync(release)) return false;
    return fs.readdirSync(release).some((name) => name.endsWith('.apk'));
}

function selectTests(all) {
    const tags = options.Tag.map((tag) => tag.toLowerCase()).filter(Boolean);
    const filter = options.Filter.toLowerCase();
    return all.filter((entry) => {
        if (tags.length > 0 && !tags.includes(entry.tag.toLowerCase())) return false;
        if (filter) {
            const haystack = `${entry.suite} ${entry.name}`.toLowerCase();
            if (!haystack.includes(filter)) return false;
        }
        return true;
    });
}

function indent(message) {
    return message.split('\n').map((line) => `    ${line}`).join('\n');
}

function withTimeout(promise, timeoutMs, label) {
    let timer;
    const timeout = new Promise((resolve, reject) => {
        timer = setTimeout(() => reject(new Error(`timed out after ${timeoutMs} ms (${label})`)), timeoutMs);
    });
    return Promise.race([promise, timeout]).finally(() => clearTimeout(timer));
}

async function execute(entry, haveDevice, haveArtifacts) {
    if (entry.skip) return { status: 'skipped', reason: entry.skip };

    if (entry.tag === 'device' && !haveDevice) {
        return { status: 'skipped', reason: 'no adb device (start the emulator or pass -RequireDevice)' };
    }
    if (entry.tag === 'build' && !haveArtifacts) {
        return { status: 'skipped', reason: 'no release APK (run tools\\__build.cmd or pass -Build)' };
    }

    const started = Date.now();
    try {
        await withTimeout(Promise.resolve().then(entry.fn), entry.timeoutMs, entry.name);
        return { status: 'passed', durationMs: Date.now() - started };
    } catch (error) {
        return {
            status: 'failed',
            durationMs: Date.now() - started,
            error: error && error.stack ? error.stack : String(error),
        };
    }
}

function writeReport(results, startedAt) {
    ensureDir(reportDir);
    const summary = {
        startedAt: new Date(startedAt).toISOString(),
        finishedAt: new Date().toISOString(),
        filters: { tags: options.Tag, filter: options.Filter },
        results: results.map((result) => ({
            suite: result.entry.suite,
            name: result.entry.name,
            tag: result.entry.tag,
            status: result.status,
            durationMs: result.durationMs || 0,
            reason: result.reason || null,
            error: result.error || null,
        })),
    };
    const file = path.join(reportDir, 'node-tests.json');
    fs.writeFileSync(file, `${JSON.stringify(summary, null, 2)}\n`);
    return file;
}

async function main() {
    const files = loadSuites();
    const selected = selectTests(tests);

    if (options.List) {
        for (const entry of selected) {
            say(`${entry.tag.padEnd(8)} ${entry.suite ? `${entry.suite} > ` : ''}${entry.name}`);
        }
        say('');
        say(`${selected.length} test(s) in ${files.length} suite file(s).`);
        return 0;
    }

    if (selected.length === 0) {
        step('No tests matched the filters.');
        return 1;
    }

    if (options.Build) {
        step('Building debug and release APKs before the suite...');
        await runBatchTee(
            path.join(REPO_ROOT, 'tools', '__build.cmd'),
            ['-Tasks', 'assembleDebug,assembleRelease'],
            { logFile: options.LogFile },
        );
    }

    const haveDevice = deviceAvailable();
    const haveArtifacts = artifactsAvailable();

    step(`Node test suite: ${selected.length} test(s) from ${files.length} file(s)`);
    step(`Device: ${haveDevice ? 'connected' : 'not connected'}; release APKs: ${haveArtifacts ? 'present' : 'missing'}`);
    say('');

    const startedAt = Date.now();
    const results = [];
    let passed = 0;
    let failed = 0;
    let skipped = 0;

    for (const entry of selected) {
        const label = `${entry.suite ? `${entry.suite} > ` : ''}${entry.name}`;
        const result = await execute(entry, haveDevice, haveArtifacts);
        results.push({ entry, ...result });

        if (result.status === 'passed') {
            passed += 1;
            say(`[PASS] ${label} (${result.durationMs} ms)`);
        } else if (result.status === 'skipped') {
            skipped += 1;
            say(`[SKIP] ${label} - ${result.reason}`);
        } else {
            failed += 1;
            say(`[FAIL] ${label} (${result.durationMs} ms)`);
            say(indent(result.error || 'unknown error'));
        }
    }

    const elapsed = Date.now() - startedAt;
    const reportFile = writeReport(results, startedAt);

    say('');
    step(`Summary: ${passed} passed, ${failed} failed, ${skipped} skipped in ${elapsed} ms`);
    step(`Report: ${reportFile}`);

    if (options.RequireDevice && !haveDevice) {
        step('FAIL: -RequireDevice was set but no device is connected.');
        return 1;
    }
    if (options.RequireArtifacts && !haveArtifacts) {
        step('FAIL: -RequireArtifacts was set but no release APK exists.');
        return 1;
    }
    return failed === 0 ? 0 : 1;
}

runMain(main);
