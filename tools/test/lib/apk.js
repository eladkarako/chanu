'use strict';

/**
 * APK inspection helpers built on the Android build-tools that the project
 * already requires (aapt, dexdump, apksigner) and the JDK's `jar`.
 *
 * Everything here is synchronous and cached per APK path, so a suite can make
 * several assertions against the same artifact without re-reading 17 MB.
 */

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { REPO_ROOT, isFile, resolveSdk, run, which } = require('../../lib/common');

const cache = new Map();

function buildToolsDir() {
    const sdk = resolveSdk();
    const root = path.join(sdk, 'build-tools');
    const versions = fs.readdirSync(root)
        .filter((name) => fs.existsSync(path.join(root, name, 'aapt.exe')))
        .sort((a, b) => {
            const left = a.split('.').map(Number);
            const right = b.split('.').map(Number);
            for (let index = 0; index < Math.max(left.length, right.length); index += 1) {
                const x = left[index] || 0;
                const y = right[index] || 0;
                if (x !== y) return y - x;
            }
            return 0;
        });
    if (versions.length === 0) throw new Error(`No build-tools with aapt.exe under ${root}`);
    return path.join(root, versions[0]);
}

function tool(name) {
    const candidate = path.join(buildToolsDir(), name);
    if (fs.existsSync(candidate)) return candidate;
    const onPath = which(name.replace(/\.(exe|bat)$/i, ''));
    if (onPath) return onPath;
    throw new Error(`${name} was not found in build-tools or on PATH.`);
}

function cached(key, factory) {
    if (!cache.has(key)) cache.set(key, factory());
    return cache.get(key);
}

function requireApk(apk) {
    if (!isFile(apk)) {
        throw new Error(`APK not found: ${apk}\nRun tools\\__build.cmd first.`);
    }
}

function readBadging(apk) {
    requireApk(apk);
    return cached(`badging:${apk}`, () => {
        const output = run(tool('aapt.exe'), ['dump', 'badging', apk]).stdout;
        return parseBadging(output);
    });
}

