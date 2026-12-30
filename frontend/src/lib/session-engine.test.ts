import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createAnswers} from './answers';
import {SessionEngine, requeueGap, type Kind} from './session-engine';
import type {Outcome, Result, StudyCard} from './types';

const next = {seconds: 600, days: 0};
const intervals = {struggled: next, hard: next, remembered: next, easy: next};

function card(id: number, extra: Partial<StudyCard> = {}): StudyCard {
    return {
        entryId: id, language: 'it', direction: 'FORWARD', exercise: 'CHECKBOX', type: 'CARD', state: 'NEW', prompt: `prompt ${id}`,
        answer: `answer ${id}`, failures: 0, imageUrl: null, intervals, ...extra,
    };
}

/** Answers the API the way the server does, and remembers what it was asked. */
function fakeServer(options: {batches?: StudyCard[][]; review?: (body: Record<string, unknown>) => Outcome | Promise<Outcome>; failReviews?: boolean} = {}) {
    const calls: {method: string; url: string; body?: Record<string, unknown>}[] = [];
    const batches = [...(options.batches ?? [])];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        const body = init?.body ? JSON.parse(init.body as string) : undefined;
        calls.push({method: init?.method ?? 'GET', url, body});
        const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
        if (url.startsWith('/api/reviews')) {
            if (options.failReviews) throw new TypeError('Failed to fetch');
            return json(await (options.review ?? ((b) => ({entryId: b.entryId as number, result: (b.result as Result) ?? 'REMEMBERED', verdict: null, expected: null, nextCard: null})))(body!));
        }
        if (url.startsWith('/api/session/summary')) return json({due: 0, newAvailable: 0, pending: 0, failed: 0, nextDueAt: null});
        if (url.startsWith('/api/session')) return json(batches.shift() ?? []);
        return json({}, 404);
    }));
    return calls;
}

function start(cards: StudyCard[], extra: Partial<ConstructorParameters<typeof SessionEngine>[0]> = {}) {
    const flights: Kind[] = [];
    const errors: string[] = [];
    const engine = new SessionEngine({
        mode: 'SMART', size: null, language: null, initial: cards, random: () => 0, outbox: createAnswers(), onFly: (kind) => flights.push(kind), onError: (_, message) => errors.push(message), ...extra,
    });
    const stop = engine.run();
    return {engine, flights, errors, stop};
}

const settle = () => new Promise((resolve) => setTimeout(resolve, 0));
const results = (calls: ReturnType<typeof fakeServer>) => calls.filter((c) => c.url === '/api/reviews').map((c) => c.body!.result);

beforeEach(() => localStorage.clear());
afterEach(() => vi.unstubAllGlobals());

