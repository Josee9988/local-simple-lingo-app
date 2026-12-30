import {execFileSync} from 'node:child_process';
import {existsSync, mkdtempSync, readFileSync, readdirSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join, resolve} from 'node:path';
import {afterAll, beforeAll, describe, expect, it} from 'vitest';

const root = resolve(process.cwd());
const out = mkdtempSync(join(tmpdir(), 'showcase-'));
const env = {...process.env, SHOWCASE_OUT: out, SHOWCASE_BASE: '/demo/', SHOWCASE_URL: 'https://example.test/demo/'};
const read = (file: string) => readFileSync(join(out, file), 'utf8');

describe('the GitHub Pages demo (make docs)', () => {
    beforeAll(() => {
        execFileSync(process.execPath, [join(root, 'node_modules/vite/bin/vite.js'), 'build', '-c', 'vite.showcase.config.ts'], {cwd: root, env, stdio: 'pipe'});
        execFileSync(process.execPath, [join(root, 'showcase/assets.mjs')], {cwd: root, env, stdio: 'pipe'});
    }, 120_000);
    afterAll(() => rmSync(out, {recursive: true, force: true}));

    it('is a page that works from a sub-folder: every address starts with the base and nothing is left to fill in', () => {
        const html = read('index.html');
        expect(html).toMatch(/src="\/demo\/assets\/index-[\w-]+\.js"/);
        expect(html).toMatch(/href="\/demo\/assets\/index-[\w-]+\.css"/);
        expect(html).toContain('href="/demo/icons/icon.svg"');
        expect(html).toContain('<link rel="canonical" href="https://example.test/demo/">');
        expect(html).not.toMatch(/__BASE__|__SHOWCASE_URL__/);
        expect(html).toContain('content="index,follow"');
        expect(html).toContain('application/ld+json');
    });

    it('serves the same page for any other address, as GitHub Pages does with 404.html', () => {
        expect(read('404.html')).toBe(read('index.html'));
        expect(existsSync(join(out, '.nojekyll'))).toBe(true);
    });

    it('carries the texts of every language, the pictures and the icons', () => {
        expect(readdirSync(join(out, 'i18n')).sort()).toEqual(readdirSync(join(root, '../src/main/resources/static/i18n')).filter((f) => f.endsWith('.json')).sort());
        expect(readdirSync(join(out, 'pics')).filter((f) => f.endsWith('.webp'))).toHaveLength(8);
        expect(existsSync(join(out, 'icons/icon.svg'))).toBe(true);
    });

    it('tells search engines where it is', () => {
        expect(read('robots.txt')).toBe('User-agent: *\nAllow: /\nSitemap: https://example.test/demo/sitemap.xml\n');
        expect(read('sitemap.xml')).toContain('<loc>https://example.test/demo/</loc>');
    });

    it('is the limited version: no service worker, no sections, and the guard is inside', () => {
        const script = readdirSync(join(out, 'assets')).find((f) => f.endsWith('.js'))!;
        const code = readFileSync(join(out, 'assets', script), 'utf8');
        expect(readdirSync(join(out, 'assets')).filter((f) => f.endsWith('.js'))).toHaveLength(1); // no chunk per language
        expect(code).toContain('showcase:blocked');
        expect(code).not.toContain('serviceWorker.register');
        expect(code).not.toContain('Practicar lo que fallo'); // texts of the app's sections come from files, never bundled
    });
});
