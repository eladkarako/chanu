#!/usr/bin/env node
'use strict';

/**
 * Stops Gradle, kills leftover Java processes and removes every cache Gradle
 * can reuse, then leaves the tree ready for a clean build.
 *
 * The project `build` folder is not removed as a whole: only generated output
 * (`build/app`, `build/release`, `build/reports`, `build/generated`) and the
 * Gradle/Kotlin caches are removed, so logs and downloaded tools survive.
 * The log lives in `build/logs/__clean_hard.log`.
 *
 *     tools\__clean_hard.cmd
 *     node tools\__clean_hard.js
 */

const fs = require('node:fs');
const path = require('node:path');

const {
    REPO_ROOT,
    ensureDir,
    run,
    runBatch,
    runMain,
    say,
    sleep,
    step,
} = require('./lib/common');

const LOG_DIR = path.join(REPO_ROOT, 'build', 'logs');
const LOG = path.join(LOG_DIR, '__clean_hard.log');

function timestamp() {
    const now = new Date();
    const pad = (value) => String(value).padStart(2, '0');
    return `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}`
        + `-${pad(now.getHours())}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
}

function remove(target) {
    const relative = path.relative(REPO_ROOT, target) || target;
    try {
        fs.rmSync(target, { recursive: true, force: true, maxRetries: 3, retryDelay: 300 });
        say(`  removed ${relative}`);
    } catch (error) {
        say(`  skipped ${relative} (${error.code || error.message})`);
    }
}

function stopJava() {
    for (const image of ['java.exe', 'javaw.exe']) {
        run('taskkill.exe', ['/F', '/IM', image, '/T'], { allowFailure: true });
    }
}

runMain(async () => {
    ensureDir(LOG_DIR);
    const lines = [];
    const log = (message) => {
        lines.push(message);
        say(message);
    };

    log(`=== ${new Date().toISOString()} clean_hard ${timestamp()}`);

    step('Stopping the Gradle daemon...');
    runBatch('gradlew.bat', ['--stop'], { allowFailure: true });
    sleep(3000);

    step('Closing leftover Java processes...');
    stopJava();
    sleep(2000);

    step('Removing generated output and caches...');
    const targets = [
        path.join(REPO_ROOT, 'build', 'app'),
        path.join(REPO_ROOT, 'build', 'release'),
        path.join(REPO_ROOT, 'build', 'reports'),
        path.join(REPO_ROOT, 'build', 'generated'),
        path.join(REPO_ROOT, 'build', 'intermediates'),
        path.join(REPO_ROOT, 'build', 'tmp'),
        path.join(REPO_ROOT, 'app', 'build'),
        path.join(REPO_ROOT, 'buildSrc', 'build'),
        path.join(REPO_ROOT, 'buildSrc', '.gradle'),
        path.join(REPO_ROOT, 'libs', 'pulltorefresh', 'build'),
        path.join(REPO_ROOT, '.gradle'),
        path.join(REPO_ROOT, '.kotlin'),
    ];
    for (const target of targets) remove(target);

    log('Clean-up finished.');
    fs.writeFileSync(LOG, `${lines.join('\r\n')}\r\n`, 'utf8');
    say('');
    step(`Done. Log: ${LOG}`);
    return 0;
});
