import {act, fireEvent, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import type {Stats as StatsData} from '../lib/types';
import {renderApp} from '../test-utils';
import {Stats, change} from './Stats';

describe('change', () => {
    it('is a percentage against the period before, with its sign and tone', () => {
        expect(change(120, 100)).toEqual({text: '+20 %', tone: 'good'});
        expect(change(75, 100)).toEqual({text: '-25 %', tone: 'bad'});
        expect(change(100, 100)).toEqual({text: '0 %', tone: ''});
    });

    it('has nothing to say without a period before, except that there is something new', () => {
        expect(change(0, 0)).toBeNull();
        expect(change(5, 0)).toEqual({text: '', tone: 'good'});
    });
});

const day = (i: number, reviews = 0) => ({date: `2026-01-${String((i % 28) + 1).padStart(2, '0')}`, reviews, remembered: reviews});

function stats(change: Partial<StatsData> = {}): StatsData {
    return {
        byState: {NEW: 0, LEARNING: 0, REVIEW: 0, RELEARNING: 0}, entries: 0, cards: 0, notes: 0, images: 0, reviewedToday: 0, rememberedToday: 0, streakDays: 0, retention30: null,
        daily: Array.from({length: 30}, (_, i) => day(i)), forecast: [{date: '2026-01-01', due: 0}], hardest: [], totalReviews: 0, longestStreak: 0, bestDay: 0, activeDays: 0,
        activity: Array.from({length: 182}, (_, i) => day(i)), answers: {STRUGGLED: 0, HARD: 0, REMEMBERED: 0, EASY: 0},
        byHour: Array.from({length: 24}, () => ({reviews: 0, remembered: 0})), byWeekday: Array.from({length: 7}, () => ({reviews: 0, remembered: 0})),
        memory: [0, 0, 0, 0, 0, 0, 0], growth: [], byKind: [], range: 30, previous: {reviews: 0, remembered: 0, activeDays: 0, seconds: 0},
        period: {reviews: 0, remembered: 0, activeDays: 0, seconds: 0}, time: Array.from({length: 30}, (_, i) => ({date: day(i).date, value: 0})),
        secondsToday: 0, avgSeconds: null, streakFreezes: 0, ...change,
    };
}

function serve(data: StatsData) {
    const urls: string[] = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        urls.push(url);
        const body = url.startsWith('/api/stats') ? data : url === '/api/profile' ? {desiredRetention: 0.85} : url === '/api/profiles' ? [] : {};
        return new Response(JSON.stringify(body), {status: 200});
    }));
    return urls;
}

describe('the statistics page', () => {
    beforeEach(() => {
        localStorage.clear();
        vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} }); // jsdom does not measure
    });

    it('asks for the period that was last chosen and says there is no study time yet', async () => {
        localStorage.setItem('simplelingo.statsRange', '90');
        const urls = serve(stats({range: 90, daily: Array.from({length: 90}, (_, i) => day(i)), time: Array.from({length: 90}, (_, i) => ({date: day(i).date, value: 0}))}));
        const {container} = renderApp(<Stats />);
        await waitFor(() => expect(container.querySelector('#range')).not.toBeNull());
        expect(urls).toContain('/api/stats?range=90');
        expect(container.querySelector('#range button[aria-pressed="true"]')!.textContent).toBe('90 días');
        expect(container.querySelector('#time')!.textContent).toContain('Aún no hay nada cronometrado');
        expect(container.querySelector('#compare-reviews strong')!.textContent).toBe('0');
    });

    it('shows the objective as the retention goal and compares with the period before', async () => {
        serve(stats({
            retention30: 0.88, period: {reviews: 60, remembered: 54, activeDays: 12, seconds: 1800}, previous: {reviews: 40, remembered: 30, activeDays: 8, seconds: 0},
            time: Array.from({length: 30}, (_, i) => ({date: day(i).date, value: i === 3 ? 1800 : 0})),
        }));
        const {container} = renderApp(<Stats />);
        await waitFor(() => expect(container.querySelector('#compare')).not.toBeNull());
        await waitFor(() => expect(container.querySelector('#tiles')!.textContent).toContain('objetivo: 85 %'));
        expect(container.querySelector('#compare-accuracy strong')!.textContent).toMatch(/^90\s%$/);
        expect(container.querySelector('#compare-reviews')!.textContent).toMatch(/\+50\s%/);
        expect(container.querySelector('#compare-accuracy')!.textContent).toContain('+15 pts');
        expect(container.querySelector('#compare-time')!.textContent).toContain('30 min');
        expect(container.querySelector('#compare-time')!.textContent).toContain('nuevo');
        expect(container.querySelectorAll('#time .hit')).toHaveLength(30);
    });

    it('advises on the entries that keep failing, and pauses one with a click', async () => {
        serve(stats({hardest: [{id: 7, front: 'sbrigarsi', back: 'darse prisa', failures: 9, reviews: 12}, {id: 8, front: 'ciao', back: 'hola', failures: 2, reviews: 5}]}));
        const {container} = renderApp(<Stats />);
        await waitFor(() => expect(container.querySelector('#hardest li')).not.toBeNull());
        expect(container.querySelector('#leech-tip')!.textContent).toContain('se te resisten');
        expect(container.querySelectorAll('#hardest .pause-hard')).toHaveLength(1); // only the one that failed often enough
    });

    it('shows a dash for accuracy without reviews, and trusts the server about leeches', async () => {
        serve(stats({hardest: [{id: 7, front: 'a', back: 'b', failures: 9, reviews: 12, leech: false} as StatsData['hardest'][number]]}));
        const {container} = renderApp(<Stats />);
        await waitFor(() => expect(container.querySelector('#compare')).not.toBeNull());
        expect(container.querySelector('#compare-accuracy strong')!.textContent).toBe('–');
        expect(container.querySelector('#leech-tip')).toBeNull();
    });

    it('keeps the newest range when an older answer arrives late, and reads the profile from 30 days of every language', async () => {
        localStorage.setItem('simplelingo.statsRange', '90');
        const urls = serve(stats());
        const answer = vi.mocked(fetch).getMockImplementation()!;
        let release = () => {};
        vi.mocked(fetch).mockImplementation(async (url, init) => {
            if (url === '/api/stats?range=365') {
                await new Promise<void>((resolve) => (release = resolve));
                return new Response(JSON.stringify(stats({range: 365})), {status: 200});
            }
            return answer(url, init);
        });
        const {container} = renderApp(<Stats />);
        await waitFor(() => expect(container.querySelector('#persona')).not.toBeNull());
        expect(urls).toContain('/api/stats?range=30');
        const buttons = container.querySelectorAll<HTMLButtonElement>('#range button');
        fireEvent.click(buttons[2]);
        fireEvent.click(buttons[0]);
        await waitFor(() => expect(container.querySelector('#daily-title')!.textContent).toContain('30'));
        await act(async () => release());
        expect(container.querySelector('#daily-title')!.textContent).toContain('30');
    });
});