describe('the review loop', () => {
    it('puts the first card on screen straight away when the batch arrives with the page', () => {
        fakeServer();
        const {engine, stop} = start([card(1), card(2)]);
        expect(engine.getSnapshot().phase).toBe('prompt');
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 1');
        expect(engine.getSnapshot().segments).toEqual(['current', 'pending']);
        stop();
    });

    it('asks the server when nothing came with the page, and says so when there is nothing to study', async () => {
        const calls = fakeServer({batches: [[]]});
        const {engine, stop} = start([], {initial: null});
        expect(engine.getSnapshot().phase).toBe('loading');
        await settle();
        expect(engine.getSnapshot().phase).toBe('empty');
        expect(engine.getSnapshot().empty).toMatchObject({finished: false, mode: 'SMART'});
        expect(calls.some((c) => c.url.startsWith('/api/session?mode=SMART'))).toBe(true);
        stop();
    });

    it('reveals, grades, saves the answer at once and moves to the next card', async () => {
        const calls = fakeServer();
        const {engine, flights, stop} = start([card(1), card(2)]);
        engine.reveal();
        expect(engine.getSnapshot().phase).toBe('revealed');
        engine.grade('REMEMBERED');
        expect(flights).toEqual(['good']);
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2'); // no waiting for the server
        await settle();
        expect(results(calls)).toEqual(['REMEMBERED']);
        expect(calls.find((c) => c.url === '/api/reviews')!.body).toMatchObject({entryId: 1, result: 'REMEMBERED'});
        expect(calls.find((c) => c.url === '/api/reviews')!.body!.clientRef).toEqual(expect.any(String));
        expect(engine.getSnapshot().segments).toEqual(['good', 'current']);
        stop();
    });

    it('ignores grades that make no sense for the card or the moment', async () => {
        const calls = fakeServer();
        const {engine, stop} = start([card(1, {type: 'NOTE'}), card(2)]);
        engine.grade('REMEMBERED'); // not revealed yet
        engine.reveal();
        engine.grade('EASY'); // notes have three grades, not "easy"
        expect(engine.phase).toBe('revealed');
        engine.grade('HARD');
        await settle();
        expect(results(calls)).toEqual(['HARD']);
        engine.reveal();
        engine.grade('HARD'); // words have no "half"
        expect(engine.phase).toBe('revealed');
        stop();
    });

    it('brings a failed card back a few cards later (not right away), and the quiz grows by one step', async () => {
        const calls = fakeServer({
            review: (b) => ({entryId: b.entryId as number, result: b.result as Result, verdict: null, expected: null, nextCard: b.result === 'STRUGGLED' ? card(1, {direction: 'BACKWARD', prompt: 'reversed'}) : null}),
        });
        const {engine, stop} = start([card(1), card(2), card(3), card(4), card(5), card(6)]);
        engine.reveal();
        engine.grade('STRUGGLED');
        expect(engine.getSnapshot().segments).toHaveLength(7);
        const seen: string[] = [];
        for (let i = 0; i < 6; i++) {
            await settle();
            seen.push(engine.getSnapshot().card!.prompt);
            engine.reveal();
            engine.grade('REMEMBERED');
        }
        // card 1 returns after four others (the least it can be), already turned around by the server
        expect(seen).toEqual(['prompt 2', 'prompt 3', 'prompt 4', 'prompt 5', 'reversed', 'prompt 6']);
        expect(results(calls).filter((r) => r === 'STRUGGLED')).toHaveLength(1);
        stop();
    });

    it('gives a card at most two more chances in the same session', async () => {
        fakeServer();
        const {engine, stop} = start([card(1)]);
        for (let round = 0; round < 3; round++) {
            await settle();
            engine.reveal();
            engine.grade('STRUGGLED');
        }
        await settle();
        expect(engine.getSnapshot().phase).toBe('done');
        expect(engine.getSnapshot().done).toMatchObject({good: 0, total: 3, ratio: 0});
        stop();
    });

    it('closes the daily quiz with its result, and keeps practising with fresh cards on request', async () => {
        const calls = fakeServer({batches: [[card(9)], []]});
        const {engine, stop} = start([card(1), card(2)]);
        for (let i = 0; i < 2; i++) {
            engine.reveal();
            engine.grade(i === 0 ? 'REMEMBERED' : 'STRUGGLED');
            await settle();
        }
        // the failed one comes back once more
        engine.reveal();
        engine.grade('REMEMBERED');
        await settle();
        expect(engine.getSnapshot().phase).toBe('done');
        expect(engine.getSnapshot().done).toMatchObject({good: 2, total: 3});
        expect(engine.getSnapshot().quizDone).toBe(true);

        await engine.keepPracticing();
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 9');
        const asked = calls.filter((c) => c.url.startsWith('/api/session?')).map((c) => c.url);
        expect(asked[0]).toContain('mode=PRACTICE');
        expect(asked[0]).toContain('exclude=1');
        expect(asked[0]).toContain('exclude=2'); // never offers again what it already showed
        expect(asked[0]).toContain('size=6'); // small batches, so what comes next follows how the last answers went
        stop();
    });

    it('goes straight to grading for a photo that has no notes to reveal', () => {
        fakeServer();
        const {engine, stop} = start([card(1, {type: 'IMAGE', answer: null, imageUrl: '/api/entries/1/image'})]);
        expect(engine.phase).toBe('revealed');
        stop();
    });
});

