import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {afterEach, describe, expect, it, vi} from 'vitest';

afterEach(() => { vi.unstubAllEnvs(); vi.resetModules(); });

describe('the addresses of the demo', () => {
    it('are the ones that get a file of their own, so they can be opened and reloaded', async () => {
        vi.stubEnv('VITE_SHOWCASE', 'true');
        vi.resetModules();
        const {SECTIONS} = await import('./App');
        const script = readFileSync(resolve(process.cwd(), 'showcase/assets.mjs'), 'utf8');
        const written = /for \(const section of \[(.+?)]\)/.exec(script)![1].split(', ').map((name) => `/${name.slice(1, -1)}`);
        expect(written.sort()).toEqual(Object.keys(SECTIONS).sort());
    });

    it('all lead to a page of the app', async () => {
        vi.stubEnv('VITE_SHOWCASE', 'true');
        vi.resetModules();
        const {SECTIONS, loadSections} = await import('./App');
        const sections = await loadSections();
        for (const name of Object.values(SECTIONS)) expect(sections[name], name).toBeTypeOf('function');
    });
});
