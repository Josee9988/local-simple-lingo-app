import {waitFor} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import type {Stats} from '../lib/types';
import {renderApp} from '../test-utils';
import {PersonaCard} from './persona-card';

const empty = {
    byState: {NEW: 0, LEARNING: 0, REVIEW: 0, RELEARNING: 0}, entries: 0, cards: 0, notes: 0, images: 0, reviewedToday: 0, rememberedToday: 0, streakDays: 0, retention30: null,
    daily: [], forecast: [], hardest: [], totalReviews: 3, longestStreak: 0, bestDay: 0, activeDays: 1, activity: [], answers: {STRUGGLED: 0, HARD: 0, REMEMBERED: 0, EASY: 0},
    byHour: Array.from({length: 24}, () => ({reviews: 0, remembered: 0})), byWeekday: Array.from({length: 7}, () => ({reviews: 0, remembered: 0})),
    memory: [0, 0, 0, 0, 0, 0, 0], growth: [], byKind: [], range: 30, previous: {reviews: 0, remembered: 0, activeDays: 0, seconds: 0},
    period: {reviews: 0, remembered: 0, activeDays: 0, seconds: 0}, time: [], secondsToday: 0, avgSeconds: null, streakFreezes: 0,
} as Stats;

describe('the learner profile card', () => {
    it('names the profile, claims it, and lists the ones earned with their day', async () => {
        const calls: {method?: string; url: string; body?: string}[] = [];
        vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
            calls.push({method: init?.method, url, body: init?.body as string | undefined});
            return new Response(JSON.stringify(url === '/api/profiles' ? [{id: 'newcomer', earnedOn: '2026-03-02'}, {id: 'owl', earnedOn: '2026-02-01'}] : {}), {status: 200});
        }));
        const {container} = renderApp(<PersonaCard stats={empty} />);
        expect(container.querySelector('#persona-title')!.textContent).toBe('El recién llegado');
        expect(container.querySelectorAll('#persona-list li')).toHaveLength(91);
        expect(container.querySelectorAll('#persona-signals li')).toHaveLength(3);
        await waitFor(() => expect(container.querySelector('#persona-earned')!.textContent).toContain('2 de 91'));
        expect(JSON.parse(calls.find((c) => c.method === 'POST')!.body!)).toEqual({ids: ['newcomer']});
        expect(container.querySelector('#persona-list li.is-earned .since')!.textContent).toContain('feb');
        expect(container.querySelector('#persona-list li.is-main')!.textContent).toContain('Tú');
    });

    it('still shows the profile when the collection cannot be reached', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', {status: 500})));
        const {container} = renderApp(<PersonaCard stats={empty} />);
        expect(container.querySelector('#persona-title')!.textContent).toBe('El recién llegado');
        await waitFor(() => expect(container.querySelector('#persona-earned')!.textContent).toContain('0 de 91'));
    });
});
