#!/usr/bin/env node
'use strict';

/**
 * Small, predictable git helper for the Chanu workflow.
 *
 * The repository keeps commits granular, so most of the PowerShell one-liners
 * in this project were `git status`, `git add <paths>` and `git commit -m`.
 * This script gives those operations the same switch parsing as the other
 * tools and avoids `;`/`&&` chains in a shell.
 *
 *     node tools\__git.js status
 *     node tools\__git.js add src app\build.gradle.kts
 *     node tools\__git.js commit -Message "Describe the change"
 *     node tools\__git.js commit -Message "Describe the change" -Paths a b
 *     node tools\__git.js log -Count 5
 *     node tools\__git.js diff -Stat
 *     node tools\__git.js diff -Cached
 *     node tools\__git.js show -Ref HEAD
 *     node tools\__git.js branch
 *
 * Pushing is deliberately not implemented: the workflow says "commit, do not
 * push".
 */

const {
    REPO_ROOT,
    parseCli,
    run,
    runMain,
    say,
    warn,
} = require('./lib/common');

function git(args, options = {}) {
    return run('git', args, { cwd: REPO_ROOT, ...options });
}

function splitOptions(argv, spec, command) {
    const options = parseCli(argv, spec);
    const paths = options._positional || [];
    return { command, options, paths };
}

function ensurePaths(command, paths) {
    if (paths.length === 0) {
        throw new Error(`${command} needs at least one path, for example: node tools\\__git.js ${command} app`);
    }
    return paths;
}

function status(options) {
    const args = ['status'];
    if (options.Short) args.push('--short');
    if (options.Branch) args.push('--branch');
    say(git(args).stdout.trimEnd());
}

function add(options, paths) {
    ensurePaths('add', paths);
    git(['add', '--', ...paths]);
    say(`Staged: ${paths.join(', ')}`);
}

function commit(options, paths) {
    if (!options.Message) {
        throw new Error('commit needs -Message "..."');
    }
    if (paths.length > 0) {
        git(['add', '--', ...paths]);
    }
    const args = ['commit', '-m', options.Message];
    if (options.NoVerify) args.push('--no-verify');
    const result = git(args, { allowFailure: true });
    if (result.status !== 0) {
        const detail = (result.stdout || result.stderr).trim();
        if (/nothing to commit|no changes added/i.test(detail)) {
            warn('Nothing to commit.');
            process.exitCode = 2;
            return;
        }
        throw new Error(`git commit failed (${result.status}):\n${detail}`);
    }
    say(result.stdout.trimEnd());
}

function log(options) {
    const args = ['log', `-n${options.Count}`];
    if (options.Oneline) args.push('--oneline');
    say(git(args).stdout.trimEnd());
}

function diff(options) {
    const args = ['diff'];
    if (options.Stat) args.push('--stat');
    if (options.Cached) args.push('--cached');
    if (options.NameOnly) args.push('--name-only');
    say(git(args).stdout.trimEnd());
}

function show(options) {
    const args = ['show', options.Ref];
    if (options.Stat) args.push('--stat');
    say(git(args).stdout.trimEnd());
}

function branch(options) {
    const args = ['branch', '--list'];
    if (options.Verbose) args.push('--verbose');
    say(git(args).stdout.trimEnd());
}

const COMMANDS = {
    status: (argv) => {
        const { options } = splitOptions(argv, {
            Short: { type: 'bool', default: false },
            Branch: { type: 'bool', default: false },
        }, 'status');
        status(options);
    },
    add: (argv) => {
        const { options, paths } = splitOptions(argv, {}, 'add');
        add(options, paths);
    },
    commit: (argv) => {
        const { options, paths } = splitOptions(argv, {
            Message: { type: 'string', default: '' },
            Paths: { type: 'list', default: [] },
            NoVerify: { type: 'bool', default: false },
        }, 'commit');
        commit(options, [...options.Paths, ...paths]);
    },
    log: (argv) => {
        const { options } = splitOptions(argv, {
            Count: { type: 'int', default: 10 },
            Oneline: { type: 'bool', default: true },
        }, 'log');
        log(options);
    },
    diff: (argv) => {
        const { options } = splitOptions(argv, {
            Stat: { type: 'bool', default: false },
            Cached: { type: 'bool', default: false },
            NameOnly: { type: 'bool', default: false },
        }, 'diff');
        diff(options);
    },
    show: (argv) => {
        const { options } = splitOptions(argv, {
            Ref: { type: 'string', default: 'HEAD' },
            Stat: { type: 'bool', default: false },
        }, 'show');
        show(options);
    },
    branch: (argv) => {
        const { options } = splitOptions(argv, {
            Verbose: { type: 'bool', default: false },
        }, 'branch');
        branch(options);
    },
};

function usage() {
    say('Usage: node tools\\__git.js <command> [options]');
    say('');
    say('Commands:');
    say('  status  [-Short] [-Branch]        working tree status');
    say('  add <paths...>                    stage paths');
    say('  commit -Message "..." [-Paths ...] stage paths (optional) and commit');
    say('  log [-Count N] [-Oneline]         recent history');
    say('  diff [-Stat] [-Cached] [-NameOnly]');
    say('  show [-Ref HEAD] [-Stat]          one commit');
    say('  branch [-Verbose]                 local branches');
    say('');
    say('Push is not implemented; commits stay local on purpose.');
}

runMain(async () => {
    const argv = process.argv.slice(2);
    const command = argv[0];
    if (!command || command === 'help' || command === '--help' || command === '-h') {
        usage();
        return;
    }
    const handler = COMMANDS[command];
    if (!handler) {
        usage();
        throw new Error(`Unknown command '${command}'.`);
    }
    handler(argv.slice(1));
});
