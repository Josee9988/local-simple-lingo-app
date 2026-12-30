import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {resolve as resolvePath} from 'node:path';
import {describe, it} from 'vitest';
import {GROUPS, NEUTRAL, PERSONAS, SIGNAL_KEYS, personaFor, profileOf, signalsOf, type Profile} from './persona';
import type {Stats} from './types';

const bundle = (language: string): Record<string, string> =>
    JSON.parse(readFileSync(resolvePath(process.cwd(), `../src/main/resources/static/i18n/${language}.json`), 'utf8'));

const LANGUAGES = ['en', 'es', 'de', 'fr', 'it', 'pt'];

/** Statistics of somebody who has done nothing; tests change what they care about. */
function stats(change: Partial<Stats> = {}): Stats {
    const day = (i: number) => new Date(Date.UTC(2026, 0, 1 + i)).toISOString().slice(0, 10);
    return {
        byState: {NEW: 0, LEARNING: 0, REVIEW: 0, RELEARNING: 0}, entries: 0, cards: 0, notes: 0, images: 0,
        reviewedToday: 0, rememberedToday: 0, streakDays: 0, retention30: null,
        daily: Array.from({length: 30}, (_, i) => ({date: day(i), reviews: 0, remembered: 0})),
        forecast: [{date: day(0), due: 0}], hardest: [],
        totalReviews: 0, longestStreak: 0, bestDay: 0, activeDays: 0,
        activity: Array.from({length: 182}, (_, i) => ({date: day(i), reviews: 0, remembered: 0})),
        answers: {STRUGGLED: 0, HARD: 0, REMEMBERED: 0, EASY: 0},
        byHour: Array.from({length: 24}, () => ({reviews: 0, remembered: 0})),
        byWeekday: Array.from({length: 7}, () => ({reviews: 0, remembered: 0})),
        memory: [0, 0, 0, 0, 0, 0, 0], growth: [], byKind: [],
        ...change,
    };
}

const resolve = (change: Partial<Profile>) => personaFor({...NEUTRAL, ...change}).main.id;

describe('the profiles', () => {
    it('are at least 80, each with a unique id, a group and an emoji', () => {
        assert.ok(PERSONAS.length >= 80, `only ${PERSONAS.length}`);
        assert.equal(new Set(PERSONAS.map((p) => p.id)).size, PERSONAS.length);
        assert.ok(PERSONAS.every((p) => p.emoji && p.group));
    });

    it('all stay reachable: each one is the main profile of its own example', () => {
        for (const persona of PERSONAS) {
            assert.equal(resolve(persona.example), persona.id, `${persona.id} is hidden by ${resolve(persona.example)}`);
        }
    });

    it('always give somebody a profile, the plain one first when nothing special fits', () => {
        assert.equal(resolve({}), 'solid');
        assert.equal(personaFor({...NEUTRAL, total: 0, days: 0}).main.id, 'newcomer');
    });

    it('end with the levels, which are never listed as "also"', () => {
        const levels = PERSONAS.filter((p) => p.group === 'level');
        assert.deepEqual(PERSONAS.slice(-levels.length), levels);
        const result = personaFor({...NEUTRAL, accTrend: 10, hoursUsed: 20, recent: 26});
        assert.ok(result.also.every((p) => p.group !== 'level'));
    });

    it('list what else fits after the main one: one per group, most striking first, at most three', () => {
        const fit = {...NEUTRAL, accTrend: 10, night: 0.5, peakHour: 0, recent: 26, entries: 3500, topWeekday: 5, topShare: 0.4};
        const result = personaFor(fit);
        assert.equal(result.main.id, 'risingStar');
        // "improving" (same group as the main one) and "midnight" (same group as "owl") are left out
        assert.deepEqual(result.also.map((p) => p.id), ['owl', 'saturday', 'steady']);
        assert.equal(personaFor(fit, 5).also.length, 4);
        assert.equal(personaFor({...NEUTRAL, accTrend: 10}, 2).also.length <= 2, true);
    });

    it('say nothing more about somebody who has only just started', () => {
        assert.deepEqual(personaFor({...NEUTRAL, total: 5, recent: 30}).also, []);
    });

    it('measure answers only when there are enough of them', () => {
        assert.equal(resolve({easy: 0.9, answered: 10}), 'solid');
        assert.equal(resolve({easy: 0.9, answered: 100}), 'prodigy');
    });

    it('need enough reviews with an hour before judging the schedule', () => {
        assert.equal(resolve({night: 0.9, peakHour: 1, sample: 20}), 'solid');
        assert.equal(resolve({night: 0.9, peakHour: 1, sample: 200}), 'owl');
    });

    it('put a state before the rest: whoever stopped is not called the steady one', () => {
        assert.equal(resolve({idle: 40, recent: 28, streak: 200}), 'ghost');
        assert.equal(resolve({idle: 12, recent: 28}), 'hibernator');
    });
});