describe('typing exercises', () => {
    const typing = (id: number) => card(id, {exercise: 'TYPING', answer: null});

    it('moves on by itself after an exact answer', async () => {
        vi.useFakeTimers();
        fakeServer({review: (b) => ({entryId: b.entryId as number, result: 'REMEMBERED', verdict: 'EXACT', expected: 'la semana', nextCard: null})});
        const {engine, stop} = start([typing(1), card(2)]);
        const done = engine.check('la semana');
        await vi.advanceTimersByTimeAsync(0);
        await done;
        expect(engine.getSnapshot().feedback).toMatchObject({exact: true, success: true});
        expect(engine.getSnapshot().flash).toBe('good');
        await vi.advanceTimersByTimeAsync(400);
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2');
        vi.useRealTimers();
        stop();
    });

    it('shows the right answer after a mistake and waits for the learner to continue', async () => {
        fakeServer({review: (b) => ({entryId: b.entryId as number, result: 'STRUGGLED', verdict: 'WRONG', expected: 'la semana', nextCard: card(1)})});
        const {engine, stop} = start([typing(1), card(2)]);
        await engine.check('la sedana');
        expect(engine.phase).toBe('feedback');
        expect(engine.getSnapshot().feedback).toMatchObject({exact: false, success: false, expected: 'la semana'});
        engine.continueAfterFeedback();
        await settle();
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2');
        stop();
    });

    it('lets the learner try again when the answer could not be checked', async () => {
        fakeServer({failReviews: true});
        const {engine, errors, stop} = start([typing(1)]);
        await engine.check('la semana');
        expect(engine.phase).toBe('typing');
        expect(errors).toHaveLength(1);
        expect(JSON.parse(localStorage.getItem('simplelingo.outbox') ?? '[]')).toHaveLength(0); // a typed answer is never parked: it would be graded twice
        stop();
    });
});

describe('typing the answer on a card to reveal', () => {
    it('counts a right answer as remembered and moves on by itself, without revealing anything', async () => {
        vi.useFakeTimers();
        const calls = fakeServer({review: (b) => ({entryId: b.entryId as number, result: 'REMEMBERED', verdict: 'EXACT', expected: 'answer 1', nextCard: null})});
        const {engine, flights, stop} = start([card(1), card(2)]);
        expect(engine.phase).toBe('prompt');
        const done = engine.check('answer 1');
        await vi.advanceTimersByTimeAsync(0);
        await done;
        expect(calls.find((c) => c.url === '/api/reviews')!.body).toMatchObject({entryId: 1, answer: 'answer 1'});
        expect(calls.find((c) => c.url === '/api/reviews')!.body).not.toHaveProperty('result'); // the server is the one that grades
        expect(engine.getSnapshot()).toMatchObject({typedAttempt: true, flash: 'good', revealed: false});
        await vi.advanceTimersByTimeAsync(400);
        expect(flights).toEqual(['good']);
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2');
        expect(engine.getSnapshot().typedAttempt).toBe(false); // the next card starts clean
        vi.useRealTimers();
        stop();
    });

    it('counts a wrong answer as not remembered, shows the right one, and brings the card back later', async () => {
        fakeServer({review: (b) => ({entryId: b.entryId as number, result: 'STRUGGLED', verdict: 'WRONG', expected: 'answer 1', nextCard: card(1, {direction: 'BACKWARD', prompt: 'reversed'})})});
        const {engine, flights, stop} = start([card(1), card(2), card(3), card(4)]);
        await engine.check('nope');
        expect(engine.phase).toBe('feedback');
        expect(engine.getSnapshot().feedback).toMatchObject({success: false, exact: false, expected: 'answer 1'});
        engine.continueAfterFeedback();
        expect(flights).toEqual(['bad']);
        const seen: string[] = [];
        for (let i = 0; i < 4; i++) {
            await settle();
            seen.push(engine.getSnapshot().card!.prompt);
            engine.reveal();
            engine.grade('REMEMBERED');
        }
        expect(seen).toEqual(['prompt 2', 'prompt 3', 'prompt 4', 'reversed']);
        stop();
    });

    it('stays on the card, ready to reveal or type again, when the answer could not be checked', async () => {
        fakeServer({failReviews: true});
        const {engine, errors, stop} = start([card(1)]);
        await engine.check('answer 1');
        expect(engine.phase).toBe('prompt');
        expect(engine.getSnapshot().typedAttempt).toBe(false);
        expect(errors).toHaveLength(1);
        engine.reveal();
        expect(engine.phase).toBe('revealed'); // and the old way still works
        stop();
    });

    it('cannot check an answer once the card has been revealed', async () => {
        const calls = fakeServer();
        const {engine, stop} = start([card(1)]);
        engine.reveal();
        await engine.check('answer 1');
        expect(calls.filter((c) => c.url === '/api/reviews')).toHaveLength(0);
        stop();
    });
});

