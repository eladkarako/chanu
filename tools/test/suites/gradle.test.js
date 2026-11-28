'use strict';

/**
 * Slow tests that hand control to Gradle.
 *
 * The JVM suite runs anywhere; the instrumented suite needs a device and is
 * therefore tagged `device`. Both write a live log to build/logs so a failure
 * can be diagnosed without re-running with a different console.
 */

const path = require('node:path');

const { REPO_ROOT, runBatchTee } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

const LOG = path.join(REPO_ROOT, 'build', 'logs', 'node-gradle-tests.log');

describe('gradle test suites', () => {
    test('JVM unit tests pass', { tag: 'gradle', timeoutMs: 15 * 60 * 1000 }, async () => {
        const result = await runBatchTee(
            path.join(REPO_ROOT, 'tools', 'run-unit-tests.bat'),
            [],
            { logFile: LOG, quiet: true },
        );
        assert.strictEqual(result.status, 0, `run-unit-tests.bat failed; see ${LOG}`);
    });

    test('instrumented tests pass on the connected device', { tag: 'device', timeoutMs: 20 * 60 * 1000 }, async () => {
        const result = await runBatchTee(
            path.join(REPO_ROOT, 'tools', 'run-instrumented-tests.bat'),
            [],
            { logFile: LOG, quiet: true },
        );
        assert.strictEqual(result.status, 0, `run-instrumented-tests.bat failed; see ${LOG}`);
    });
});
