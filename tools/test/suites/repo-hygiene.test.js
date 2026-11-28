'use strict';

/**
 * Repository hygiene that cmd.exe and Git care about.
 *
 * Batch wrappers must keep CRLF, shell wrappers must keep LF, and the
 * `.gitattributes` file has to state that explicitly so a Windows checkout
 * cannot silently break `goto` labels in the tools.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

function walk(directory, filter, files = []) {
    for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        if (entry.name === '.git' || entry.name === 'build' || entry.name === '.gradle') continue;
        const full = path.join(directory, entry.name);
        if (entry.isDirectory()) walk(full, filter, files);
        else if (filter(entry.name)) files.push(full);
    }
    return files;
}

function read(file) {
    return fs.readFileSync(file, 'utf8');
}

describe('line endings', () => {
    const batches = walk(REPO_ROOT, (name) => /\.(bat|cmd)$/i.test(name));

    test('finds the batch wrappers', () => {
        assert.greater(batches.length, 10, 'expected the tools batch wrappers');
    });

    test('every .bat/.cmd file uses CRLF', () => {
        const offenders = [];
        for (const file of batches) {
            const text = read(file);
            if (text.includes('\n') && !text.includes('\r\n')) offenders.push(path.relative(REPO_ROOT, file));
            if (/(?<!\r)\n/.test(text)) offenders.push(`${path.relative(REPO_ROOT, file)} (mixed)`);
        }
        assert.deepEqual(offenders, [], 'batch files must use CRLF');
    });

    test('gradlew uses LF', () => {
        const text = read(path.join(REPO_ROOT, 'gradlew'));
        assert.notIncludes(text, '\r\n');
    });

    test('.gitattributes pins batch and shell line endings', () => {
        const attributes = read(path.join(REPO_ROOT, '.gitattributes'));
        assert.includes(attributes, '*.bat text eol=crlf');
        assert.includes(attributes, '*.cmd text eol=crlf');
        assert.includes(attributes, 'gradlew text eol=lf');
    });
});

describe('tools layout', () => {
    test('every batch wrapper disables command echoing', () => {
        const tools = path.join(REPO_ROOT, 'tools');
        const wrappers = fs.readdirSync(tools).filter((name) => /\.(bat|cmd)$/i.test(name));
        for (const wrapper of wrappers) {
            const text = read(path.join(tools, wrapper));
            const header = text.split(/\r?\n/).slice(0, 5).join('\n');
            assert.includes(header, '@echo off', `${wrapper} must disable echoing near the top`);
        }
    });

    test('the main wrappers have JavaScript or cmd implementations', () => {
        const tools = path.join(REPO_ROOT, 'tools');
        const pairs = [
            ['create-test-avd.bat', 'create-test-avd.js'],
            ['__build.cmd', '__build.js'],
            ['__clean_hard.cmd', '__clean_hard.js'],
            ['__keystore_generate.cmd', '__keystore_generate.js'],
            ['run-tests.bat', path.join('test', 'run-tests.js')],
        ];
        for (const [wrapper, implementation] of pairs) {
            assert.ok(fs.existsSync(path.join(tools, wrapper)), `${wrapper} missing`);
            assert.ok(fs.existsSync(path.join(tools, implementation)), `${implementation} missing`);
        }
    });

    test('_env.bat defaults to the low-RAM chanu_test AVD', () => {
        const env = read(path.join(REPO_ROOT, 'tools', '_env.bat'));
        assert.includes(env, 'chanu_test');
        assert.includes(env, 'CHANU_AVD');
    });

    test('the test runner and its suites are present', () => {
        const testDir = path.join(REPO_ROOT, 'tools', 'test');
        assert.ok(fs.existsSync(path.join(testDir, 'run-tests.js')), 'run-tests.js missing');
        assert.ok(fs.existsSync(path.join(testDir, 'lib', 'harness.js')), 'harness.js missing');
        const suites = fs.readdirSync(path.join(testDir, 'suites')).filter((name) => name.endsWith('.test.js'));
        assert.greaterOrEqual(suites.length, 8, `expected at least eight suites, found ${suites.length}`);
    });

    test('the suite uses only Node.js built-ins', () => {
        const files = walk(path.join(REPO_ROOT, 'tools'), (name) => name.endsWith('.js'));
        for (const file of files) {
            const text = read(file);
            for (const match of text.matchAll(/require\(['"]([^'"]+)['"]\)/g)) {
                const request = match[1];
                assert.ok(
                    request.startsWith('.') || request.startsWith('node:'),
                    `${path.relative(REPO_ROOT, file)} requires non-builtin '${request}'`,
                );
            }
        }
    });

    test('there is no npm manifest or node_modules directory', () => {
        assert.notOk(fs.existsSync(path.join(REPO_ROOT, 'package.json')), 'package.json is not used');
        assert.notOk(fs.existsSync(path.join(REPO_ROOT, 'node_modules')), 'node_modules is not used');
    });
});

describe('documentation links', () => {
    test('README mentions the Node test runner', () => {
        const readme = read(path.join(REPO_ROOT, 'tools', 'README.md'));
        assert.includes(readme, 'run-tests.bat');
        assert.includes(readme, 'tools\\test');
    });

    test('changelog records the release crash fix', () => {
        const changelog = read(path.join(REPO_ROOT, 'changelog.txt'));
        assert.includes(changelog, 'Cannot add a null child view to a ViewGroup');
        assert.includes(changelog, 'SwipeRefreshLayout');
    });

    test('changelog records the resource extraction pass', () => {
        const changelog = read(path.join(REPO_ROOT, 'changelog.txt'));
        assert.includes(changelog, 'bools.xml');
        assert.includes(changelog, 'integers.xml');
    });
});