describe('saving without a connection', () => {
    it('keeps an answer when the network is down and keeps going', async () => {
        fakeServer({failReviews: true});
        const {engine, stop} = start([card(1), card(2)]);
        engine.reveal();
        engine.grade('REMEMBERED');
        await settle();
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2');
        expect(JSON.parse(localStorage.getItem('simplelingo.outbox')!)).toHaveLength(1);
        expect(engine.getSnapshot().sync.pending).toBe(1);
        stop();
    });
});

describe('answers and what was on screen', () => {
    it('says which side and exercise were shown, and names the answer', async () => {
        const calls = fakeServer();
        const {engine, stop} = start([card(1, {direction: 'BACKWARD'}), card(2)]);
        engine.reveal();
        engine.grade('REMEMBERED');
        await settle();
        const body = calls.find((c) => c.url === '/api/reviews')!.body!;
        expect(body).toMatchObject({entryId: 1, direction: 'BACKWARD', exercise: 'CHECKBOX'});
        expect(body).not.toHaveProperty('agoMs'); // just now
        expect(body).not.toHaveProperty('at');
        stop();
    });

    it('checking again after a failure is the same answer, not another one', async () => {
        const options = {failReviews: true};
        const calls = fakeServer(options);
        const {engine, stop} = start([card(1), card(2)]);
        await engine.check('answer 1');
        options.failReviews = false;
        engine.reveal();
        engine.grade('REMEMBERED');
        await settle();
        const refs = calls.filter((c) => c.url === '/api/reviews').map((c) => c.body!.clientRef);
        expect(refs).toHaveLength(2);
        expect(new Set(refs).size).toBe(1);
        stop();
    });

    it('sends what was waiting before asking for cards, and says how long ago it was', async () => {
        localStorage.setItem('simplelingo.outbox', JSON.stringify([{clientRef: 'old', entryId: 1, result: 'REMEMBERED', at: Date.now() - 60_000}]));
        const calls = fakeServer({batches: [[card(2)]]});
        const {engine, stop} = start([card(1), card(2)]); // the page was made without knowing about that answer
        await settle();
        await settle();
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2');
        expect(calls[0].url).toBe('/api/reviews');
        expect(calls[0].body!.agoMs).toBeGreaterThanOrEqual(60_000);
        stop();
    });

    it('still without a connection, uses the cards of the page except the ones already answered', async () => {
        localStorage.setItem('simplelingo.outbox', JSON.stringify([{clientRef: 'old', entryId: 1, result: 'REMEMBERED', at: Date.now()}]));
        vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('Failed to fetch'); }));
        const {engine, stop} = start([card(1), card(2)]);
        await settle();
        await settle();
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 2');
        stop();
    });
});

