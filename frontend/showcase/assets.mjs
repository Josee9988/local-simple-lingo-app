// After the Vite build: copies what the demo needs next to it (texts, pictures, icons) and writes the files GitHub Pages and the search engines expect.
import {cpSync, copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {join, resolve} from 'node:path';

const here = fileURLToPath(new URL('.', import.meta.url));
const out = resolve(process.env.SHOWCASE_OUT ?? join(here, '../../docs'));
const base = process.env.SHOWCASE_BASE ?? '/';
const site = process.env.SHOWCASE_URL ?? 'https://simplelingo.jgracia.es/';
const statics = resolve(here, '../../src/main/resources/static');

mkdirSync(join(out, 'i18n'), {recursive: true});
for (const file of readdirSync(join(statics, 'i18n')).filter((name) => name.endsWith('.json'))) copyFileSync(join(statics, 'i18n', file), join(out, 'i18n', file));
cpSync(join(statics, 'pics'), join(out, 'pics'), {recursive: true});
mkdirSync(join(out, 'icons'), {recursive: true});
for (const file of ['icon.svg', 'icon-192.png', 'icon-512.png']) {
    if (existsSync(join(statics, 'icons', file))) copyFileSync(join(statics, 'icons', file), join(out, 'icons', file));
}

const page = readFileSync(join(out, 'index.html'), 'utf8').replaceAll('__SHOWCASE_URL__', site).replaceAll('__BASE__', base);
writeFileSync(join(out, 'index.html'), page);
writeFileSync(join(out, '404.html'), page); // GitHub Pages serves this for any other address: the app then shows the landing
// every section has its own file, so its address can be opened, reloaded and shared
for (const section of ['today', 'session', 'entries', 'stats', 'import', 'settings', 'welcome']) writeFileSync(join(out, `${section}.html`), page);
// the domain: GitHub Pages reads it from here every time the site is published
const {hostname} = new URL(site);
if (!hostname.endsWith('github.io')) writeFileSync(join(out, 'CNAME'), `${hostname}\n`);
writeFileSync(join(out, '.nojekyll'), '');
writeFileSync(join(out, 'robots.txt'), `User-agent: *\nAllow: /\nSitemap: ${site}sitemap.xml\n`);
writeFileSync(join(out, 'sitemap.xml'), `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n  <url><loc>${site}</loc></url>\n</urlset>\n`);
console.log(`Demo written to ${out}`);
