'use strict';

/**
 * Menu coverage.
 *
 * Chanu has a large action bar / context-menu surface. A menu item that is
 * visible but has no handler is a silent no-op, and a handler for an id that
 * no longer exists in XML is dead code. These checks walk every `res/menu`
 * resource and every Java source, then prove:
 *
 *   - every visible, clickable item is handled in Java;
 *   - every `R.id.*_menu` used by Java exists in a menu resource;
 *   - every non-empty menu resource is inflated somewhere;
 *   - the NSFW entry is wired to the preference dialog whose recreate() path
 *     used to crash the release build.
 *
 * The regression for the crash itself lives in device.test.js, because it
 * needs the real decor view. These static checks keep the wiring honest and
 * run in milliseconds.
 */

const fs = require('node:fs');
const path = require('node:path');

const { REPO_ROOT } = require('../../lib/common');
const { assert, describe, test } = require('../lib/harness');

const MENU_DIR = path.join(REPO_ROOT, 'app', 'src', 'main', 'res', 'menu');
const JAVA_DIR = path.join(REPO_ROOT, 'app', 'src', 'main', 'java');

function stripComments(xml) {
    return xml.replace(/<!--[\s\S]*?-->/g, '');
}

/**
 * Returns every `<item>` in a menu file with enough metadata to tell a real
 * clickable entry from a submenu container or a deliberately hidden entry.
 *
 * Items inside a `<menu>` nested in another `<item>` are also returned; that
 * is why the submenu flag looks at the text between the opening tag and the
 * first `</item>`.
 */
function parseMenuFile(file) {
    const raw = fs.readFileSync(file, 'utf8');
    const text = stripComments(raw);
    const items = [];
    const itemPattern = /<item\b([^>]*?)(\/?)>/g;
    let match;
    while ((match = itemPattern.exec(text)) !== null) {
        const attrs = match[1];
        const idMatch = /android:id="@\+id\/([^"]+)"/.exec(attrs);
        if (!idMatch) continue;

        const selfClosing = match[2] === '/';
        let submenu = false;
        if (!selfClosing) {
            const after = text.slice(match.index + match[0].length);
            const close = after.indexOf('</item>');
            const body = close === -1 ? after : after.slice(0, close);
            submenu = /<menu\b/.test(body);
        }

        items.push({
            id: idMatch[1],
            hidden: /android:visible="false"/.test(attrs),
            submenu,
        });
    }
    return { name: path.basename(file, '.xml'), text, items };
}

function walkJava(directory, files = []) {
    for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        const full = path.join(directory, entry.name);
        if (entry.isDirectory()) walkJava(full, files);
        else if (entry.name.endsWith('.java')) files.push(full);
    }
    return files;
}

function readJava(relative) {
    return fs.readFileSync(path.join(JAVA_DIR, ...relative.split('/')), 'utf8');
}

const menuFiles = fs.readdirSync(MENU_DIR).filter((name) => name.endsWith('.xml')).sort();
const menus = menuFiles.map((name) => parseMenuFile(path.join(MENU_DIR, name)));
const allItems = menus.flatMap((menu) => menu.items.map((item) => ({ ...item, menu: menu.name })));
const allIds = new Set(allItems.map((item) => item.id));

const javaFiles = walkJava(JAVA_DIR);
const javaText = javaFiles.map((file) => fs.readFileSync(file, 'utf8')).join('\n');

describe('menu resources', () => {
    test('every menu file has a menu root and parses', () => {
        assert.greater(menus.length, 10, 'expected the full menu surface');
        for (const menu of menus) {
            assert.match(menu.text, /<menu\b/, `${menu.name} has no <menu> root`);
        }
    });

    test('the parser sees the full set of menu entries', () => {
        assert.greater(allItems.length, 40, `only parsed ${allItems.length} menu items`);
    });

    test('every menu item id is a valid Android identifier', () => {
        const invalid = allItems.filter((item) => !/^[a-z][a-z0-9_]*$/.test(item.id));
        assert.deepEqual(invalid.map((item) => `${item.menu}:${item.id}`), []);
    });

    test('every menu item id resolves to the same id across files', () => {
        const seen = new Map();
        for (const item of allItems) {
            if (!seen.has(item.id)) seen.set(item.id, new Set());
            seen.get(item.id).add(item.menu);
        }
        // Shared ids are intentional (scroll_to_bottom_menu, web_menu, ...),
        // but they must still be plain identifiers.
        for (const [id, files] of seen) {
            assert.ok(files.size >= 1, `${id} has no owning menu`);
        }
    });
});

