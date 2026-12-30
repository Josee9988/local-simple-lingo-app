import {answers, sendAnswer} from './answers';
import {api, queryString} from './api';
import {confetti} from './fx';
import type {Outbox, OutboxState} from './outbox';
import type {Outcome, Result, SessionMode, StudyCard, Summary} from './types';

/**
 * The review loop, without any screen. One page, no reloads, almost no clicks, and nothing to save:
 *
 *  - the first batch can arrive inside the page, so the first card is there when the page is;
 *  - the first batch is the daily quiz (about 90 seconds); then "keep practising" fetches more, for as long as you like;
 *  - every answer is sent the moment it is given (and parked in storage if the network is down), so
 *    closing the tab at any point loses nothing;
 *  - a card you fail comes back a few cards later in the same session, as a short learning step;
 *  - words are graded with two buttons (plus "easy"); notes and photos with three: yes, half, no.
 *
 * The screen only draws a `Snapshot` and calls the methods; the rules live here, where they can be tested.
 */
export type Phase = 'loading' | 'prompt' | 'revealed' | 'typing' | 'busy' | 'feedback' | 'done' | 'empty' | 'error';
export type Kind = 'good' | 'bad' | 'hard' | 'easy';

/**
 * After how many other cards a failed one comes back. Not at once and not always the same: the first time after 4 to 7 cards, the second after 8 to 12,
 * so a session does not feel like the same few words on a loop. (If the session is shorter than that, it comes back at the end.)
 */
export function requeueGap(attempt: number, random: () => number = Math.random): number {
    return attempt === 0 ? 4 + Math.floor(random() * 4) : 8 + Math.floor(random() * 5);
}

const MAX_CARD_MS = 120_000; // a card open longer than this was left open: it counts as two minutes
const MAX_REQUEUES = 2; // a failed card returns at most this many times per session
const PRACTICE_BATCH = 6; // small batches, fetched early: what comes next follows how the last answers went
const REFILL_AT = 3; // fetch more when this few are left
const MAX_EXCLUDED = 300; // cards already seen that a request names: more would not fit in an address
const KIND: Record<Result, Kind> = {STRUGGLED: 'bad', HARD: 'hard', REMEMBERED: 'good', EASY: 'easy'};

interface Item {
    card: StudyCard;
    requeues: number;
    ready?: Promise<StudyCard | null>;
    segment?: number;
}

export interface Snapshot {
    phase: Phase;
    card: StudyCard | null;
    /** Changes every time a card is put on screen, so the screen can play its entrance. */
    cardKey: number;
    revealed: boolean;
    /** The learner chose to type the answer on a card to reveal: the answer box stays on screen while it is checked. */
    typedAttempt: boolean;
    segments: string[];
    quizDone: boolean;
    answered: number;
    sync: OutboxState;
    flash: 'good' | 'bad' | null;
    feedback: {success: boolean; exact: boolean; expected: string | null} | null;
    /** The round that just ended: how many answers were right, how many in all, and the seconds it took. */
    done: {good: number; total: number; ratio: number; seconds: number} | null;
    empty: {finished: boolean; mode: SessionMode; answered: number} | null;
    nextDueAt: string | null;
    error: string | null;
}

export interface EngineOptions {
    mode: SessionMode;
    size: number | null;
    language: string | null;
    /** Only entries with this label. */
    tag?: string | null;
    initial: StudyCard[] | null;
    /** Source of randomness (a test passes a fixed one). */
    random?: () => number;
    /** Where answers are saved: the page's own queue, unless a test brings another. */
    outbox?: Outbox<Outcome>;
    /** The old card flies off as a clone, so the next one can be answered immediately. */
    onFly: (kind: Kind) => void;
    onError: (kind: 'save' | 'check', message: string) => void;
}