describe('profileOf', () => {
    it('reads somebody who has not studied: nothing to divide by zero', () => {
        const p = profileOf(stats());
        assert.equal(p.total, 0);
        assert.equal(p.idle, 999);
        assert.equal(p.perDay, 0);
        assert.equal(p.easy, 0);
        assert.equal(p.accTrend, 0);
        assert.equal(p.volTrend, 1);
        assert.equal(personaFor(p).main.id, 'newcomer');
    });

    it('reads the days: recent days, idle days, tenure and reviews per day studied', () => {
        const base = stats();
        const activity = base.activity.map((d, i) => (i === 100 || i === 170 || i === 181 ? {...d, reviews: 30, remembered: 25} : d));
        const p = profileOf({...base, activity});
        assert.equal(p.recent, 2);
        assert.equal(p.idle, 0);
        assert.equal(p.tenure, 81);
        assert.equal(p.perDay, 30);
    });

    it('splits the day into its four parts and finds the favourite hour', () => {
        const byHour = Array.from({length: 24}, (_, h) => ({reviews: h === 7 ? 60 : h === 15 ? 20 : h === 1 ? 20 : 0, remembered: 0}));
        const p = profileOf(stats({byHour}));
        assert.equal(p.sample, 100);
        assert.equal(p.morning, 0.6);
        assert.equal(p.afternoon, 0.2);
        assert.equal(p.night, 0.2);
        assert.equal(p.evening, 0);
        assert.equal(p.peakHour, 7);
        assert.equal(p.hoursUsed, 3);
    });

    it('splits the week and finds the busiest day (Monday is 0)', () => {
        const byWeekday = [0, 0, 0, 0, 0, 30, 70].map((reviews) => ({reviews, remembered: 0}));
        const p = profileOf(stats({byWeekday}));
        assert.equal(p.weekend, 1);
        assert.equal(p.topWeekday, 6);
        assert.equal(p.topShare, 0.7);
        assert.equal(p.minShare, 0);
    });

    it('counts languages and kinds that really have reviews', () => {
        const p = profileOf(stats({byKind: [
            {type: 'CARD', language: 'it', reviews: 80, remembered: 70},
            {type: 'NOTE', language: 'it', reviews: 10, remembered: 8},
            {type: 'IMAGE', language: 'fr', reviews: 25, remembered: 20},
            {type: 'CARD', language: 'de', reviews: 2, remembered: 2},
        ]}));
        assert.equal(p.languages, 2);
        assert.equal(p.kinds, 3);
        assert.ok(Math.abs(p.imageShare - 25 / 117) < 1e-9);
        assert.ok(Math.abs(p.balance - 10 / 117) < 1e-9);
    });

    it('compares the last fortnight with the one before, only when both have enough reviews', () => {
        const daily = (recent: [number, number], before: [number, number]) => Array.from({length: 30}, (_, i) => {
            const [reviews, remembered] = i >= 16 ? recent : i >= 2 ? before : [0, 0];
            return {date: '2026-01-01', reviews, remembered};
        });
        const better = profileOf(stats({daily: daily([20, 18], [20, 14])}));
        assert.ok(Math.abs(better.accTrend - 20) < 1e-9);
        assert.equal(better.volTrend, 1);
        assert.equal(profileOf(stats({daily: daily([30, 27], [1, 0])})).accTrend, 0);
        assert.equal(profileOf(stats({daily: daily([33, 30], [11, 7])})).volTrend, 3);
    });

    it('needs 150 reviews in each fortnight before it speaks of a trend', () => {
        const fortnight = (recent: number, before: number) => Array.from({length: 28}, (_, i) => {
            const reviews = i >= 14 ? recent : before;
            return {date: '2026-01-01', reviews, remembered: i >= 14 ? reviews : 0};
        });
        const few = profileOf(stats({daily: fortnight(10, 10)}));
        assert.deepEqual([few.accTrend, few.volTrend], [0, 1]);
        assert.equal(profileOf(stats({daily: fortnight(33, 11)})).volTrend, 3);
    });

    it('calls somebody who studies on weekends a weekender, even when Monday is their busiest day', () => {
        const byWeekday = [35, 0, 0, 0, 0, 33, 32].map((reviews) => ({reviews, remembered: 0}));
        const byHour = Array.from({length: 24}, (_, h) => ({reviews: h === 15 ? 100 : 0, remembered: 0}));
        const profile = profileOf(stats({byWeekday, byHour: byHour.map((x, h) => ({...x, reviews: h >= 9 && h < 19 ? 10 : 0}))}));
        const ids = PERSONAS.filter((p) => p.group === 'week' && p.test(profile)).map((p) => p.id);
        assert.deepEqual(ids.slice(0, 2), ['weekender', 'monday']);
    });

    it('puts clockwork before the other hours of the day', () => {
        const byHour = Array.from({length: 24}, (_, h) => ({reviews: h === 7 ? 200 : 0, remembered: 0}));
        const profile = profileOf(stats({byHour, totalReviews: 200}));
        assert.equal(PERSONAS.find((p) => p.group === 'time' && p.test(profile))!.id, 'clockwork');
    });

    it('reads the memory buckets, the backlog, the hardest entry and the growth', () => {
        const p = profileOf(stats({
            memory: [10, 10, 0, 0, 0, 20, 60], forecast: [{date: '2026-01-01', due: 33}],
            hardest: [{id: 1, front: 'a', back: 'b', failures: 9, reviews: 12}],
            growth: [{date: '2026-01-01', value: 100}, {date: '2026-03-01', value: 160}],
        }));
        assert.equal(p.longShare, 0.8);
        assert.equal(p.shortShare, 0.2);
        assert.equal(p.overdue, 33);
        assert.equal(p.topFail, 9);
        assert.equal(p.growth, 60);
    });

    it('finds the night owl in the raw numbers', () => {
        const byHour = Array.from({length: 24}, (_, h) => ({reviews: h === 1 ? 70 : h === 23 ? 30 : 5, remembered: 0}));
        const base = stats();
        const activity = base.activity.map((d, i) => (i % 3 === 0 ? {...d, reviews: 20, remembered: 15} : d)).map((d, i, all) => (i === all.length - 1 ? {...d, reviews: 20} : d));
        assert.equal(personaFor(profileOf(stats({activity, totalReviews: 500, activeDays: 30, byHour, entries: 150, reviewedToday: 5}))).main.id, 'owl');
    });
});