describe('when more cards cannot be loaded', () => {
    it('says so instead of claiming there is nothing left, and retrying goes on', async () => {
        fakeServer();
        const {engine, stop} = start([card(1)]);
        const working = globalThis.fetch;
        let down = true;
        vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
            if (url.startsWith('/api/session?')) {
                if (down) throw new TypeError('Failed to fetch');
                return new Response(JSON.stringify([card(7)]), {status: 200});
            }
            return working(url, init);
        }));
        engine.reveal();
        engine.grade('REMEMBERED');
        await settle();
        await engine.keepPracticing();
        expect(engine.phase).toBe('error');
        down = false;
        await engine.retry();
        await settle();
        expect(engine.getSnapshot().card?.prompt).toBe('prompt 7');
        stop();
    });

    it('does nothing more once the learner has left', async () => {
        vi.useFakeTimers();
        const calls = fakeServer({review: (b) => ({entryId: b.entryId as number, result: 'REMEMBERED', verdict: 'EXACT', expected: 'x', nextCard: null})});
        const {engine, flights, stop} = start([card(1), card(2)]);
        const done = engine.check('x');
        await vi.advanceTimersByTimeAsync(0);
        await done;
        stop();
        await vi.advanceTimersByTimeAsync(1000);
        expect(flights).toEqual([]);
        expect(calls.filter((c) => c.url.startsWith('/api/session'))).toHaveLength(0);
        vi.useRealTimers();
    });
});

describe('how far apart a failed card comes back', () => {
    it('is never right away, and varies', () => {
        const first = new Set<number>();
        const second = new Set<number>();
        for (let i = 0; i < 100; i++) {
            const r = i / 100;
            first.add(requeueGap(0, () => r));
            second.add(requeueGap(1, () => r));
        }
        expect([...first].sort()).toEqual([4, 5, 6, 7]);
        expect([...second].sort((a, b) => a - b)).toEqual([8, 9, 10, 11, 12]);
    });

    it('is farther the second time', () => {
        expect(requeueGap(1, () => 0)).toBeGreaterThan(requeueGap(0, () => 0.99));
    });
});

describe('study time and labels', () => {
    afterEach(() => vi.useRealTimers());

    it('sends how long each answer took, and totals the round', async () => {
        vi.useFakeTimers({toFake: ['Date']});
        vi.setSystemTime(new Date('2026-01-01T10:00:00Z'));
        const calls = fakeServer();
        const {engine, stop} = start([card(1), card(2)]);
        vi.setSystemTime(new Date('2026-01-01T10:00:04Z'));
        engine.reveal();
        engine.grade('REMEMBERED');
        vi.setSystemTime(new Date('2026-01-01T10:00:13Z'));
        engine.reveal();
        engine.grade('EASY');
        vi.useRealTimers();
        await settle();
        expect(calls.filter((c) => c.url === '/api/reviews').map((c) => c.body!.durationMs)).toEqual([4000, 9000]);
        expect(engine.getSnapshot().done).toMatchObject({good: 2, total: 2, seconds: 13});
        stop();
    });

    it('counts a card left open for ages as two minutes at most', async () => {
        vi.useFakeTimers({toFake: ['Date']});
        vi.setSystemTime(new Date('2026-01-01T10:00:00Z'));
        const calls = fakeServer();
        const {engine, stop} = start([card(1)]);
        vi.setSystemTime(new Date('2026-01-01T18:00:00Z'));
        engine.reveal();
        engine.grade('REMEMBERED');
        vi.useRealTimers();
        await settle();
        expect(calls.find((c) => c.url === '/api/reviews')!.body!.durationMs).toBe(120_000);
        expect(engine.getSnapshot().done?.seconds).toBe(120);
        stop();
    });

    it('times a typed answer too', async () => {
        vi.useFakeTimers({toFake: ['Date']});
        vi.setSystemTime(new Date('2026-01-01T10:00:00Z'));
        const calls = fakeServer({review: (body) => ({entryId: body.entryId as number, result: 'REMEMBERED', verdict: 'EXACT', expected: 'hola', nextCard: null})});
        const {engine, stop} = start([card(1, {exercise: 'TYPING', answer: null})]);
        vi.setSystemTime(new Date('2026-01-01T10:00:06Z'));
        await engine.check('hola');
        expect(calls.find((c) => c.url === '/api/reviews')!.body).toMatchObject({answer: 'hola', durationMs: 6000});
        stop();
    });

    it('asks only for the entries of a label when one is chosen', async () => {
        const calls = fakeServer({batches: [[card(1)]]});
        const {stop} = start([], {initial: null, tag: 'viaje', mode: 'PRACTICE'});
        await settle();
        expect(calls.find((c) => c.url.startsWith('/api/session?'))!.url).toContain('tag=viaje');
        stop();
    });
});
