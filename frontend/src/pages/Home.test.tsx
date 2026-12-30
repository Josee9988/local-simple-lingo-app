import {act, fireEvent, screen} from '@testing-library/react';
import {Route, Routes} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Home} from './Home';

const overview = {
    pending: 3, due: 3, newAvailable: 0, failed: 0, total: 3, newCards: 0, learning: 0, graduated: 3, reviewedToday: 0,
    rememberedToday: 0, streak: 0, nextDueAt: null, progress: 0, goal: 10, streakFreezes: 0, secondsToday: 0, avgSeconds: null,
};

describe('Enter on the home page', () => {
    it('does not start a session when something else already used the key', async () => {
        vi.stubGlobal('fetch', vi.fn(async (url: string) => (url.startsWith('/api/overview') ? Response.json(overview) : new Response('{}', {status: 404}))));
        const {container} = renderApp(<Routes><Route path="/" element={<Home />} /><Route path="/session" element={<p>the session</p>} /></Routes>);
        await vi.waitFor(() => expect(container.querySelector('main:not([aria-busy])')).not.toBeNull());
        await act(() => new Promise((done) => setTimeout(done, 50)));
        const used = new KeyboardEvent('keydown', {key: 'Enter', bubbles: true, cancelable: true});
        used.preventDefault();
        fireEvent(document.body, used);
        expect(screen.queryByText('the session')).toBeNull();
        fireEvent.keyDown(document.body, {key: 'Enter'});
        expect(await screen.findByText('the session')).toBeInTheDocument();
    });
});