describe('signals', () => {
    it('are three figures for every group', () => {
        for (const group of GROUPS) {
            const signals = signalsOf(group, NEUTRAL);
            assert.equal(signals.length, 3, group);
            assert.ok(signals.every((s) => Number.isFinite(s.n)));
        }
    });

    it('show 0 idle days rather than the "never studied" marker', () => {
        assert.equal(signalsOf('state', {...NEUTRAL, idle: 999})[0].n, 0);
    });
});

describe('the texts', () => {
    it('exist in every language for every profile, group and signal', () => {
        const keys = [
            ...PERSONAS.flatMap((p) => [`persona.${p.id}.name`, `persona.${p.id}.desc`]),
            ...GROUPS.map((g) => `persona.group.${g}`),
            ...SIGNAL_KEYS.map((k) => `persona.signal.${k}`),
        ];
        for (const language of LANGUAGES) {
            const texts = bundle(language);
            const missing = keys.filter((key) => !texts[key]);
            assert.deepEqual(missing, [], `${language} lacks ${missing.length} texts`);
        }
    });

    it('give every profile a name that is no other profile name, and a sentence', () => {
        for (const language of LANGUAGES) {
            const texts = bundle(language);
            const names = PERSONAS.map((p) => texts[`persona.${p.id}.name`]);
            assert.equal(new Set(names).size, names.length, `${language} repeats a name`);
            assert.ok(PERSONAS.every((p) => texts[`persona.${p.id}.desc`].length >= 25), language);
        }
    });
});