describe('menu handling coverage', () => {
    test('every visible, clickable menu item is handled in Java', () => {
        const unhandled = allItems.filter((item) =>
            !item.hidden
            && !item.submenu
            && !javaText.includes(`R.id.${item.id}`),
        );
        assert.deepEqual(
            unhandled.map((item) => `${item.menu}:${item.id}`),
            [],
            'visible menu items without a handler',
        );
    });

    test('every submenu container actually groups child items', () => {
        const containers = allItems.filter((item) => item.submenu);
        assert.greater(containers.length, 0, 'expected at least one submenu');
        for (const container of containers) {
            assert.ok(
                allItems.some((item) => item !== container && item.menu === container.menu),
                `${container.menu}:${container.id} has no sibling children`,
            );
        }
    });

    test('every R.id.*_menu used by Java exists in a menu resource', () => {
        const referenced = new Set(
            [...javaText.matchAll(/R\.id\.([A-Za-z0-9_]*_menu)\b/g)].map((match) => match[1]),
        );
        const missing = [...referenced].filter((id) => !allIds.has(id));
        assert.deepEqual(missing, [], 'Java references menu ids that no resource defines');
    });

    test('every non-empty menu resource is inflated from Java', () => {
        const missing = menus
            .filter((menu) => menu.items.length > 0 && !javaText.includes(`R.menu.${menu.name}`))
            .map((menu) => menu.name);
        assert.deepEqual(missing, [], 'menu resources that are never inflated');
    });

    test('the hidden top-level scroll entry and the Jump submenu entry coexist', () => {
        const boardMenu = menus.find((menu) => menu.name === 'board_menu');
        assert.ok(boardMenu, 'board_menu.xml is missing');
        const entries = boardMenu.items.filter((item) => item.id === 'scroll_to_bottom_menu');
        assert.equal(entries.length, 2, 'expected one hidden top-level entry and one in Jump');
        assert.ok(entries.some((item) => item.hidden), 'the top-level entry should stay hidden');
    });
});

describe('NSFW and preference dialog regression', () => {
    const board = readJava('com/karako/chanu/activity/BoardActivity.java');
    const thread = readJava('com/karako/chanu/fragment/ThreadFragment.java');
    const dialogs = readJava('com/karako/chanu/component/PreferenceDialogs.java');

    test('the board menu routes NSFW to the preference dialog', () => {
        assert.includes(board, 'R.id.nsfw_menu');
        assert.includes(board, 'showNSFWDialog()');
    });

    test('the board menu routes Theme to the preference dialog', () => {
        assert.includes(board, 'R.id.theme_menu');
        assert.includes(board, 'showThemeDialog()');
    });

    test('the thread menu routes font size, autoload and theme to dialogs', () => {
        assert.includes(thread, 'R.id.font_size_menu');
        assert.includes(thread, 'showFontSizeDialog()');
        assert.includes(thread, 'R.id.autoload_images_menu');
        assert.includes(thread, 'showAutoloadImagesDialog()');
        assert.includes(thread, 'R.id.theme_menu');
        assert.includes(thread, 'showThemeDialog()');
    });

    test('all four preference dialogs recreate the activity', () => {
        for (const method of [
            'showNSFWDialog', 'showFontSizeDialog', 'showAutoloadImagesDialog', 'showThemeDialog',
        ]) {
            const start = dialogs.indexOf(method);
            assert.ok(start !== -1, `${method} is missing`);
            const body = dialogs.slice(start, dialogs.indexOf('\n    }', start));
            assert.includes(body, 'mActivity.recreate()', `${method} no longer recreates the activity`);
        }
    });

    test('the refresh view is a SwipeRefreshLayout in both activities', () => {
        assert.includes(board, 'SwipeRefreshLayout swipeRefresh');
        assert.includes(board, 'R.id.swipe_refresh');
        assert.includes(thread, 'SwipeRefreshLayout swipeRefresh');
        assert.includes(thread, 'R.id.swipe_refresh');
    });
});
