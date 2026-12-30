import {GAPS, NOTES, PACKS, PICTURES, TAGS, WORDS, type Speaks, type Studies} from './data';
import {FLAG_CODES, LEVEL, gradient, studiedBy} from './learner';
import {fold} from '../src/lib/format';
import {HOLE} from '../src/lib/speech';
import type {About, Backup, CardState, EarnedProfile, Entry, EntryType, Facets, Intervals, Next, Outcome, Overview, PackInfo, Period, Profile, Result, SessionMode, Stats, StudyCard, Summary} from '../src/lib/types';
import {version} from '../package.json';

/**
 * The server of the demo, inside the page: an invented learner with a few months of reviews behind them. Everything that only looks
 * (lists, searches, statistics) and the review itself work, with rules that resemble the real ones; whatever would change the
 * learner's data is refused (`null`), and the page then says that this is a demo. Reloading the page starts again.
 */
const DAY = 86_400_000;
const HISTORY_DAYS = 160;
/** A few days off, a while ago: a streak that has never been broken would not be believable. */
const DAYS_OFF = new Set([47, 48, 49, 50]);
const STILL_NEW = 14;
const NEW_A_DAY = 8;
const GOAL = 20;
const LEECH_LAPSES = 10;
const HARD_FROM = 7;
const MEMORY_LIMITS = [1, 3, 7, 14, 30, 90];

interface Item {
    id: number;
    language: Studies;
    front: string;
    back: string;
    type: EntryType;
    tags: string[];
    packId: string | null;
    picture: string | null;
    createdAt: number;
    suspended: boolean;
    state: CardState;
    dueAt: number;
    lastAt: number | null;
    stability: number;
    difficulty: number;
    lapses: number;
    reviews: number;
    failures: number;
    forward: boolean;
}

interface Log {
    id: number;
    at: number;
    result: Result;
    before: CardState;
    ms: number;
}

/** The same numbers every time: the demo looks the same to everybody. */
function seeded(seed: number): () => number {
    let a = seed;
    return () => {
        a = (a + 0x6d2b79f5) | 0;
        let t = Math.imul(a ^ (a >>> 15), 1 | a);
        t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
        return ((t ^ (t >>> 14)) >>> 0) / 4_294_967_296;
    };
}