export class SessionEngine {
    private snapshot: Snapshot = {
        phase: 'loading', card: null, cardKey: 0, revealed: false, typedAttempt: false, segments: [], quizDone: false, answered: 0,
        sync: {pending: 0, inFlight: 0}, flash: null, feedback: null, done: null, empty: null, nextDueAt: null, error: null,
    };
    private listeners = new Set<() => void>();
    private mode: SessionMode;
    private queue: Item[] = [];
    private current: Item | null = null;
    private seen = new Set<number>();
    private roundGood = 0;
    private roundTotal = 0;
    private roundMs = 0;
    private shownAt = 0;
    private lastMs = 0;
    private fetching: Promise<void> | null = null;
    private exhausted = false;
    private fetchError: string | null = null;
    private outcome: Outcome | null = null;
    private pendingSaves = new Set<Promise<unknown>>();
    private disposed = false;
    /** Names the answer to the card on screen: checking it again after a failure is the same answer, not another one. */
    private clientRef = '';
    private readonly outbox: Outbox<Outcome>;

    constructor(private readonly options: EngineOptions) {
        this.mode = options.mode;
        this.outbox = options.outbox ?? answers;
    }

    // ---- store contract (useSyncExternalStore) ----
    subscribe = (listener: () => void) => {
        this.listeners.add(listener);
        return () => {
            this.listeners.delete(listener);
        };
    };
    getSnapshot = () => this.snapshot;
    private set(patch: Partial<Snapshot>) {
        this.snapshot = {...this.snapshot, ...patch};
        this.listeners.forEach((listener) => listener());
    }

    get phase(): Phase {
        return this.snapshot.phase;
    }
    get currentCard(): StudyCard | null {
        return this.current?.card ?? null;
    }
    get isThreeLevels(): boolean {
        return this.current ? threeLevels(this.current.card) : false;
    }

    // ---- lifecycle ----
    run() {
        const stop = this.outbox.subscribe((sync) => this.set({sync}));
        void this.start();
        return () => {
            this.disposed = true;
            stop();
        };
    }

    /** Resolves when every answer given so far has reached the server (or has been parked). */
    async settled(): Promise<void> {
        await Promise.allSettled([...this.pendingSaves]);
    }

    // ---- saving: instant, parked when offline ----
    private track<T>(request: Promise<T>): Promise<T> {
        this.pendingSaves.add(request);
        void request.catch(() => undefined).finally(() => this.pendingSaves.delete(request));
        return request;
    }

    /** The question as it was on screen: by the time an answer arrives, the card may have moved on in another tab. */
    private question() {
        const {entryId, direction, exercise} = this.current!.card;
        return {entryId, direction, exercise, clientRef: this.clientRef, durationMs: this.took()};
    }

    /** Sends one answer. Resolves with the server's reply, or null if it was parked for later. */
    private save(result: Result): Promise<Outcome | null> {
        return this.track(this.outbox.submit({...this.question(), result, at: Date.now()}).catch((error: Error) => {
            this.options.onError('save', error.message);
            return null;
        }));
    }

    /** Typed answers need the verdict now, so they are never parked; what was already waiting goes first, to keep the order. */
    private saveNow(answer: string): Promise<Outcome | null> {
        const payload = {...this.question(), answer};
        return this.track(this.outbox.flush().then(() => sendAnswer(payload)).catch((error: Error) => {
            this.options.onError('check', error.message);
            return null;
        }));
    }

    // ---- loading batches ----
    private async fetchBatch(mode: SessionMode, size?: number | null): Promise<StudyCard[]> {
        await this.settled(); // the plan must see the answers just given
        return api.get<StudyCard[]>(`/api/session${queryString({mode, size, language: this.options.language, tag: this.options.tag, exclude: [...this.seen].slice(-MAX_EXCLUDED)})}`);
    }

    private enqueue(cards: StudyCard[]) {
        for (const card of cards) {
            this.seen.add(card.entryId);
            this.queue.push({card, requeues: 0});
        }
    }

    async start() {
        this.set({phase: 'loading', error: null});
        let cards = this.options.initial;
        // answers from another visit were still waiting: the cards that came with the page were chosen without them
        const waiting = this.outbox.pending() > 0;
        if (cards === null || waiting) {
            await this.outbox.flush();
            try {
                cards = await this.fetchBatch(this.options.mode, this.options.size);
            } catch (error) {
                if (this.disposed) return;
                if (cards === null) {
                    this.set({phase: 'error', error: (error as Error).message});
                    return;
                }
                // still offline: what came with the page will do
            }
            const answered = new Set(this.outbox.parked().map((payload) => payload.entryId)); // the server does not know yet
            cards = cards.filter((card) => !answered.has(card.entryId));
        }
        if (this.disposed) return;
        if (cards.length === 0) return this.showEmpty();
        this.enqueue(cards);
        this.set({segments: cards.map(() => 'pending')});
        void this.next();
    }

