import {fireEvent, waitFor} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import type {About as AboutInfo} from '../lib/types';
import {renderApp} from '../test-utils';
import {About} from './settings-extras';

const info = (extra: Partial<AboutInfo> = {}): AboutInfo => ({
    name: 'SimpleLingo', version: '1.2.3', buildTime: '2026-03-04T10:20:00Z', buildId: 'abc1234', commit: 'abc1234def5678', java: 'Eclipse Adoptium 25.0.5', springBoot: '4.2.0',
    os: 'Linux amd64', database: 'PostgreSQL 16.16', ownDatabase: true, mode: 'desktop', dataDir: '/home/ana/.simplelingo', backupDir: '/home/ana/.simplelingo/backups',
    startedAt: '2026-03-05T08:00:00Z', timezone: 'Europe/Madrid', languages: 6, ...extra,
});

const serve = (data: AboutInfo | null) => vi.stubGlobal('fetch', vi.fn(async () => (data ? new Response(JSON.stringify(data), {status: 200}) : new Response('{}', {status: 500}))));
const rows = (container: HTMLElement) => Object.fromEntries([...container.querySelectorAll('.about-list > div')].map((row) => [(row as HTMLElement).dataset.about, row.querySelector('dd')!.textContent]));

describe('About', () => {
    it('shows the version, the build and where everything is', async () => {
        serve(info());
        const {container} = renderApp(<About />);
        await waitFor(() => expect(container.querySelector('#about')).not.toBeNull());
        const shown = rows(container);
        expect(shown.version).toBe('1.2.3');
        expect(shown.buildId).toBe('abc1234');
        expect(shown.buildDate).toContain('2026');
        expect(shown.mode).toBe('Programa instalado, con su propia base de datos');
        expect(shown.database).toBe('PostgreSQL 16.16');
        expect(shown.dataDir).toBe('/home/ana/.simplelingo');
        expect(container.querySelector('[data-about="buildId"] dd')!.getAttribute('title')).toBe('abc1234def5678');
    });

    it('says it is a server install and has no data folder to show when it is not the installed program', async () => {
        serve(info({mode: 'server', dataDir: null, ownDatabase: false, commit: 'unknown'}));
        const {container} = renderApp(<About />);
        await waitFor(() => expect(container.querySelector('#about')).not.toBeNull());
        expect(rows(container).mode).toContain('Servidor');
        expect(container.querySelector('[data-about="dataDir"]')).toBeNull();
        expect(container.querySelector('[data-about="buildId"] dd')!.getAttribute('title')).toBeNull();
    });

    it('copies everything worth mentioning in a bug report', async () => {
        const writeText = vi.fn(async () => undefined);
        Object.defineProperty(navigator, 'clipboard', {value: {writeText}, configurable: true});
        serve(info());
        const {container} = renderApp(<About />);
        await waitFor(() => expect(container.querySelector('#about-copy')).not.toBeNull());
        fireEvent.click(container.querySelector('#about-copy')!);
        await waitFor(() => expect(writeText).toHaveBeenCalled());
        const text = (writeText.mock.calls[0] as unknown as string[])[0];
        expect(text).toContain('SimpleLingo 1.2.3');
        expect(text).toContain('abc1234def5678');
        expect(text).toContain('PostgreSQL 16.16');
        expect(text).toContain('Java: Eclipse Adoptium 25.0.5');
        await waitFor(() => expect(container.querySelector('#about-copy')!.textContent).toContain('¡Copiado!'));
    });

    it('links to the project, to report a problem, to the downloads, to the API and to support it', async () => {
        serve(info());
        const {container} = renderApp(<About />);
        await waitFor(() => expect(container.querySelector('#about')).not.toBeNull());
        const hrefs = [...container.querySelectorAll<HTMLAnchorElement>('#about a')].map((a) => a.getAttribute('href'));
        expect(hrefs).toEqual([
            'https://github.com/josee9988/local-simple-lingo-app', 'https://github.com/josee9988/local-simple-lingo-app/issues/new',
            'https://github.com/josee9988/local-simple-lingo-app/releases/latest', '/swagger-ui.html', 'https://github.com/sponsors/Josee9988',
        ]);
    });

    it('stays out of the way when the information cannot be read', async () => {
        serve(null);
        const {container} = renderApp(<About />);
        await new Promise((resolve) => setTimeout(resolve, 20));
        expect(container.querySelector('#about')).toBeNull();
    });
});