/** Midnight of the day `back` days before `time`, by the clock of the visitor (days are not always 24 hours long). */
function midnight(time: number, back = 0): number {
    const date = new Date(time);
    return new Date(date.getFullYear(), date.getMonth(), date.getDate() - back).getTime();
}
const daysBetween = (from: number, to: number) => Math.round((midnight(to) - midnight(from)) / DAY);
function isoDay(time: number): string {
    const date = new Date(time);
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

const BLANK = /\{\{(.+?)}}/g;
const isGap = (item: Item) => item.type === 'CARD' && item.front.includes('{{');

/** What an answer does to a card. Simpler than FSRS, but it behaves alike: what you know goes further away each time. */
export function schedule(item: Pick<Item, 'state' | 'stability' | 'difficulty' | 'lapses'>, result: Result): {state: CardState; stability: number; difficulty: number; lapses: number; wait: number} {
    const harder = {STRUGGLED: 1.2, HARD: 0.4, REMEMBERED: -0.15, EASY: -0.8}[result];
    const difficulty = Math.min(10, Math.max(1, item.difficulty + harder));
    if (result === 'STRUGGLED') {
        const known = item.state === 'REVIEW';
        return {state: known || item.state === 'RELEARNING' ? 'RELEARNING' : 'LEARNING', stability: Math.max(0.5, item.stability * 0.3), difficulty, lapses: item.lapses + (known ? 1 : 0), wait: 10 * 60_000};
    }
    const stability = item.state === 'NEW' ? {HARD: 1, REMEMBERED: 3, EASY: 9}[result]
        : item.state === 'REVIEW' ? Math.min(120, Math.max(1, item.stability) * {HARD: 1.2, REMEMBERED: 2.1, EASY: 3.2}[result])
            : {HARD: 1, REMEMBERED: 2, EASY: 5}[result];
    return {state: 'REVIEW', stability, difficulty, lapses: item.lapses, wait: Math.round(stability) * DAY};
}

/** Exactly right, right with a slip of one letter (in words long enough), or wrong. */
export function verdict(typed: string, expected: string): 'EXACT' | 'TYPO' | 'WRONG' {
    const clean = (text: string) => fold(text).replace(/[^\p{L}\p{N}\s]/gu, ' ').replace(/\s+/g, ' ').trim();
    const [a, b] = [clean(typed), clean(expected)];
    if (a === b) return 'EXACT';
    if (b.length < 4 || Math.abs(a.length - b.length) > 1) return 'WRONG';
    let i = 0;
    while (i < a.length && a[i] === b[i]) i++;
    let j = 0;
    while (j < Math.min(a.length, b.length) - i && a[a.length - 1 - j] === b[b.length - 1 - j]) j++;
    return Math.max(a.length, b.length) - i - j <= 1 ? 'TYPO' : 'WRONG';
}

function streaks(days: Set<string>, now: number) {
    let current = 0;
    let longest = 0;
    let freezes = 0;
    for (let back = HISTORY_DAYS; back >= 0; back--) {
        if (days.has(isoDay(midnight(now, back)))) {
            current++;
            if (current % 7 === 0 && freezes < 2) freezes++;
            longest = Math.max(longest, current);
        } else if (back > 0) {
            if (freezes > 0) freezes--;
            else current = 0;
        }
    }
    return {current, longest, freezes};
}

export interface DemoOptions {
    /** The language of the visitor: the interface and the translations. */
    base: string;
    supported: string[];
    /** Where the pictures of the site are. */
    asset: (path: string) => string;
    /** The texts of the interface in another language. */
    texts: (locale: string) => Promise<Record<string, string>>;
    /** Called when the visitor chooses another language of their own. */
    onBase?: (base: string) => void;
    now?: () => number;
}

export class DemoServer {
    private items: Item[] = [];
    private logs: Log[] = [];
    private base: string;
    private readonly now: () => number;

    constructor(private readonly options: DemoOptions) {
        this.base = options.base;
        this.now = options.now ?? Date.now;
        this.begin();
    }

    // ---- the invented past ----
    private begin() {
        const speaks = (this.options.supported.includes(this.base) ? this.base : 'en') as Speaks;
        const [first, second] = studiedBy(this.base);
        const now = this.now();
        const draft: Pick<Item, 'language' | 'front' | 'back' | 'type' | 'tags' | 'packId' | 'picture'>[] = [];
        const plain = {packId: null, picture: null, tags: [] as string[]};
        WORDS.forEach(({text, theme}, i) => {
            const language = i % 2 === 0 ? first : second;
            draft.push({
                ...plain, language, front: text[language], back: text[speaks], type: 'CARD', tags: theme ? [TAGS[theme][speaks]] : [],
                packId: i % 5 === 3 ? PACKS.find((pack) => pack.language === language)?.id ?? null : null,
            });
        });
        GAPS.forEach(({front, text}, i) => draft.push({...plain, language: i % 2 === 0 ? first : second, front: front[i % 2 === 0 ? first : second], back: text[speaks], type: 'CARD'}));
        NOTES.forEach(({front, text}, i) => draft.push({...plain, language: i % 2 === 0 ? first : second, front: front[i % 2 === 0 ? first : second], back: text[speaks], type: 'NOTE'}));
        for (const {name, title, text} of PICTURES) {
            const language = first === 'it' ? 'en' : first as 'en' | 'es';
            draft.push({...plain, language, front: title[language], back: text[speaks], type: 'IMAGE', picture: `/pics/landing-${language}-${name}.webp`});
        }

        // shuffled once, so that the list is not first the words, then the notes...
        const random = seeded(20_261);
        const order = draft.map((entry) => ({entry, at: random()})).sort((a, b) => a.at - b.at).map(({entry}) => entry);
        const known = order.length - STILL_NEW;
        this.logs = [];
        this.items = order.map((entry, i) => ({
            ...entry, id: i + 1, suspended: false, state: 'NEW', dueAt: now, lastAt: null, stability: 0, difficulty: 5, lapses: 0, reviews: 0, failures: 0, forward: true,
            createdAt: midnight(now, i < known ? HISTORY_DAYS - Math.floor((i * (HISTORY_DAYS - 12)) / known) : 6 - Math.floor((i - known) / 3)) + (9 + (i % 11)) * 3_600_000,
        }));

        for (let back = HISTORY_DAYS; back >= 0; back--) {
            if (DAYS_OFF.has(back)) continue;
            const start = midnight(now, back);
            const met = this.items.slice(0, known).filter((item) => item.createdAt < start + DAY);
            const target = back === 0 ? 8 : 7 + Math.floor(random() * 9) + ([0, 6].includes(new Date(start).getDay()) ? 4 : 0);
            const hour = [8, 13, 19, 21, 21, 22][Math.floor(random() * 6)];
            const waiting = met.filter((item) => item.state !== 'NEW' && item.dueAt < start + DAY);
            const fresh = met.filter((item) => item.state === 'NEW').slice(0, 4);
            const today = [...fresh, ...waiting].slice(0, target);
            while (met.length > 3 && today.length < target) today.push(met[Math.floor(random() * met.length)]); // "keep practising"
            today.forEach((item, i) => {
                // today's were done a little while ago, whatever time it is now
                const at = back === 0 ? Math.max(start, now - (today.length - i) * 40_000 - 60_000) : start + hour * 3_600_000 + i * 45_000 + Math.floor(random() * 20_000);
                const luck = random() + (item.id % 9 === 0 ? 0.12 : 0) - (back < 30 ? 0.03 : 0);
                const notes = item.type !== 'CARD';
                this.answer(item, luck > 0.86 ? 'STRUGGLED' : notes && luck > 0.62 ? 'HARD' : !notes && luck < 0.2 ? 'EASY' : 'REMEMBERED', at, 3_000 + Math.floor(random() * 8_000));
            });
        }
        // something to do today: a dozen cards whose time has just come
        this.items.filter((item) => item.state === 'REVIEW' && item.lastAt! < midnight(now)).sort((a, b) => a.dueAt - b.dueAt).slice(0, 12)
            .forEach((item, i) => { item.dueAt = Math.min(item.dueAt, now - (i + 1) * 60_000); });
        const paused = this.items.filter((item) => item.state === 'REVIEW' && item.dueAt > now).at(-1);
        if (paused) paused.suspended = true;
    }

    private answer(item: Item, result: Result, at: number, ms: number) {
        this.logs.push({id: item.id, at, result, before: item.state, ms});
        const next = schedule(item, result);
        Object.assign(item, {state: next.state, stability: next.stability, difficulty: next.difficulty, lapses: next.lapses, dueAt: at + next.wait, lastAt: at, forward: !item.forward});
        item.reviews++;
        if (result === 'STRUGGLED') item.failures++;
    }

    // ---- views ----
    private entry(item: Item): Entry {
        const fresh = item.state === 'NEW';
        const picture = item.picture && this.options.asset(item.picture);
        return {
            id: item.id, language: item.language, front: item.front, back: item.back, type: item.type, typeOverridden: false, state: item.state, level: this.typing(item) ? 'TYPING' : 'CHECKBOX',
            dueAt: new Date(item.dueAt).toISOString(), lastReviewedAt: item.lastAt ? new Date(item.lastAt).toISOString() : null, lapses: item.lapses, reviews: item.reviews, failures: item.failures,
            difficulty: fresh ? null : item.difficulty, stability: fresh ? null : item.stability, recall: fresh ? null : this.recall(item), leech: item.lapses >= LEECH_LAPSES, suspended: item.suspended,
            createdAt: new Date(item.createdAt).toISOString(), imageUrl: picture, thumbnailUrl: picture, starter: item.packId !== null, packId: item.packId, tags: item.tags,
        };
    }

    private typing = (item: Item) => item.type === 'CARD' && item.state === 'REVIEW' && item.stability >= 30;
    private recall = (item: Item) => 0.9 ** (Math.max(0, this.now() - (item.lastAt ?? this.now())) / DAY / Math.max(item.stability, 0.5));
    private isDue = (item: Item) => !item.suspended && item.state !== 'NEW' && item.dueAt <= this.now();
    private of = (language: string | null) => (language ? this.items.filter((item) => item.language === language) : this.items);
    private logsOf(language: string | null): Log[] {
        if (!language) return this.logs;
        const ids = new Set(this.of(language).map((item) => item.id));
        return this.logs.filter((log) => ids.has(log.id));
    }

    private card(item: Item): StudyCard {
        const gap = isGap(item);
        const forward = gap || item.type !== 'CARD' || item.forward;
        const typing = this.typing(item);
        const now = this.now();
        const next = (result: Result): Next => {
            const {wait} = schedule(item, result);
            return {seconds: Math.round(wait / 1000), days: daysBetween(now, now + wait)};
        };
        const intervals: Intervals = {struggled: next('STRUGGLED'), hard: next('HARD'), remembered: next('REMEMBERED'), easy: next('EASY')};
        return {
            entryId: item.id, language: item.language, direction: forward ? 'FORWARD' : 'BACKWARD', exercise: typing ? 'TYPING' : 'CHECKBOX', type: item.type, state: item.state,
            prompt: gap ? item.front.replace(BLANK, HOLE) : forward ? item.front : item.back, answer: typing ? null : this.expected(item, forward), failures: item.failures,
            imageUrl: item.picture && this.options.asset(item.picture), intervals,
        };
    }

    private expected = (item: Item, forward: boolean) => (isGap(item) ? [...item.front.matchAll(BLANK)].map((match) => match[1]).join(' ') : forward ? item.back : item.front);

    private entries(query: URLSearchParams): Entry[] {
        const words = fold(query.get('q') ?? '').split(/\s+/).filter(Boolean);
        const [type, tag, sort] = [query.get('type'), query.get('tag'), query.get('sort')];
        const keep = this.filter(query.get('filter') ?? 'ALL');
        const found = this.of(query.get('language')).filter((item) => keep(item) && (!type || item.type === type) && (!tag || item.tags.includes(tag))
            && words.every((word) => fold(`${item.front} ${item.back}`).includes(word)));
        const by: Record<string, (a: Item, b: Item) => number> = {
            OLDEST: (a, b) => a.createdAt - b.createdAt,
            ALPHABETICAL: (a, b) => a.front.localeCompare(b.front),
            FAILED: (a, b) => b.failures - a.failures,
            HARD: (a, b) => b.difficulty - a.difficulty,
            RECALL: (a, b) => (a.state === 'NEW' ? 2 : this.recall(a)) - (b.state === 'NEW' ? 2 : this.recall(b)),
            DUE: (a, b) => a.dueAt - b.dueAt,
        };
        return found.sort(by[sort ?? ''] ?? ((a, b) => b.createdAt - a.createdAt)).map((item) => this.entry(item));
    }

    private filter(name: string): (item: Item) => boolean {
        const filters: Record<string, (item: Item) => boolean> = {
            DUE: this.isDue,
            NEW: (item) => item.state === 'NEW',
            LEARNING: (item) => item.state === 'LEARNING' || item.state === 'RELEARNING',
            REVIEW: (item) => item.state === 'REVIEW',
            FAILED: (item) => item.failures > 0,
            HARD: (item) => item.state !== 'NEW' && item.difficulty >= HARD_FROM,
            LEECH: (item) => item.lapses >= LEECH_LAPSES,
            SUSPENDED: (item) => item.suspended,
            OWN: (item) => item.packId === null,
            STARTER: (item) => item.packId !== null,
        };
        return filters[name] ?? (() => true);
    }

    private facets(language: string | null): Facets {
        const items = this.of(language);
        const count = (name: string) => items.filter(this.filter(name)).length;
        const type = (name: EntryType) => items.filter((item) => item.type === name).length;
        return {
            all: items.length, cards: type('CARD'), notes: type('NOTE'), images: type('IMAGE'), due: count('DUE'), newEntries: count('NEW'), learning: count('LEARNING'), graduated: count('REVIEW'),
            failed: count('FAILED'), hard: count('HARD'), leeches: count('LEECH'), suspended: count('SUSPENDED'), own: count('OWN'), starter: count('STARTER'),
        };
    }

    private summary(language: string | null): Summary {
        const items = this.of(language);
        const due = items.filter(this.isDue).length;
        const start = midnight(this.now());
        const metToday = this.logsOf(language).filter((log) => log.before === 'NEW' && log.at >= start).length;
        const newAvailable = Math.min(items.filter((item) => item.state === 'NEW').length, Math.max(0, NEW_A_DAY - metToday));
        const later = items.filter((item) => item.state !== 'NEW' && !item.suspended && item.dueAt > this.now()).map((item) => item.dueAt);
        return {due, newAvailable, pending: due + newAvailable, failed: items.filter(this.filter('FAILED')).length, nextDueAt: due === 0 && later.length ? new Date(Math.min(...later)).toISOString() : null};
    }

    private session(query: URLSearchParams): StudyCard[] {
        const mode = (query.get('mode') ?? 'SMART') as SessionMode;
        const language = query.get('language');
        const tag = query.get('tag');
        const seen = new Set(query.getAll('exclude').map(Number));
        const items = this.of(language).filter((item) => !item.suspended && !seen.has(item.id) && (!tag || item.tags.includes(tag)));
        const due = items.filter(this.isDue).sort((a, b) => a.dueAt - b.dueAt);
        const size = Number(query.get('size')) || 12;
        if (mode === 'FAILED') return items.filter((item) => item.failures > 0).sort((a, b) => b.failures / b.reviews - a.failures / a.reviews).slice(0, size).map((item) => this.card(item));
        const fresh = items.filter((item) => item.state === 'NEW');
        if (mode === 'PRACTICE') {
            const rest = items.filter((item) => item.state !== 'NEW' && !this.isDue(item)).sort((a, b) => this.recall(a) - this.recall(b));
            return [...due, ...rest, ...fresh].slice(0, size).map((item) => this.card(item));
        }
        // the daily quiz mixes: two cards that are due, then a new one
        const added = fresh.slice(0, Math.min(this.summary(language).newAvailable, 4));
        const plan: Item[] = [];
        while (plan.length < size && (due.length || added.length)) plan.push(...due.splice(0, 2), ...added.splice(0, 1));
        return plan.slice(0, size).map((item) => this.card(item));
    }

    private review(body: {entryId?: number; direction?: string; result?: Result; answer?: string; durationMs?: number}): Outcome | undefined {
        const item = this.items.find(({id}) => id === body.entryId);
        if (!item) return undefined;
        const expected = this.expected(item, body.direction !== 'BACKWARD');
        const typed = body.answer === undefined ? null : verdict(body.answer, expected);
        const result: Result = typed ? (typed === 'WRONG' ? 'STRUGGLED' : 'REMEMBERED') : body.result ?? 'REMEMBERED';
        this.answer(item, result, this.now(), body.durationMs ?? 6_000);
        return {entryId: item.id, result, verdict: typed, expected: typed ? expected : null, nextCard: result === 'STRUGGLED' ? this.card(item) : null};
    }

    private avgSeconds(): number | null {
        const last = this.logs.slice(-300);
        return last.length ? last.reduce((sum, log) => sum + log.ms, 0) / last.length / 1000 : null;
    }

    private overview(language: string | null): Overview {
        const summary = this.summary(language);
        const facets = this.facets(language);
        const start = midnight(this.now());
        const today = this.logs.filter((log) => log.at >= start);
        const here = this.logsOf(language).filter((log) => log.at >= start).length;
        const streak = streaks(new Set(this.logs.map((log) => isoDay(log.at))), this.now());
        return {
            ...summary, total: facets.all, newCards: facets.newEntries, learning: facets.learning, graduated: facets.graduated, reviewedToday: today.length,
            rememberedToday: today.filter((log) => log.result !== 'STRUGGLED').length, streak: streak.current, progress: here + summary.pending ? here / (here + summary.pending) : 0, goal: GOAL,
            streakFreezes: streak.freezes, secondsToday: Math.round(today.reduce((sum, log) => sum + log.ms, 0) / 1000), avgSeconds: this.avgSeconds(),
        };
    }

    private stats(query: URLSearchParams): Stats {
        const asked = Number(query.get('range'));
        const range = asked === 90 || asked === 365 ? asked : 30;
        const language = query.get('language');
        const now = this.now();
        const logs = this.logsOf(language);
        const items = this.of(language);
        const good = (log: Log) => log.result !== 'STRUGGLED';
        const sum = (list: Log[]) => ({reviews: list.length, remembered: list.filter(good).length});
        const byDay = new Map<string, Log[]>();
        for (const log of logs) byDay.set(isoDay(log.at), [...(byDay.get(isoDay(log.at)) ?? []), log]);
        const days = <T,>(count: number, value: (date: string, list: Log[]) => T) => Array.from({length: count}, (_, i) => {
            const date = isoDay(midnight(now, count - 1 - i));
            return value(date, byDay.get(date) ?? []);
        });
        const seconds = (list: Log[]) => Math.round(list.reduce((n, log) => n + log.ms, 0) / 1000);
        const period = (list: Log[]): Period => ({...sum(list), activeDays: new Set(list.map((log) => isoDay(log.at))).size, seconds: seconds(list)});
        const start = midnight(now, range - 1);
        const inside = logs.filter((log) => log.at >= start);
        const graduated = inside.filter((log) => log.before === 'REVIEW');
        const slots = (count: number, slot: (date: Date) => number) => Array.from({length: count}, (_, i) => sum(logs.filter((log) => slot(new Date(log.at)) === i)));
        const today = byDay.get(isoDay(now)) ?? [];
        const streak = streaks(new Set(this.logs.map((log) => isoDay(log.at))), now);
        const facets = this.facets(language);
        const state = (name: CardState) => items.filter((item) => item.state === name).length;
        const answers = (name: Result) => inside.filter((log) => log.result === name).length;
        const memory = MEMORY_LIMITS.map(() => 0).concat(0);
        for (const item of items) if (item.state !== 'NEW') memory[MEMORY_LIMITS.filter((limit) => item.stability >= limit).length]++;
        const firstSeen = logs.filter((log) => log.before === 'NEW').map((log) => log.at);
        const kinds = new Map<string, Stats['byKind'][number]>();
        const recent = midnight(now, 89);
        for (const log of logs) {
            if (log.at < recent) continue;
            const item = this.items[log.id - 1];
            const kind = kinds.get(`${item.type}-${item.language}`) ?? {type: item.type, language: item.language, reviews: 0, remembered: 0};
            kind.reviews++;
            if (good(log)) kind.remembered++;
            kinds.set(`${item.type}-${item.language}`, kind);
        }
        return {
            byState: {NEW: state('NEW'), LEARNING: state('LEARNING'), REVIEW: state('REVIEW'), RELEARNING: state('RELEARNING')},
            entries: facets.all, cards: facets.cards, notes: facets.notes, images: facets.images,
            reviewedToday: today.length, rememberedToday: today.filter(good).length, streakDays: streak.current,
            retention30: graduated.length ? graduated.filter(good).length / graduated.length : null,
            daily: days(range, (date, list) => ({date, ...sum(list)})),
            forecast: Array.from({length: 14}, (_, i) => ({
                date: isoDay(midnight(now, -i)),
                due: items.filter((item) => item.state !== 'NEW' && !item.suspended && Math.max(0, daysBetween(now, item.dueAt)) === i).length,
            })),
            hardest: items.filter((item) => item.failures > 0).sort((a, b) => b.failures - a.failures).slice(0, 10)
                .map(({id, front, back, failures, reviews, language: code, lapses}) => ({id, front, back, failures, reviews, language: code, leech: lapses >= LEECH_LAPSES})),
            totalReviews: logs.length, longestStreak: streak.longest, bestDay: Math.max(0, ...[...byDay.values()].map((list) => list.length)), activeDays: byDay.size,
            activity: days(182, (date, list) => ({date, ...sum(list)})),
            answers: {STRUGGLED: answers('STRUGGLED'), HARD: answers('HARD'), REMEMBERED: answers('REMEMBERED'), EASY: answers('EASY')},
            byHour: slots(24, (date) => date.getHours()), byWeekday: slots(7, (date) => (date.getDay() + 6) % 7), memory,
            growth: Array.from({length: 60}, (_, i) => {
                const day = midnight(now, 59 - i);
                return {date: isoDay(day), value: firstSeen.filter((at) => at < midnight(day, -1)).length};
            }),
            byKind: [...kinds.values()], range, previous: period(logs.filter((log) => log.at < start && log.at >= midnight(now, 2 * range - 1))), period: period(inside),
            time: days(range, (date, list) => ({date, value: seconds(list)})), secondsToday: seconds(today), avgSeconds: this.avgSeconds(), streakFreezes: streak.freezes,
        };
    }

    profile(): Profile {
        return {
            baseLanguage: this.base, uiLanguage: this.base, onboarded: true, starterMaterial: true, supportedUi: this.options.supported, dailyGoal: GOAL, desiredRetention: 0.9,
            languages: studiedBy(this.base).map((code) => ({code, level: LEVEL, entries: this.of(code).length, fixed: this.of(code).filter((item) => item.packId === null).length})),
        };
    }

    private packs(): PackInfo[] {
        const language = this.base === 'es' ? 'es' : 'en';
        const studied: string[] = studiedBy(this.base);
        return PACKS.filter((pack) => studied.includes(pack.language))
            .map(({id, language: code, entries, added, title, examples}) => ({id, language: code, level: LEVEL, title: title[language], entries, alreadyAdded: added, examples, visible: true}));
    }

    private tags(language: string | null) {
        const counts = new Map<string, number>();
        for (const item of this.of(language)) for (const tag of item.tags) counts.set(tag, (counts.get(tag) ?? 0) + 1);
        return [...counts].map(([tag, entries]) => ({tag, entries})).sort((a, b) => b.entries - a.entries || a.tag.localeCompare(b.tag));
    }

    /** The words of the demo as a little dictionary: enough to see how a translation is suggested while you type. */
    private dictionary(from: string, to: string): Record<string, string> {
        const words: Record<string, string> = {};
        for (const {text} of WORDS) {
            const [key, value] = [text[from as Speaks], text[to as Speaks]];
            if (!key || !value) continue;
            const bare = key.toLowerCase().replace(/^(el|la|the|to|il|lo|le|der|die|das|o|a) /, '');
            if (!/\s/.test(bare)) words[bare] = value;
        }
        return words;
    }

    private about(): About {
        return {
            name: 'SimpleLingo', version, buildTime: null, buildId: 'demo', commit: 'unknown', java: 'Java 25', springBoot: '4.2', os: 'GitHub Pages (demo)', database: 'PostgreSQL 16', ownDatabase: true,
            mode: 'desktop', dataDir: '~/.simplelingo', backupDir: '~/.simplelingo/backups', startedAt: new Date(this.now()).toISOString(), timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
            languages: this.options.supported.length,
        };
    }

    private backups(): Backup[] {
        return [0, 1, 2].map((back) => {
            const at = midnight(this.now(), back);
            return {name: `simplelingo-${isoDay(at)}.json.gz`, bytes: 48_600 - back * 700, createdAt: new Date(at).toISOString()};
        });
    }

    private earned(ids: string[]): EarnedProfile[] {
        return ids.map((id, i) => ({id, earnedOn: isoDay(midnight(this.now(), 3 + i * 9))}));
    }

    /**
     * Answers one request: what the real server would say, `undefined` when there is no such thing, or `null` when it is something
     * that the demo does not do.
     */
    async handle(method: string, path: string, query: URLSearchParams, body: unknown): Promise<unknown> {
        if (method === 'POST' && path === '/api/reviews') return this.review(body as Parameters<DemoServer['review']>[0]);
        if (method === 'POST' && path === '/api/profiles') return this.earned((body as {ids?: string[]})?.ids ?? []); // the page asks by itself
        if (method === 'PUT' && path === '/api/profile') {
            const base = (body as {baseLanguage?: string})?.baseLanguage;
            if (!base || Object.keys(body as object).length > 1 || !this.options.supported.includes(base)) return null;
            this.base = base;
            this.options.onBase?.(base);
            this.begin();
            return this.profile();
        }
        if (method !== 'GET' && method !== 'HEAD') return null;

        const language = query.get('language');
        const dictionary = /^\/api\/dictionary\/(\w+)\/(\w+)$/.exec(path);
        if (dictionary) return this.dictionary(dictionary[1], dictionary[2]);
        switch (path) {
            case '/api/profile': return this.profile();
            case '/api/overview': return this.overview(language);
            case '/api/entries': return this.entries(query);
            case '/api/entries/facets': return this.facets(language);
            case '/api/entries/tags': return this.tags(language);
            case '/api/session': return this.session(query);
            case '/api/session/summary': return this.summary(language);
            case '/api/stats': return this.stats(query);
            case '/api/packs': return this.packs();
            case '/api/packs/other-levels': return {removable: 0, kept: 0};
            case '/api/backups': return this.backups();
            case '/api/about': return this.about();
            case '/api/languages/catalog': return ['ar', 'ca', 'de', 'el', 'en', 'es', 'eu', 'fr', 'gl', 'it', 'ja', 'ko', 'nl', 'pl', 'pt', 'ru', 'sv', 'tr', 'uk', 'zh'];
            case '/api/ui/flag': return {gradient: gradient(query.get('scope') ?? this.base)};
            case '/api/ui/flags': return FLAG_CODES.map((code) => ({language: code, gradient: gradient(code)}));
            case '/api/ui/bundle': return {locale: this.base, messages: await this.options.texts(this.base)};
            default: return undefined;
        }
    }
}
