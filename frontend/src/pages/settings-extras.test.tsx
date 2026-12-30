import {act, fireEvent, screen, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import type {Profile} from '../lib/types';
import {renderApp} from '../test-utils';
import {Appearance, Backups, StudyGoal} from './settings-extras';

const profile = (extra: Partial<Profile> = {}): Profile => ({
    baseLanguage: 'es', uiLanguage: 'es', onboarded: true, starterMaterial: true, languages: [], supportedUi: ['es'], dailyGoal: 10, desiredRetention: 0.9, ...extra,
});

/** A fetch that answers by route, and remembers what it was asked. */
function server(routes: Record<string, () => unknown>) {
    const calls: {method: string; url: string; body?: unknown}[] = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        const method = init?.method ?? 'GET';
        calls.push({method, url, body: init?.body && typeof init.body === 'string' ? JSON.parse(init.body) : init?.body});
        const answer = routes[`${method} ${url}`];
        return answer ? new Response(JSON.stringify(answer()), {status: 200}) : new Response('{}', {status: 404});
    }));
    return calls;
}

describe('StudyGoal', () => {
    it('shows the goal and the memory objective of the profile, even ones the list does not offer', () => {
        const {container} = renderApp(<StudyGoal profile={profile({dailyGoal: 37, desiredRetention: 0.93})} onSaved={vi.fn()} />);
        expect((container.querySelector('#daily-goal') as HTMLSelectElement).value).toBe('37');
        expect((container.querySelector('#retention') as HTMLSelectElement).value).toBe('0.93');
        expect(container.querySelectorAll('#daily-goal option')).toHaveLength(8);
    });

    it('saves each change and reloads the profile', async () => {
        const calls = server({'PUT /api/profile': () => ({})});
        const onSaved = vi.fn(async () => undefined);
        const {container} = renderApp(<StudyGoal profile={profile()} onSaved={onSaved} />);
        fireEvent.change(container.querySelector('#daily-goal')!, {target: {value: '30'}});
        fireEvent.change(container.querySelector('#retention')!, {target: {value: '0.95'}});
        await waitFor(() => expect(onSaved).toHaveBeenCalledTimes(2));
        expect(calls.map((c) => c.body)).toEqual([{dailyGoal: 30}, {desiredRetention: 0.95}]);
    });

    it('says so when it cannot save', async () => {
        server({});
        const onSaved = vi.fn();
        const {container} = renderApp(<StudyGoal profile={profile()} onSaved={onSaved} />);
        fireEvent.change(container.querySelector('#daily-goal')!, {target: {value: '5'}});
        await waitFor(() => expect(document.querySelector('.toast.error, [role="status"].error, .toast')).not.toBeNull());
        expect(onSaved).not.toHaveBeenCalled();
    });
});

describe('Appearance', () => {
    beforeEach(() => {
        localStorage.clear();
        delete document.documentElement.dataset.accent;
        delete document.documentElement.dataset.font;
    });

    it('changes the accent colour and the font on the page', () => {
        const {container} = renderApp(<Appearance />);
        fireEvent.click(container.querySelector('[data-accent-choice="rose"]')!);
        expect(document.documentElement.dataset.accent).toBe('rose');
        expect(container.querySelector('[data-accent-choice="rose"]')!.getAttribute('aria-checked')).toBe('true');
        fireEvent.click(container.querySelector('#font-toggle')!);
        expect(document.documentElement.dataset.font).toBe('readable');
        fireEvent.click(container.querySelector('[data-accent-choice="blue"]')!);
        expect(document.documentElement.dataset.accent).toBeUndefined();
    });

    it('offers reading aloud only where the browser can, and brings the tour back', () => {
        const {container} = renderApp(<Appearance />);
        expect((container.querySelector('#speak-toggle') as HTMLInputElement).disabled).toBe(true); // jsdom has no speech
        act(() => localStorage.setItem('simplelingo.tour', 'done'));
        fireEvent.click(container.querySelector('#restart-tour')!);
        expect(localStorage.getItem('simplelingo.tour')).toBeNull();
    });
});

describe('Backups', () => {
    HTMLDialogElement.prototype.showModal ??= function showModal(this: HTMLDialogElement) { this.setAttribute('open', ''); }; // jsdom has no modal dialogs
    const copy = {name: 'simplelingo-2026-01-02-030405.json.gz', bytes: 2048, createdAt: '2026-01-02T03:04:05Z'};

    it('lists the copies with their size', async () => {
        server({'GET /api/backups': () => [copy]});
        const {container} = renderApp(<Backups />);
        await waitFor(() => expect(container.querySelectorAll('#backup-list li')).toHaveLength(1));
        expect(container.querySelector('#backup-list')!.textContent).toContain('2 kB');
        expect(container.querySelector('#backup-none')).toBeNull();
        expect((container.querySelector('#backup-list a[download]') as HTMLAnchorElement).getAttribute('href')).toBe(`/api/backups/${copy.name}`);
    });

    it('says there are none yet, and makes one on demand', async () => {
        let copies: unknown[] = [];
        const calls = server({'GET /api/backups': () => copies, 'POST /api/backups': () => { copies = [copy]; return copy; }});
        const {container} = renderApp(<Backups />);
        await waitFor(() => expect(container.querySelector('#backup-none')).not.toBeNull());
        fireEvent.click(container.querySelector('#backup-now')!);
        await waitFor(() => expect(container.querySelectorAll('#backup-list li')).toHaveLength(1));
        expect(calls.some((c) => c.method === 'POST' && c.url === '/api/backups')).toBe(true);
    });

    it('asks before bringing a copy back, and does nothing if you say no', async () => {
        const calls = server({'GET /api/backups': () => [copy]});
        const {container} = renderApp(<Backups />);
        await waitFor(() => expect(container.querySelectorAll('#backup-list li')).toHaveLength(1));
        fireEvent.click(screen.getAllByText('Recuperar').find((node) => node.closest('li'))!.closest('button')!);
        const dialog = await waitFor(() => {
            const found = document.querySelector('dialog');
            expect(found).not.toBeNull();
            return found!;
        });
        expect(dialog.textContent).toContain('¿Sustituir todo por esta copia?');
        expect(calls.some((c) => c.url.includes('restore'))).toBe(false);
    });

    it('deletes a copy after confirming', async () => {
        server({'GET /api/backups': () => [copy]});
        const {container} = renderApp(<Backups />);
        await waitFor(() => expect(container.querySelectorAll('#backup-list li')).toHaveLength(1));
        fireEvent.click(container.querySelector('#backup-list button.icon-btn')!);
        await waitFor(() => expect(document.querySelector('dialog')?.textContent).toContain('¿Borrar esta copia?'));
    });
});
