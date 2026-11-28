#!/usr/bin/env node
'use strict';

/**
 * Creates (or verifies) the release keystore described by keystore.properties.
 *
 * This is the Chanu version of the original helper: it resolves paths from the
 * repository root, so it works when launched from tools\ or from the root, and
 * it finds keytool through JAVA_HOME or PATH instead of a hard-coded JDK path.
 *
 *     tools\__keystore_generate.cmd
 *     node tools\__keystore_generate.js
 *
 * Never commit keystore.properties or the .jks file.
 */

const fs = require('node:fs');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const REPO_ROOT = path.resolve(__dirname, '..');
const PROPERTIES_FILE = path.join(REPO_ROOT, 'keystore.properties');

function readProperties(file) {
    const content = fs.readFileSync(file, 'utf8');
    const properties = {};
    for (const match of content.matchAll(/^([^=]+)\s*=\s*([^\r\n]*)/gm)) {
        properties[match[1].trim()] = match[2].trim();
    }
    return properties;
}

function findKeytool() {
    if (process.env.JAVA_HOME) {
        const candidate = path.join(process.env.JAVA_HOME, 'bin', 'keytool.exe');
        if (fs.existsSync(candidate)) return candidate;
    }
    const result = spawnSync('where.exe', ['keytool.exe'], { encoding: 'utf8', windowsHide: true });
    if (result.status === 0) {
        const first = result.stdout.split(/\r?\n/).map((line) => line.trim()).find(Boolean);
        if (first) return first;
    }
    return null;
}

function runKeytool(keytool, args, env) {
    const result = spawnSync(keytool, args, {
        cwd: REPO_ROOT,
        env: { ...process.env, ...env },
        encoding: 'utf8',
        windowsHide: true,
        timeout: 60_000,
    });
    if (result.error) throw result.error;
    if (result.stdout) process.stdout.write(result.stdout);
    if (result.stderr) process.stderr.write(result.stderr);
    return result.status ?? 1;
}

function main() {
    if (!fs.existsSync(PROPERTIES_FILE)) {
        console.error(`[Chanu] ERROR: ${PROPERTIES_FILE} not found.`);
        console.error('        Copy keystore.properties.demo to keystore.properties first.');
        return 1;
    }

    const properties = readProperties(PROPERTIES_FILE);
    console.log(JSON.stringify(properties, null, 2));

    for (const key of ['storeFile', 'storePassword', 'keyAlias', 'keyPassword']) {
        if (!properties[key]) {
            console.error(`[Chanu] ERROR: '${key}' is missing from keystore.properties.`);
            return 1;
        }
    }

    const storeFile = path.resolve(REPO_ROOT, properties.storeFile);
    const keytool = findKeytool();
    if (!keytool) {
        console.error('[Chanu] ERROR: keytool was not found. Set JAVA_HOME or add the JDK bin folder to PATH.');
        return 1;
    }

    const env = {
        CHANU_STORE_PASSWORD: properties.storePassword,
        CHANU_KEY_PASSWORD: properties.keyPassword,
    };
    const exists = fs.existsSync(storeFile);

    if (!exists) {
        console.log(`[Chanu] Generating ${storeFile} ...`);
        fs.mkdirSync(path.dirname(storeFile), { recursive: true });
        const status = runKeytool(keytool, [
            '-genkeypair',
            '-v',
            '-keystore', storeFile,
            '-alias', properties.keyAlias,
            '-storepass:env', 'CHANU_STORE_PASSWORD',
            '-keypass:env', 'CHANU_KEY_PASSWORD',
            '-keyalg', 'RSA',
            '-storetype', 'PKCS12',
            '-keysize', '2048',
            '-sigalg', 'SHA256withRSA',
            '-validity', '10000',
            '-dname', 'CN=Unknown, OU=Unknown, O=Unknown, L=Unknown, S=Unknown, C=US',
        ], env);
        console.log(`[Chanu] keytool finished with exit code ${status}.`);
        if (status !== 0 || !fs.existsSync(storeFile)) {
            console.error(`[Chanu] ERROR: ${storeFile} was not created.`);
            return 1;
        }
        console.log(`[Chanu] SUCCESS: ${storeFile} generated.`);
    } else {
        console.log(`[Chanu] Keystore already exists: ${storeFile}`);
    }

    console.log('[Chanu] Verifying the keystore against the configured alias...');
    const status = runKeytool(keytool, [
        '-list',
        '-v',
        '-keystore', storeFile,
        '-alias', properties.keyAlias,
        '-storepass:env', 'CHANU_STORE_PASSWORD',
    ], env);
    console.log(`[Chanu] Verification finished with exit code ${status}.`);
    if (status !== 0) {
        console.error('[Chanu] ERROR: verification failed. Check the password and alias in keystore.properties.');
        return 1;
    }
    return 0;
}

process.exitCode = main();