function parseBadging(text) {
    const result = {
        package: {},
        sdkVersion: null,
        targetSdkVersion: null,
        permissions: [],
        features: [],
        nativeCode: [],
        locales: [],
        launchableActivity: null,
        applicationLabel: null,
        raw: text,
    };

    for (const line of text.split(/\r?\n/)) {
        if (line.startsWith('package:')) {
            result.package.name = matchValue(line, 'name');
            result.package.versionCode = Number(matchValue(line, 'versionCode'));
            result.package.versionName = matchValue(line, 'versionName');
            result.package.compileSdkVersion = Number(matchValue(line, 'compileSdkVersion'));
        } else if (line.startsWith('sdkVersion:')) {
            result.sdkVersion = Number(line.slice('sdkVersion:'.length).replace(/'/g, '').trim());
        } else if (line.startsWith('targetSdkVersion:')) {
            result.targetSdkVersion = Number(line.slice('targetSdkVersion:'.length).replace(/'/g, '').trim());
        } else if (line.startsWith('uses-permission:')) {
            result.permissions.push({
                name: matchValue(line, 'name'),
                maxSdkVersion: line.includes('maxSdkVersion')
                    ? Number(matchValue(line, 'maxSdkVersion'))
                    : null,
            });
        } else if (line.startsWith('uses-feature:')) {
            result.features.push(line.slice('uses-feature:'.length).trim());
        } else if (line.startsWith('native-code:')) {
            for (const abi of line.match(/'([^']+)'/g) || []) {
                result.nativeCode.push(abi.replace(/'/g, ''));
            }
        } else if (line.startsWith('locales:')) {
            for (const locale of line.match(/'([^']+)'/g) || []) {
                const value = locale.replace(/'/g, '');
                if (value !== '--_--') result.locales.push(value);
            }
        } else if (line.startsWith('launchable-activity:')) {
            result.launchableActivity = matchValue(line, 'name');
        } else if (line.startsWith('application-label:')) {
            result.applicationLabel = line.slice('application-label:'.length).replace(/'/g, '').trim();
        }
    }

    return result;
}

function matchValue(line, key) {
    const match = new RegExp(`${key}='([^']*)'`).exec(line);
    return match ? match[1] : null;
}

function readEntries(apk) {
    requireApk(apk);
    return cached(`entries:${apk}`, () => {
        const output = run(tool('aapt.exe'), ['list', apk]).stdout;
        return output.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
    });
}

function readSignature(apk) {
    requireApk(apk);
    return cached(`signature:${apk}`, () => {
        const signer = tool('apksigner.bat');
        const output = run(process.env.COMSPEC || 'cmd.exe', [
            '/d', '/c', signer, 'verify', '--verbose', '--print-certs', apk,
        ], { allowFailure: true });
        const text = `${output.stdout}\n${output.stderr}`;
        const schemes = [];
        if (/Verified using v1 scheme \(JAR signing\): true/.test(text)) schemes.push('v1');
        if (/Verified using v2 scheme \(APK Signature Scheme v2\): true/.test(text)) schemes.push('v2');
        if (/Verified using v3 scheme \(APK Signature Scheme v3\): true/.test(text)) schemes.push('v3');
        if (/Verified using v4 scheme \(APK Signature Scheme v4\): true/.test(text)) schemes.push('v4');
        return {
            ok: output.status === 0 && /\bVerifies\b/.test(text),
            schemes,
            signer: (/Signer #1 certificate DN:\s*(.+)/.exec(text) || [])[1]?.trim() || null,
            raw: text,
        };
    });
}

function tempDir(prefix) {
    return fs.mkdtempSync(path.join(os.tmpdir(), prefix));
}

/** Extracts `entry` from the APK into a temp directory and returns its path. */
function extractEntry(apk, entry) {
    requireApk(apk);
    const key = `entry:${apk}:${entry}`;
    return cached(key, () => {
        const directory = tempDir('chanu-apk-');
        const result = run(which('jar') || 'jar', ['xf', path.resolve(apk), entry], {
            cwd: directory,
            allowFailure: true,
        });
        const extracted = path.join(directory, entry);
        if (!fs.existsSync(extracted)) {
            throw new Error(`Could not extract ${entry} from ${apk}: ${result.stderr || result.stdout}`);
        }
        return extracted;
    });
}

/**
 * Returns the class descriptors (`Lcom/karako/chanu/Foo;`) found in every
 * classes*.dex of the APK. Useful for proving that a keep rule survived R8.
 */
function readDexClasses(apk) {
    requireApk(apk);
    return cached(`dex:${apk}`, () => {
        const classes = new Set();
        for (const match of readDexText(apk).matchAll(/Class descriptor\s*:\s*'(L[^']+)'/g)) {
            classes.add(match[1]);
        }
        return classes;
    });
}

/** Returns the raw `dexdump` output for every classes*.dex in the APK. */
function readDexText(apk) {
    requireApk(apk);
    return cached(`dextext:${apk}`, () => {
        const dexEntries = readEntries(apk).filter((entry) => /^classes\d*\.dex$/.test(entry));
        const parts = [];
        for (const entry of dexEntries) {
            const dex = extractEntry(apk, entry);
            parts.push(run(tool('dexdump.exe'), [dex], { allowFailure: true }).stdout);
        }
        return parts.join('\n');
    });
}

/** Returns the compiled AndroidManifest.xml as text (`aapt2 dump xmltree`). */
function readManifestTree(apk) {
    requireApk(apk);
    return cached(`manifest:${apk}`, () => {
        const output = run(tool('aapt2.exe'), ['dump', 'xmltree', '--file', 'AndroidManifest.xml', apk], {
            allowFailure: true,
        });
        return `${output.stdout}\n${output.stderr}`;
    });
}

/** Reads a small text resource from the APK (e.g. res/xml/locales_config.xml). */
function readTextResource(apk, entry) {
    const file = extractEntry(apk, entry);
    return fs.readFileSync(file, 'utf8');
}

/** Parses `version.txt` the same way the Gradle build does. */
function readVersionFile() {
    return fs.readFileSync(path.join(REPO_ROOT, 'version.txt'), 'utf8').trim();
}

function parseVersion(version) {
    const match = /^(\d+)\.(\d+)\.(\d+)$/.exec(version);
    if (!match) throw new Error(`version.txt must be major.minor.patch, got '${version}'.`);
    return {
        major: Number(match[1]),
        minor: Number(match[2]),
        patch: Number(match[3]),
        base: Number(match[1]) * 10_000 + Number(match[2]) * 100 + Number(match[3]),
    };
}

module.exports = {
    buildToolsDir,
    extractEntry,
    parseBadging,
    parseVersion,
    readBadging,
    readDexClasses,
    readDexText,
    readEntries,
    readManifestTree,
    readSignature,
    readTextResource,
    readVersionFile,
    requireApk,
    tool,
};