    /** After a failure to load: where the review was, or from the start if it had not begun. */
    async retry() {
        if (this.snapshot.quizDone) await this.keepPracticing();
        else await this.start();
    }

    private showEmpty() {
        if (this.disposed) return;
        const finished = this.snapshot.answered > 0;
        this.set({phase: 'empty', empty: {finished, mode: this.mode, answered: this.snapshot.answered}, nextDueAt: null});
        void this.loadNextDue();
        if (finished) confetti({count: 40});
    }

    /** No more cards, because there are none or because they could not be asked for: not the same thing to say. */
    private showNothingLeft() {
        if (this.fetchError === null || this.disposed) return this.showEmpty();
        this.set({phase: 'error', error: this.fetchError});
    }

    /** Tells the learner when the next card comes due, so they know when to come back. */
    private async loadNextDue() {
        try {
            await this.settled(); // the answer just given decides when the next card comes
            const {nextDueAt} = await api.get<Summary>(`/api/session/summary${queryString({language: this.options.language})}`);
            if (!this.disposed) this.set({nextDueAt});
        } catch {
            // a nicety: the page works without it
        }
    }

    /** Quietly fetches more while the learner still has cards to answer, so there is never a wait. */
    private topUp(): Promise<void> {
        if (this.fetching) return this.fetching;
        if (this.exhausted || !this.snapshot.quizDone || this.queue.length > REFILL_AT || this.mode === 'FAILED') return Promise.resolve();
        this.fetching = (async () => {
            try {
                const cards = await this.fetchBatch('PRACTICE', PRACTICE_BATCH);
                if (cards.length === 0) this.exhausted = true;
                this.enqueue(cards);
                this.fetchError = null;
            } catch (error) {
                this.fetchError = (error as Error).message; // keep going with what is queued; the next call tries again
            } finally {
                this.fetching = null;
            }
        })();
        return this.fetching;
    }

    // ---- moving through cards ----
    private async next(): Promise<void> {
        if (this.queue.length === 0) {
            if (!this.snapshot.quizDone) return this.checkpoint();
            await this.topUp();
            if (this.queue.length === 0) return this.showNothingLeft();
        }
        const item = this.queue.shift()!;
        this.current = item;
        if (item.ready) item.card = (await item.ready) ?? item.card; // a failed card comes back with its new direction and intervals
        if (this.disposed) return;
        void this.topUp();
        this.showCard();
    }

    private checkpoint() {
        if (this.disposed) return;
        this.mode = 'PRACTICE';
        const ratio = this.roundTotal ? this.roundGood / this.roundTotal : 0;
        this.set({quizDone: true, phase: 'done', done: {good: this.roundGood, total: this.roundTotal, ratio, seconds: Math.round(this.roundMs / 1000)}, nextDueAt: null});
        if (ratio >= 0.6) confetti({count: ratio === 1 ? 110 : 60});
        void this.loadNextDue();
        void this.topUp(); // warm up the next batch while the learner reads the summary
    }

    async keepPracticing() {
        this.set({phase: 'loading'});
        this.exhausted = false;
        await this.topUp();
        if (this.queue.length === 0) return this.showNothingLeft();
        this.roundGood = 0;
        this.roundTotal = 0;
        this.roundMs = 0;
        void this.next();
    }

    async practiceAnyway() {
        this.mode = 'PRACTICE';
        this.set({quizDone: true});
        await this.keepPracticing();
    }

