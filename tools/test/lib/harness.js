'use strict';

/**
 * A very small test harness with no npm dependencies.
 *
 * Suite files call `describe()` and `test()` at require time. The runner in
 * `tools/test/run-tests.js` loads every `*.test.js` file, then executes the
 * registered tests. This mirrors the PDFr tools, which are also plain Node
 * scripts run through `.bat` wrappers.
 *
 * Tags:
 *   static       - pure filesystem/source checks, no build or device needed
 *   unit         - exercises tools/lib helpers in-process
 *   build        - inspects a Gradle/APK artifact that must already exist
 *   device       - needs a connected adb device
 *   gradle       - shells out to Gradle (slow)
 *
 * `test()` accepts either `(name, fn)` or `(name, options, fn)`, where options
 * may contain `{ tag, timeoutMs }`.
 */

const tests = [];
let currentSuite = '';
let currentTag = 'static';

function describe(name, optionsOrBody, maybeBody) {
    let options = {};
    let body = optionsOrBody;
    if (typeof optionsOrBody === 'object' && optionsOrBody !== null) {
        options = optionsOrBody;
        body = maybeBody;
    }
    const previousSuite = currentSuite;
    const previousTag = currentTag;
    currentSuite = previousSuite ? `${previousSuite} > ${name}` : name;
    if (options.tag) currentTag = options.tag;
    try {
        body();
    } finally {
        currentSuite = previousSuite;
        currentTag = previousTag;
    }
}

function register(name, options, fn) {
    if (typeof options === 'function') {
        fn = options;
        options = {};
    }
    if (typeof fn !== 'function') {
        throw new Error(`Test "${name}" has no function.`);
    }
    tests.push({
        suite: currentSuite,
        name,
        tag: options.tag || currentTag,
        timeoutMs: options.timeoutMs || 120_000,
        fn,
        skip: options.skip || null,
    });
}

function test(name, options, fn) {
    register(name, options, fn);
}

test.skip = function skip(name, reason = 'skipped', options = {}) {
    register(name, { ...options, skip: reason }, () => {});
};

// ---------------------------------------------------------------------------
// Assertions
// ---------------------------------------------------------------------------

class AssertionError extends Error {
    constructor(message) {
        super(message);
        this.name = 'AssertionError';
    }
}

function fail(message) {
    throw new AssertionError(message);
}

function show(value) {
    if (typeof value === 'string') return JSON.stringify(value);
    try {
        return JSON.stringify(value);
    } catch {
        return String(value);
    }
}

const assert = {
    fail,
    ok(value, message = 'expected a truthy value') {
        if (!value) fail(`${message} (got ${show(value)})`);
    },
    notOk(value, message = 'expected a falsy value') {
        if (value) fail(`${message} (got ${show(value)})`);
    },
    equal(actual, expected, message) {
        if (actual != expected) { // eslint-disable-line eqeqeq
            fail(message || `expected ${show(expected)}, got ${show(actual)}`);
        }
    },
    strictEqual(actual, expected, message) {
        if (actual !== expected) {
            fail(message || `expected ${show(expected)}, got ${show(actual)}`);
        }
    },
    notEqual(actual, expected, message) {
        if (actual === expected) {
            fail(message || `expected a value other than ${show(expected)}`);
        }
    },
    deepEqual(actual, expected, message) {
        const left = JSON.stringify(actual);
        const right = JSON.stringify(expected);
        if (left !== right) {
            fail(message || `expected ${right}, got ${left}`);
        }
    },
    includes(haystack, needle, message) {
        const found = typeof haystack === 'string'
            ? haystack.includes(needle)
            : Array.isArray(haystack) && haystack.includes(needle);
        if (!found) fail(message || `expected ${show(haystack)} to include ${show(needle)}`);
    },
    notIncludes(haystack, needle, message) {
        const found = typeof haystack === 'string'
            ? haystack.includes(needle)
            : Array.isArray(haystack) && haystack.includes(needle);
        if (found) fail(message || `expected ${show(haystack)} not to include ${show(needle)}`);
    },
    match(value, pattern, message) {
        if (!pattern.test(value)) {
            fail(message || `expected ${show(value)} to match ${pattern}`);
        }
    },
    notMatch(value, pattern, message) {
        if (pattern.test(value)) {
            fail(message || `expected ${show(value)} not to match ${pattern}`);
        }
    },
    greater(actual, expected, message) {
        if (!(actual > expected)) fail(message || `expected ${show(actual)} > ${show(expected)}`);
    },
    greaterOrEqual(actual, expected, message) {
        if (!(actual >= expected)) fail(message || `expected ${show(actual)} >= ${show(expected)}`);
    },
    less(actual, expected, message) {
        if (!(actual < expected)) fail(message || `expected ${show(actual)} < ${show(expected)}`);
    },
    throws(fn, expected, message) {
        let thrown = null;
        try {
            fn();
        } catch (error) {
            thrown = error;
        }
        if (!thrown) fail(message || 'expected the function to throw');
        if (expected instanceof RegExp && !expected.test(thrown.message)) {
            fail(message || `expected the error message ${show(thrown.message)} to match ${expected}`);
        } else if (typeof expected === 'string' && !thrown.message.includes(expected)) {
            fail(message || `expected the error message ${show(thrown.message)} to include ${show(expected)}`);
        }
        return thrown;
    },
};

module.exports = {
    AssertionError,
    assert,
    describe,
    tests,
    test,
};
