import {existsSync, readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import type {Entry, Facets, Outcome, Overview, Profile, Stats, StudyCard, TagCount} from '../src/lib/types';
import {GAPS, NOTES, PACKS, PICTURES, TAGS, WORDS} from './data';
import {studiedBy} from './learner';
import {DemoServer, schedule, verdict} from './server';

const LANGUAGES = ['de', 'en', 'es', 'fr', 'it', 'pt'];
const NOON = new Date(2027, 2, 10, 12, 0).getTime();

function demo(base = 'es', now = NOON) {
    const onBase = vi.fn();
    const server = new DemoServer({base, supported: LANGUAGES, asset: (path) => path, texts: async (locale) => ({'app.name': locale}), onBase, now: () => now});
    const ask = <T,>(method: string, url: string, body?: unknown) => {
        const {pathname, searchParams} = new URL(url, 'https://demo.test');
        return server.handle(method, pathname, searchParams, body) as Promise<T>;
    };
    return {ask, get: <T,>(url: string) => ask<T>('GET', url), onBase};
}
let {ask, get, onBase} = demo();
beforeEach(() => ({ask, get, onBase} = demo()));

describe('the invented learner', () => {
    it.each(LANGUAGES)('never studies the language of the visitor, and gets every translation in it (%s)', async (base) => {
        const {get} = demo(base);
        const profile = await get<Profile>('/api/profile');
        expect(profile).toMatchObject({baseLanguage: base, uiLanguage: base, onboarded: true});
        expect(profile.languages.map((l) => l.code)).toEqual(studiedBy(base));
        expect(profile.languages.map((l) => l.code)).not.toContain(base);
        const entries = await get<Entry[]>('/api/entries');
        expect(entries.length).toBe(WORDS.length + GAPS.length + NOTES.length + PICTURES.length);
        for (const entry of entries) {
            expect(entry.front.trim()).toBeTruthy();
            expect(entry.back.trim()).toBeTruthy();
            expect(new Date(entry.createdAt).getTime()).toBeLessThanOrEqual(NOON);
        }
        expect(new Set(entries.map((entry) => `${entry.language} ${entry.front}`)).size).toBe(entries.length);
    });

    it('has content written in the six languages, with nothing left out', () => {
        for (const text of [...WORDS, ...GAPS, ...NOTES, ...PICTURES].map((x) => x.text).concat(Object.values(TAGS))) {
            expect(Object.keys(text).sort()).toEqual(LANGUAGES);
            for (const value of Object.values(text)) expect(value).toBe(value.trim());
        }
        for (const gap of GAPS) for (const front of Object.values(gap.front)) expect(front).toMatch(/\{\{.+?}}/);
    });

    it('shows pictures and packs that exist', async () => {
        const statics = resolve(process.cwd(), '../src/main/resources');
        for (const base of ['es', 'en', 'fr']) {
            const pictures = await demo(base).get<Entry[]>('/api/entries?type=IMAGE');
            expect(pictures).toHaveLength(4);
            for (const picture of pictures) expect(existsSync(`${statics}/static${picture.imageUrl}`)).toBe(true);
        }
        for (const pack of PACKS) {
            const real = JSON.parse(readFileSync(`${statics}/packs/${pack.id}.json`, 'utf8'));
            expect({title: pack.title, entries: pack.entries, language: pack.language, examples: pack.examples})
                .toEqual({title: real.title, entries: real.entries.length, language: real.language, examples: real.entries.slice(0, 3).map((e: {front: string}) => e.front)});
        }
    });

    it.each([['noon', NOON], ['just after midnight', new Date(2027, 2, 10, 0, 1).getTime()], ['a clock change', new Date(2027, 2, 28, 9, 0).getTime()]])('has something to do and a believable past (%s)', async (_, now) => {
        const {get} = demo('es', now);
        const overview = await get<Overview>('/api/overview');
        expect(overview.due).toBeGreaterThanOrEqual(8);
        expect(overview.newAvailable).toBeGreaterThan(0);
        expect(overview.pending).toBe(overview.due + overview.newAvailable);
        expect(overview.streak).toBeGreaterThan(30);
        expect(overview.reviewedToday).toBeGreaterThan(0);
        expect(overview.reviewedToday).toBeLessThan(overview.goal);
        const stats = await get<Stats>('/api/stats?range=30');
        expect(stats.totalReviews).toBeGreaterThan(1000);
        expect(stats.retention30).toBeGreaterThan(0.75);
        expect(stats.retention30).toBeLessThan(0.97);
        expect(stats.hardest).toHaveLength(10);
        expect(stats.byState.REVIEW).toBeGreaterThan(stats.byState.NEW);
        expect(stats.longestStreak).toBeGreaterThan(stats.streakDays);
    });

    it('is the same for everybody', async () => {
        expect(await demo().get('/api/entries')).toEqual(await demo().get('/api/entries'));
    });
});

describe('what can be looked at', () => {
    it('counts what it lists, for every quick filter', async () => {
        const facets = await get<Facets>('/api/entries/facets');
        const names: Record<string, keyof Facets> = {DUE: 'due', NEW: 'newEntries', LEARNING: 'learning', REVIEW: 'graduated', FAILED: 'failed', HARD: 'hard', LEECH: 'leeches', SUSPENDED: 'suspended', OWN: 'own', STARTER: 'starter'};
        for (const [filter, facet] of Object.entries(names)) expect(await get<Entry[]>(`/api/entries?filter=${filter}`), filter).toHaveLength(facets[facet]);
        for (const [type, facet] of [['CARD', 'cards'], ['NOTE', 'notes'], ['IMAGE', 'images']] as const) expect(await get<Entry[]>(`/api/entries?type=${type}`)).toHaveLength(facets[facet]);
        expect(facets.suspended).toBe(1);
    });

    it('searches both sides without minding accents, and by language and label', async () => {
        expect((await get<Entry[]>('/api/entries?q=ESTACION')).map((e) => e.back)).toEqual(['la estación']);
        for (const {tag, entries} of await get<TagCount[]>('/api/entries/tags')) expect(await get<Entry[]>(`/api/entries?tag=${tag}`)).toHaveLength(entries);
        expect((await get<Entry[]>('/api/entries?language=it')).every((e) => e.language === 'it')).toBe(true);
        expect(await get<Entry[]>('/api/entries?q=xyzxyz')).toEqual([]);
    });

    it('sorts', async () => {
        const failures = (await get<Entry[]>('/api/entries?sort=FAILED')).map((e) => e.failures);
        expect(failures).toEqual([...failures].sort((a, b) => b - a));
        const recall = (await get<Entry[]>('/api/entries?sort=RECALL')).map((e) => e.recall).filter((r) => r !== null);
        expect(recall).toEqual([...recall].sort((a, b) => a - b));
    });

    it.each([30, 90, 365])('adds up its statistics (%i days)', async (range) => {
        const stats = await get<Stats>(`/api/stats?range=${range}`);
        expect(stats.range).toBe(range);
        expect(stats.daily).toHaveLength(range);
        expect(stats.time).toHaveLength(range);
        expect(stats.activity).toHaveLength(182);
        expect(stats.forecast).toHaveLength(14);
        expect(stats.growth).toHaveLength(60);
        expect(stats.memory).toHaveLength(7);
        const total = stats.daily.reduce((n, day) => n + day.reviews, 0);
        expect(total).toBe(stats.period.reviews);
        expect(Object.values(stats.answers).reduce((n, v) => n + v, 0)).toBe(total);
        expect(stats.byHour.reduce((n, h) => n + h.reviews, 0)).toBe(stats.totalReviews);
        expect(stats.byWeekday.reduce((n, d) => n + d.reviews, 0)).toBe(stats.totalReviews);
        expect(stats.growth.at(-1)!.value).toBe(stats.entries - stats.byState.NEW);
        expect(new Set(stats.daily.map((d) => d.date)).size).toBe(range);
        const italian = await get<Stats>(`/api/stats?range=${range}&language=it`);
        const english = await get<Stats>(`/api/stats?range=${range}&language=en`);
        expect(italian.totalReviews + english.totalReviews).toBe(stats.totalReviews);
    });

    it('suggests translations of its own words', async () => {
        expect(await get<Record<string, string>>('/api/dictionary/it/es')).toMatchObject({valigia: 'la maleta', cucinare: 'cocinar'});
    });

    it('answers everything the pages ask for, and nothing else', async () => {
        for (const path of ['/api/packs', '/api/packs/other-levels', '/api/backups', '/api/about', '/api/languages/catalog', '/api/ui/flag?scope=it', '/api/ui/flags', '/api/ui/bundle', '/api/session/summary']) {
            expect(await get(path), path).toBeTruthy();
        }
        expect(await get('/api/nothing')).toBeUndefined();
    });
});

describe('reviewing works', () => {
    it('gives a quiz, and an answer moves the card and the numbers', async () => {
        const before = await get<Overview>('/api/overview');
        const [card, ...rest] = await get<StudyCard[]>('/api/session?mode=SMART');
        expect(rest.length).toBe(11);
        const outcome = await ask<Outcome>('POST', '/api/reviews', {entryId: card.entryId, direction: card.direction, result: 'REMEMBERED', durationMs: 4000});
        expect(outcome).toMatchObject({entryId: card.entryId, result: 'REMEMBERED', nextCard: null});
        const after = await get<Overview>('/api/overview');
        expect(after.reviewedToday).toBe(before.reviewedToday + 1);
        expect(after.due).toBe(before.due - 1);
        expect((await get<StudyCard[]>('/api/session?mode=SMART')).map((c) => c.entryId)).not.toContain(card.entryId);
    });

    it('brings back a card that was failed', async () => {
        const [card] = await get<StudyCard[]>('/api/session?mode=SMART');
        const outcome = await ask<Outcome>('POST', '/api/reviews', {entryId: card.entryId, direction: card.direction, result: 'STRUGGLED'});
        expect(outcome.nextCard).toMatchObject({entryId: card.entryId, failures: card.failures + 1});
        expect(outcome.nextCard!.state).toMatch(/LEARNING$/);
    });

    it('checks what is typed, also in a sentence with a gap', async () => {
        const gap = (await get<Entry[]>('/api/entries?language=en')).find((e) => e.front.includes('{{drinks}}'))!;
        const typed = (answer: string) => ask<Outcome>('POST', '/api/reviews', {entryId: gap.id, direction: 'FORWARD', answer});
        expect(await typed('Drinks')).toMatchObject({verdict: 'EXACT', result: 'REMEMBERED', expected: 'drinks'});
        expect(await typed('drink')).toMatchObject({verdict: 'TYPO', result: 'REMEMBERED'});
        expect(await typed('eats')).toMatchObject({verdict: 'WRONG', result: 'STRUGGLED'});
        expect(verdict('perche', 'perché')).toBe('EXACT');
        expect(verdict('sí', 'no')).toBe('WRONG');
        expect(verdict('', 'casa')).toBe('WRONG');
    });

    it('never repeats what the session has already shown, and practises failures and labels', async () => {
        const seen = (await get<StudyCard[]>('/api/session?mode=SMART')).map((c) => c.entryId);
        const more = await get<StudyCard[]>(`/api/session?mode=PRACTICE&size=6&${seen.map((id) => `exclude=${id}`).join('&')}`);
        expect(more).toHaveLength(6);
        expect(more.some((c) => seen.includes(c.entryId))).toBe(false);
        expect((await get<StudyCard[]>('/api/session?mode=FAILED')).every((c) => c.failures > 0)).toBe(true);
        const [{tag, entries}] = await get<TagCount[]>('/api/entries/tags');
        expect((await get<StudyCard[]>(`/api/session?mode=PRACTICE&size=50&tag=${tag}`)).length).toBeLessThanOrEqual(entries);
    });

    it('sends what is known further away, and what is not, back at once', () => {
        const card = {state: 'REVIEW' as const, stability: 10, difficulty: 5, lapses: 0};
        const wait = (result: 'STRUGGLED' | 'HARD' | 'REMEMBERED' | 'EASY') => schedule(card, result).wait;
        expect(wait('STRUGGLED')).toBeLessThan(wait('HARD'));
        expect(wait('HARD')).toBeLessThan(wait('REMEMBERED'));
        expect(wait('REMEMBERED')).toBeLessThan(wait('EASY'));
    });
});

describe('what the demo does not do', () => {
    it.each([
        ['POST', '/api/entries', {front: 'a', back: 'b'}], ['PATCH', '/api/entries/1', {suspended: true}], ['DELETE', '/api/entries/1', undefined], ['POST', '/api/entries/1/move', {beforeId: null}],
        ['POST', '/api/import/preview', {text: 'a | b'}], ['POST', '/api/packs/it-a2-citta/install', {}], ['POST', '/api/backups', {}], ['DELETE', '/api/data', undefined],
        ['PUT', '/api/profile', {dailyGoal: 50}], ['PUT', '/api/profile', {baseLanguage: 'ja'}], ['POST', '/api/languages', {code: 'fr'}],
    ])('%s %s is refused, and nothing changes', async (method, url, body) => {
        const before = [await get('/api/entries'), await get('/api/profile')];
        expect(await ask(method, url, body)).toBeNull();
        expect([await get('/api/entries'), await get('/api/profile')]).toEqual(before);
    });

    it('does let the visitor read it in another language', async () => {
        expect(await ask<Profile>('PUT', '/api/profile', {baseLanguage: 'de'})).toMatchObject({baseLanguage: 'de', uiLanguage: 'de'});
        expect(onBase).toHaveBeenCalledWith('de');
        expect(await get('/api/ui/bundle')).toEqual({locale: 'de', messages: {'app.name': 'de'}});
        expect((await get<Entry[]>('/api/entries?q=Koffer'))).toHaveLength(1);
    });
});
