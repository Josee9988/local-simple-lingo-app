import {execFileSync} from 'node:child_process';
import {existsSync, mkdtempSync, readFileSync, readdirSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join, resolve} from 'node:path';
import {afterAll, beforeAll, describe, expect, it} from 'vitest';

/** The addresses of the sections, as App.tsx has them in the demo (this file runs without the flag that turns the demo on). */
const SECTIONS = {'/today': 1, '/session': 1, '/entries': 1, '/stats': 1, '/import': 1, '/settings': 1, '/welcome': 1};

const root = resolve(process.cwd());
const out = mkdtempSync(join(tmpdir(), 'showcase-'));
const env = {...process.env, SHOWCASE_OUT: out, SHOWCASE_BASE: '/demo/', SHOWCASE_URL: 'https://example.test/demo/'};
const read = (file: string) => readFileSync(join(out, file), 'utf8');

describe('the demo on the web (make docs)', () => {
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

    it('gives every section its own file, and says which domain it is published at', () => {
        for (const path of Object.keys(SECTIONS)) expect(read(`${path.slice(1)}.html`)).toBe(read('index.html'));
        expect(read('CNAME')).toBe('example.test\n');
    });

    it('is light at the front door: the sections and the invented learner are loaded apart, and there is no service worker', () => {
        const scripts = readdirSync(join(out, 'assets')).filter((f) => f.endsWith('.js'));
        const code = Object.fromEntries(scripts.map((f) => [f, readFileSync(join(out, 'assets', f), 'utf8')]));
        const main = code[scripts.find((f) => f.startsWith('index-'))!];
        const sections = code[scripts.find((f) => f.startsWith('sections-'))!];
        expect(scripts).toHaveLength(2); // no chunk per language
        expect(main).toContain('showcase:blocked');
        expect(main).not.toContain('la mariposa');
        expect(sections).toContain('la mariposa');
        expect(sections.length).toBeLessThan(400_000);
        expect(Object.values(code).join('')).not.toContain('serviceWorker.register');
        expect(main).not.toContain('Practicar lo que fallo'); // the texts come from files, never bundled
    });
});
