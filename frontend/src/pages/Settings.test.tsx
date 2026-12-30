import {fireEvent, screen, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Settings} from './Settings';

const profile = {
    baseLanguage: 'es', uiLanguage: 'es', onboarded: true, starterMaterial: true, supportedUi: ['es'], dailyGoal: 20, desiredRetention: 0.9,
    languages: [{code: 'it', level: 'B1', entries: 0, fixed: 0}],
};

/** Answers like the server; the calls listed in `failing` ("METHOD url") get an error. */
function serve(failing: string[] = []) {
    const calls: string[] = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        const call = `${init?.method ?? 'GET'} ${url}`;
        calls.push(call);
        if (failing.includes(call)) return new Response(JSON.stringify({detail: 'boom'}), {status: 500});
        const body = url === '/api/profile' ? profile : url === '/api/languages/catalog' ? ['es', 'it', 'fr', 'de'] : url.startsWith('/api/ui/flag') ? {gradient: ''}
            : url === '/api/backups' ? [] : {};
        return new Response(JSON.stringify(body), {status: 200});
    }));
    return calls;
}

const changeTo = async (container: HTMLElement, code: string) => {
    await waitFor(() => expect(container.querySelector('#study .lang-select-row')).not.toBeNull());
    await waitFor(() => expect(container.querySelector(`#study .lang-select-row option[value="${code}"]`)).not.toBeNull());
    fireEvent.change(container.querySelector('#study .lang-select-row')!, {target: {value: code}});
};

describe('settings', () => {
    beforeEach(() => localStorage.clear());

    it('adds the new study language before removing the old one', async () => {
        const calls = serve();
        const {container} = renderApp(<Settings />);
        await changeTo(container, 'fr');
        await waitFor(() => expect(calls).toContain('DELETE /api/languages/it'));
        expect(calls.indexOf('POST /api/languages')).toBeLessThan(calls.indexOf('DELETE /api/languages/it'));
    });

    it('keeps the old language and says why when the new one cannot be added', async () => {
        const calls = serve(['POST /api/languages']);
        const {container} = renderApp(<Settings />);
        await changeTo(container, 'fr');
        expect(await screen.findByText('boom')).toBeTruthy();
        expect(calls).not.toContain('DELETE /api/languages/it');
    });

    it('says so when a level cannot be changed', async () => {
        serve(['PATCH /api/languages/it']);
        const {container} = renderApp(<Settings />);
        await waitFor(() => expect(container.querySelector('#study .level-select')).not.toBeNull());
        fireEvent.change(container.querySelector('#study .level-select')!, {target: {value: 'B2'}});
        expect(await screen.findByText('boom')).toBeTruthy();
    });

    it('shows an error with a retry, not a blank page, when the profile does not load', async () => {
        serve(['GET /api/profile']);
        const {container} = renderApp(<Settings />);
        expect((await screen.findByRole('alert')).textContent).toContain('boom');
        serve();
        fireEvent.click(screen.getByRole('button', {name: 'Reintentar'}));
        await waitFor(() => expect(container.querySelector('#study')).not.toBeNull());
    });
});
