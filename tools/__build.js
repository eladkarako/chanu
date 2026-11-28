#!/usr/bin/env node
'use strict';

/**
 * Clean release build with a log, mirroring the PDFr workflow that inspired
 * this project.
 *
 * Stops the Gradle daemon first and kills leftover Java processes, because a
 * low-RAM machine cannot afford the daemon and a fresh R8 build at the same
 * time. The log lives in `build/logs/__build.log`.
 *
 *     tools\__build.cmd
 *     node tools\__build.js
 *     node tools\__build.js -Tasks assembleDebug
 */

const fs = require('node:fs');
const path = require('node:path');

const {
    REPO_ROOT,
    ensureDir,
    parseCli,
    run,
    runBatch,
    runBatchTee,
    runMain,
    say,
    sleep,
    step,
} = require('./lib/common');

function stopJava() {
    for (const image of ['java.exe', 'javaw.exe']) {
        run('taskkill.exe', ['/F', '/IM', image, '/T'], { allowFailure: true });
    }
}

runMain(async () => {
    const options = parseCli(process.argv.slice(2), {
        Tasks: { type: 'list', default: ['clean', 'assembleRelease'] },
        KeepDaemon: { type: 'bool', default: false },
    });

    const logDir = ensureDir(path.join(REPO_ROOT, 'build', 'logs'));
    const log = path.join(logDir, '__build.log');
    fs.writeFileSync(log, '');

    if (!options.KeepDaemon) {
        step('Stopping the Gradle daemon...');
        runBatch('gradlew.bat', ['--stop'], { allowFailure: true });
        sleep(3000);
        step('Closing leftover Java processes...');
        stopJava();
        sleep(1500);
    }

    const tasks = options.Tasks.length ? options.Tasks : ['clean', 'assembleRelease'];
    step(`Running: gradlew ${tasks.join(' ')}`);

    const result = await runBatchTee(
        'gradlew.bat',
        [...tasks, '--console=plain'],
        { logFile: log, allowFailure: true },
    );

    if (!options.KeepDaemon) {
        sleep(1500);
        step('Stopping the Gradle daemon...');
        runBatch('gradlew.bat', ['--stop'], { allowFailure: true });
        sleep(3000);
        stopJava();
    }

    if (result.status !== 0) {
        throw new Error(`Gradle failed with exit code ${result.status}. See ${log}`);
    }

    say('');
    step('Build finished.');
    say(`       Log:     ${log}`);
    say(`       Output:  ${path.join(REPO_ROOT, 'build', 'app', 'outputs', 'apk', 'release')}`);
    say(`       Mirror:  ${path.join(REPO_ROOT, 'build', 'release')}`);
    return 0;
});
