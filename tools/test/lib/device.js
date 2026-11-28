'use strict';

/**
 * Small adb helpers for the device integration suite.
 */

const fs = require('node:fs');

const {
    connectedDevice,
    deviceAbi,
    releaseApk,
    resolveAdb,
    run,
    sleep,
    waitFor,
} = require('../../lib/common');

function adb() {
    return resolveAdb();
}

function serial() {
    const device = connectedDevice(adb());
    if (!device) throw new Error('No adb device is connected.');
    return device;
}

function shell(args, options = {}) {
    return run(adb(), ['-s', serial(), 'shell', ...args], options).stdout;
}

function shellText(args) {
    return shell(args).replace(/\r/g, '').trim();
}

function install(apk) {
    if (!fs.existsSync(apk)) throw new Error(`APK not found: ${apk}`);
    const result = run(adb(), ['-s', serial(), 'install', '-r', '-d', apk], { allowFailure: true });
    const output = `${result.stdout}\n${result.stderr}`;
    if (result.status !== 0 || !/Success/i.test(output)) {
        throw new Error(`adb install failed for ${apk}:\n${output.trim()}`);
    }
    return output.trim();
}

function uninstall(pkg) {
    return run(adb(), ['-s', serial(), 'uninstall', pkg], { allowFailure: true });
}

function forceStop(pkg) {
    return run(adb(), ['-s', serial(), 'shell', 'am', 'force-stop', pkg], { allowFailure: true });
}

function clearLogcat() {
    run(adb(), ['-s', serial(), 'logcat', '-c'], { allowFailure: true });
}

function logcat(lines = 400) {
    return run(adb(), ['-s', serial(), 'logcat', '-d', '-v', 'brief', '-t', String(lines)], {
        allowFailure: true,
    }).stdout;
}

function launch(pkg, activity, dataUri) {
    const args = ['-s', serial(), 'shell', 'am', 'start', '-W', '-n', `${pkg}/${activity}`];
    if (dataUri) args.push('-a', 'android.intent.action.VIEW', '-d', dataUri);
    const result = run(adb(), args, { allowFailure: true });
    const output = `${result.stdout}\n${result.stderr}`;
    if (/Error|Exception/i.test(output) && !/Warning/i.test(output)) {
        throw new Error(`am start failed:\n${output.trim()}`);
    }
    return output;
}

function pidOf(pkg) {
    const output = shell(['pidof', pkg], { allowFailure: true });
    return output.trim() || null;
}

function topActivity() {
    const output = shell(['dumpsys', 'activity', 'activities'], { allowFailure: true });
    const match = /topResumedActivity=ActivityRecord\{\S+\s+\S+\s+(\S+)/.exec(output)
        || /mResumedActivity: ActivityRecord\{\S+\s+\S+\s+(\S+)/.exec(output);
    return match ? match[1] : null;
}

function waitForTopActivity(expected, timeoutMs = 20_000) {
    return waitFor(() => {
        const top = topActivity();
        return top && top.includes(expected) ? top : null;
    }, { timeoutMs, intervalMs: 400, label: `top activity ${expected}` });
}

function waitForProcess(pkg, timeoutMs = 20_000) {
    return waitFor(() => pidOf(pkg), { timeoutMs, intervalMs: 300, label: `process ${pkg}` });
}

/** Returns the first connected device serial or null, without throwing. */
function deviceOrNull() {
    try {
        return connectedDevice(adb());
    } catch {
        return null;
    }
}

function abiOrNull() {
    try {
        return deviceAbi(adb());
    } catch {
        return null;
    }
}

function releaseApkForDevice() {
    const abi = abiOrNull();
    if (!abi) return releaseApk('universal');
    const candidate = releaseApk(abi);
    return fs.existsSync(candidate) ? candidate : releaseApk('universal');
}

function packageVersion(pkg) {
    const output = shell(['dumpsys', 'package', pkg], { allowFailure: true });
    const match = /versionName=([^\s]+)/.exec(output);
    const code = /versionCode=(\d+)/.exec(output);
    return {
        versionName: match ? match[1] : null,
        versionCode: code ? Number(code[1]) : null,
    };
}

function sleepSeconds(seconds) {
    sleep(seconds * 1000);
}

// ---------------------------------------------------------------------------
// UI automation helpers
// ---------------------------------------------------------------------------

function tap(x, y) {
    shell(['input', 'tap', String(Math.round(x)), String(Math.round(y))]);
}

function pressBack() {
    shell(['input', 'keyevent', '4']);
}

/** Dumps the current window hierarchy and returns the raw XML. */
function dumpUi() {
    shell(['uiautomator', 'dump', '/sdcard/window.xml'], { allowFailure: true });
    return shell(['cat', '/sdcard/window.xml'], { allowFailure: true });
}

function escapeRegExp(value) {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function boundsForAttribute(xml, attribute, value) {
    const pattern = new RegExp(
        `<node\\b[^>]*${attribute}="${escapeRegExp(value)}"[^>]*bounds="\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]"`,
    );
    const match = pattern.exec(xml);
    if (!match) return null;
    const [x1, y1, x2, y2] = match.slice(1).map(Number);
    return { x1, y1, x2, y2, x: Math.round((x1 + x2) / 2), y: Math.round((y1 + y2) / 2) };
}

function textBounds(xml, text) {
    return boundsForAttribute(xml, 'text', text);
}

function contentDescBounds(xml, description) {
    return boundsForAttribute(xml, 'content-desc', description);
}

function tapText(text) {
    const bounds = textBounds(dumpUi(), text);
    if (!bounds) throw new Error(`Could not find UI text: ${text}`);
    tap(bounds.x, bounds.y);
    return bounds;
}

function tapContentDesc(description) {
    const bounds = contentDescBounds(dumpUi(), description);
    if (!bounds) throw new Error(`Could not find UI content description: ${description}`);
    tap(bounds.x, bounds.y);
    return bounds;
}

function waitForText(text, timeoutMs = 15_000) {
    return waitFor(() => {
        const xml = dumpUi();
        return textBounds(xml, text) ? xml : null;
    }, { timeoutMs, intervalMs: 500, label: `UI text "${text}"` });
}

function waitForAnyText(texts, timeoutMs = 15_000) {
    return waitFor(() => {
        const xml = dumpUi();
        return texts.some((text) => textBounds(xml, text)) ? xml : null;
    }, { timeoutMs, intervalMs: 500, label: `one of ${texts.map((text) => `"${text}"`).join(', ')}` });
}

function waitForNoText(text, timeoutMs = 15_000) {
    return waitFor(() => {
        const xml = dumpUi();
        return textBounds(xml, text) ? null : xml;
    }, { timeoutMs, intervalMs: 500, label: `UI text "${text}" to disappear` });
}

module.exports = {
    abiOrNull,
    adb,
    clearLogcat,
    contentDescBounds,
    deviceOrNull,
    dumpUi,
    forceStop,
    install,
    launch,
    logcat,
    packageVersion,
    pidOf,
    pressBack,
    releaseApkForDevice,
    serial,
    shell,
    shellText,
    sleepSeconds,
    tap,
    tapContentDesc,
    tapText,
    textBounds,
    topActivity,
    uninstall,
    waitForAnyText,
    waitForNoText,
    waitForProcess,
    waitForText,
    waitForTopActivity,
};
