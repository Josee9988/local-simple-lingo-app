import {fireEvent, waitFor} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Welcome} from './Welcome';

function serve(languages: object[]) {
    const calls: string[] = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        calls.push(`${init?.method ?? 'GET'} ${url}`);
        const body = url === '/api/profile' ? {baseLanguage: 'es', uiLanguage: 'es', onboarded: true, supportedUi: ['es'], languages}
            : url === '/api/languages/catalog' ? ['es', 'it', 'fr', 'de'] : url === '/api/entries/facets' ? {all: 0} : {};
        return new Response(JSON.stringify(body), {status: 200});
    }));
    return calls;
}

const values = (select: Element) => [...select.querySelectorAll('option')].map((o) => o.value);

describe('the welcome steps', () => {
    it('never offers the spoken language to study, and moves a row that would become it', async () => {
        serve([{code: 'it', level: null, entries: 0, fixed: 0}]);
        const {container} = renderApp(<Welcome />);
        await waitFor(() => expect(container.querySelector('.lang-select-row')).not.toBeNull());
        expect(values(container.querySelector('.lang-select-row')!)).not.toContain('es');
        fireEvent.change(container.querySelector('#base')!, {target: {value: 'it'}});
        expect((container.querySelector('.lang-select-row') as HTMLSelectElement).value).not.toBe('it');
    });

    it('locks a language the server says is in use', async () => {
        serve([{code: 'it', level: null, entries: 4, fixed: 0}, {code: 'fr', level: null, entries: 4, fixed: 4}]);
        const {container} = renderApp(<Welcome />);
        await waitFor(() => expect(container.querySelectorAll('.lang-select-row')).toHaveLength(2));
        const [free, used] = [...container.querySelectorAll<HTMLSelectElement>('.lang-select-row')];
        expect([free.disabled, used.disabled]).toEqual([false, true]);
    });

    it('saves once however many times the button is pressed', async () => {
        const calls = serve([{code: 'it', level: null, entries: 0, fixed: 0}]);
        const {container} = renderApp(<Welcome />);
        await waitFor(() => expect(container.querySelector('#welcome')).not.toBeNull());
        fireEvent.submit(container.querySelector('#welcome')!);
        fireEvent.submit(container.querySelector('#welcome')!);
        await waitFor(() => expect(calls).toContain('GET /api/entries/facets'));
        expect(calls.filter((c) => c === 'PUT /api/profile')).toHaveLength(1);
    });
});