    private showCard() {
        const item = this.current!;
        const {card} = item;
        let segments = this.snapshot.segments;
        if (!this.snapshot.quizDone) {
            const firstPending = segments.findIndex((s) => s === 'pending');
            if (firstPending >= 0) segments = segments.map((s, i) => (i === firstPending ? 'current' : s));
        }
        item.segment = segments.findIndex((s) => s === 'current');
        this.shownAt = Date.now();
        this.clientRef = crypto.randomUUID();
        const typing = card.exercise === 'TYPING';
        this.set({
            phase: typing ? 'typing' : 'prompt', card, cardKey: this.snapshot.cardKey + 1, revealed: false, typedAttempt: false, segments, flash: null, feedback: null, done: null, empty: null,
        });
        // A picture without notes has nothing to reveal: go straight to "did you get it?"
        if (!typing && card.type === 'IMAGE' && !card.answer) this.reveal();
    }

    reveal() {
        if (this.snapshot.phase !== 'prompt') return;
        this.set({phase: 'revealed', revealed: true});
    }

    // ---- grading ----
    /** Bookkeeping common to every answer; `outcomePromise` resolves with the server's reply (or null). */
    private answered(result: Result, kind: Kind, outcomePromise: Promise<Outcome | null>) {
        const item = this.current!;
        const success = result !== 'STRUGGLED';
        let segments = this.snapshot.segments;
        this.roundTotal++;
        this.roundMs += this.lastMs;
        if (success) {
            this.roundGood++;
        }
        if (!this.snapshot.quizDone && item.segment !== undefined && item.segment >= 0) {
            segments = segments.map((s, i) => (i === item.segment ? (success ? 'good' : 'bad') : s));
        }
        // A card you fail comes back a few cards later in this session: the first repetitions are the ones that count.
        if (!success && item.requeues < MAX_REQUEUES) {
            const ready = outcomePromise.then((outcome) => outcome?.nextCard ?? null);
            this.queue.splice(Math.min(requeueGap(item.requeues, this.options.random), this.queue.length), 0, {card: item.card, requeues: item.requeues + 1, ready});
            if (!this.snapshot.quizDone) segments = [...segments, 'pending']; // the quiz grows by one step
        }
        this.options.onFly(kind);
        this.set({answered: this.snapshot.answered + 1, segments});
        void this.next();
    }

    /** How long the card has been in front of the learner, within reason: a tab left open overnight says nothing about how long it takes. */
    private took(): number {
        this.lastMs = Math.min(Math.max(Date.now() - this.shownAt, 0), MAX_CARD_MS);
        return this.lastMs;
    }

    grade(result: Result) {
        if (this.snapshot.phase !== 'revealed' || !this.current) return;
        const card = this.current.card;
        if (result === 'EASY' && threeLevels(card)) return;
        if (result === 'HARD' && !threeLevels(card)) return;
        this.set({phase: 'busy'});
        this.answered(result, KIND[result], this.save(result));
    }

    /**
     * Checks a typed answer. Cards to practise by typing always come this way; a card to reveal can be answered this
     * way too, by choice, instead of revealing it (right: remembered; wrong: not remembered).
     */
    async check(typed: string) {
        const from = this.snapshot.phase;
        if ((from !== 'typing' && from !== 'prompt') || !this.current) return;
        this.set({phase: 'busy', typedAttempt: true});
        const outcome = await this.saveNow(typed);
        if (this.disposed) return;
        if (!outcome) {
            this.set({phase: from, typedAttempt: false});
            return;
        }
        this.outcome = outcome;
        const success = outcome.result !== 'STRUGGLED';
        if (outcome.verdict === 'EXACT') {
            this.set({feedback: {success: true, exact: true, expected: outcome.expected}, flash: 'good'});
            setTimeout(() => {
                if (!this.disposed) this.answered(outcome.result, 'good', Promise.resolve(outcome));
            }, 380);
            return;
        }
        this.set({phase: 'feedback', feedback: {success, exact: false, expected: outcome.expected}, flash: success ? 'good' : 'bad'});
    }

    continueAfterFeedback() {
        if (this.snapshot.phase !== 'feedback' || !this.outcome) return;
        const outcome = this.outcome;
        this.set({phase: 'busy'});
        this.answered(outcome.result, outcome.result !== 'STRUGGLED' ? 'good' : 'bad', Promise.resolve(outcome));
    }
}

export function threeLevels(card: StudyCard): boolean {
    return card.type === 'NOTE' || card.type === 'IMAGE';
}
