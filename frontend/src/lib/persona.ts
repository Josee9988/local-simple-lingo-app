import type {Stats} from './types';

/**
 * The learner profile: from how somebody studies (pace, schedule, answers, memory, collection) the statistics page names a type of
 * student, "the steady one", "the night owl", "the collector"... Pure functions with no DOM, so every profile can be tested.
 *
 * `profileOf` boils the statistics down to a few numbers; each `Persona` is a rule over them. The rules are ordered, the first that
 * fits is the main profile (so the rare and the striking come before the common ones) and the next ones that fit are shown as
 * "you are also". Every persona carries an `example`: a profile that must resolve to it, which keeps all of them reachable.
 */
export type Group = 'state' | 'milestone' | 'quality' | 'memory' | 'trend' | 'time' | 'week' | 'pace' | 'content' | 'level';

export interface Profile {
    /** every review ever */
    total: number;
    /** days with at least one review, ever */
    days: number;
    /** days studied in the last 28 */
    recent: number;
    streak: number;
    longest: number;
    bestDay: number;
    /** reviews on an average day studied (last 26 weeks) */
    perDay: number;
    today: number;
    /** days since the last review */
    idle: number;
    /** days between the first review of the last 26 weeks and the last */
    tenure: number;
    /** answers in the last 30 days, and how they split (shares 0..1) */
    answered: number;
    easy: number;
    hard: number;
    struggled: number;
    /** reviews that have an hour, and the shares by part of the day: 5-11, 12-17, 18-22, 23-4 */
    sample: number;
    morning: number;
    afternoon: number;
    evening: number;
    night: number;
    peakHour: number;
    /** hours of the day with a real share of the reviews */
    hoursUsed: number;
    /** share of the reviews on Saturday and Sunday */
    weekend: number;
    /** the busiest day of the week (0 = Monday), its share, and the share of the quietest */
    topWeekday: number;
    topShare: number;
    minShare: number;
    entries: number;
    /** entries studied for the first time in the last 60 days */
    growth: number;
    languages: number;
    /** how many kinds of entry are in use, their shares of the reviews, and the smallest of the three (0 unless all are used) */
    kinds: number;
    cardShare: number;
    noteShare: number;
    imageShare: number;
    balance: number;
    /** share of the studied entries expected to be remembered for 30+ days / for under 3 days */
    longShare: number;
    shortShare: number;
    /** entries waiting for review */
    overdue: number;
    /** times the most-missed entry has been missed */
    topFail: number;
    /** change in the share remembered, last fortnight against the one before (points), and in the number of reviews (ratio) */
    accTrend: number;
    volTrend: number;
}

export type Kind = 'int' | 'percent' | 'hour' | 'ratio' | 'signed' | 'weekday';
export interface SignalValue {
    key: string;
    kind: Kind;
    n: number;
}

export interface Persona {
    id: string;
    group: Group;
    emoji: string;
    test: (p: Profile) => boolean;
    /** changes to {@link NEUTRAL} that make this persona the main one */
    example: Partial<Profile>;
}

/** Reviews each fortnight needs before a trend between them means anything. */
const TREND_REVIEWS = 150;

const share = (part: number, whole: number) => (whole > 0 ? part / whole : 0);
const sum = (values: number[]) => values.reduce((n, v) => n + v, 0);
const index = (values: number[], best: (a: number, b: number) => boolean) => values.reduce((at, v, i) => (best(v, values[at]) ? i : at), 0);

export function profileOf(stats: Stats): Profile {
    const activity = stats.activity;
    const studied = activity.flatMap((d, i) => (d.reviews > 0 ? [i] : []));
    const last = activity.length - 1;
    const activeInWindow = studied.length;
    const windowReviews = sum(activity.map((d) => d.reviews));

    const answers = stats.answers;
    const answered = answers.EASY + answers.REMEMBERED + answers.HARD + answers.STRUGGLED;

    const hours = stats.byHour.map((h) => h.reviews);
    const sample = sum(hours);
    const part = (from: number, to: number) => share(sum(hours.filter((_, h) => (from <= to ? h >= from && h <= to : h >= from || h <= to))), sample);

    const weekdays = stats.byWeekday.map((d) => d.reviews);
    const week = sum(weekdays);
    const top = index(weekdays, (a, b) => a > b);

    const kindReviews = (type: string) => sum(stats.byKind.filter((k) => k.type === type).map((k) => k.reviews));
    const kindTotal = sum(stats.byKind.map((k) => k.reviews));
    const shares = [kindReviews('CARD'), kindReviews('NOTE'), kindReviews('IMAGE')].map((n) => share(n, kindTotal));

    const languageReviews = new Map<string, number>();
    for (const k of stats.byKind) languageReviews.set(k.language, (languageReviews.get(k.language) ?? 0) + k.reviews);

    const memory = stats.memory;
    const memoryTotal = sum(memory);

    const recentDays = stats.daily.slice(-14);
    const previousDays = stats.daily.slice(-28, -14);
    const count = (days: Stats['daily']) => ({reviews: sum(days.map((d) => d.reviews)), remembered: sum(days.map((d) => d.remembered))});
    const now = count(recentDays);
    const before = count(previousDays);

    return {
        total: stats.totalReviews,
        days: stats.activeDays,
        recent: activity.slice(-28).filter((d) => d.reviews > 0).length,
        streak: stats.streakDays,
        longest: stats.longestStreak,
        bestDay: stats.bestDay,
        perDay: activeInWindow ? windowReviews / activeInWindow : 0,
        today: stats.reviewedToday,
        idle: studied.length ? last - studied[studied.length - 1] : 999,
        tenure: studied.length ? last - studied[0] : 0,
        answered,
        easy: share(answers.EASY, answered),
        hard: share(answers.HARD, answered),
        struggled: share(answers.STRUGGLED, answered),
        sample,
        morning: part(5, 11),
        afternoon: part(12, 17),
        evening: part(18, 22),
        night: part(23, 4),
        peakHour: sample ? index(hours, (a, b) => a > b) : 0,
        hoursUsed: hours.filter((n) => n > 0 && n >= sample * 0.015).length,
        weekend: share(weekdays[5] + weekdays[6], week),
        topWeekday: top,
        topShare: share(weekdays[top], week),
        minShare: week ? Math.min(...weekdays) / week : 0,
        entries: stats.entries,
        growth: stats.growth.length ? stats.growth[stats.growth.length - 1].value - stats.growth[0].value : 0,
        languages: [...languageReviews.values()].filter((n) => n >= 20).length,
        kinds: shares.filter((s) => s >= 0.02).length,
        cardShare: shares[0],
        noteShare: shares[1],
        imageShare: shares[2],
        balance: shares.every((s) => s > 0) ? Math.min(...shares) : 0,
        longShare: share(memory[5] + memory[6], memoryTotal),
        shortShare: share(memory[0] + memory[1], memoryTotal),
        overdue: stats.forecast[0]?.due ?? 0,
        topFail: stats.hardest[0]?.failures ?? 0,
        accTrend: now.reviews >= TREND_REVIEWS && before.reviews >= TREND_REVIEWS ? (now.remembered / now.reviews - before.remembered / before.reviews) * 100 : 0,
        volTrend: now.reviews >= TREND_REVIEWS && before.reviews >= TREND_REVIEWS ? now.reviews / before.reviews : 1,
    };
}

/** An ordinary student: none of the special rules fits it. */
export const NEUTRAL: Profile = {
    total: 400, days: 40, recent: 16, streak: 3, longest: 8, bestDay: 60, perDay: 30, today: 20, idle: 0, tenure: 90,
    answered: 300, easy: 0.2, hard: 0.1, struggled: 0.15,
    sample: 300, morning: 0.3, afternoon: 0.3, evening: 0.25, night: 0.15, peakHour: 15, hoursUsed: 10,
    weekend: 0.3, topWeekday: 1, topShare: 0.2, minShare: 0.05,
    entries: 300, growth: 10, languages: 1, kinds: 3, cardShare: 0.8, noteShare: 0.15, imageShare: 0.05, balance: 0.05,
    longShare: 0.2, shortShare: 0.3, overdue: 20, topFail: 3, accTrend: 0, volTrend: 1,
};

const measured = (p: Profile) => p.answered >= 60;
const timed = (p: Profile) => p.sample >= 60;
const rate = (p: Profile) => 1 - p.struggled;
const weekdayIs = (day: number) => (p: Profile) => timed(p) && p.topWeekday === day && p.topShare >= 0.3;

/** In priority order: the first that fits is the main profile. */
export const PERSONAS: Persona[] = [
    // where you are right now
    {id: 'newcomer', group: 'state', emoji: '🌱', test: (p) => p.total < 25, example: {total: 8}},
    {id: 'ghost', group: 'state', emoji: '👻', test: (p) => p.idle >= 30, example: {idle: 45}},
    {id: 'hibernator', group: 'state', emoji: '🐻', test: (p) => p.idle >= 10, example: {idle: 14}},
    {id: 'streakLost', group: 'state', emoji: '🔗', test: (p) => p.longest >= 14 && p.streak === 0 && p.idle >= 2, example: {longest: 20, streak: 0, idle: 3}},
    {id: 'comeback', group: 'state', emoji: '🔄', test: (p) => p.tenure > 40 && p.recent <= 4 && p.idle <= 3 && p.days >= 15, example: {recent: 3, idle: 0}},
    {id: 'tourist', group: 'state', emoji: '🧳', test: (p) => p.days <= 3, example: {days: 2}},
    {id: 'rookie', group: 'state', emoji: '🐣', test: (p) => p.tenure <= 21 && p.total < 150, example: {tenure: 10, total: 90}},

    // numbers few reach
    {id: 'legend', group: 'milestone', emoji: '🏆', test: (p) => p.total >= 20000, example: {total: 25000}},
    {id: 'titan', group: 'milestone', emoji: '🗿', test: (p) => p.total >= 10000, example: {total: 12000}},
    {id: 'immortal', group: 'milestone', emoji: '♾️', test: (p) => p.streak >= 365, example: {streak: 400, longest: 400}},
    {id: 'unstoppable', group: 'milestone', emoji: '🚂', test: (p) => p.streak >= 100, example: {streak: 120, longest: 120}},
    {id: 'ironclad', group: 'milestone', emoji: '🛡️', test: (p) => p.streak >= 30, example: {streak: 45, longest: 60}},
    {id: 'recordBreaker', group: 'milestone', emoji: '🚀', test: (p) => p.streak >= 7 && p.streak >= p.longest, example: {streak: 10, longest: 10}},
    {id: 'veteran', group: 'milestone', emoji: '🎖️', test: (p) => p.total >= 5000, example: {total: 6000}},
    {id: 'marathoner', group: 'milestone', emoji: '🏃', test: (p) => p.bestDay >= 400, example: {bestDay: 450}},
    {id: 'centurion', group: 'milestone', emoji: '💯', test: (p) => p.days >= 100 && p.recent >= 14, example: {days: 120}},

    // how you answer
    {id: 'prodigy', group: 'quality', emoji: '🧠', test: (p) => measured(p) && p.easy >= 0.6, example: {easy: 0.7}},
    {id: 'extremes', group: 'quality', emoji: '🎢', test: (p) => measured(p) && p.easy >= 0.25 && p.struggled >= 0.25, example: {easy: 0.3, struggled: 0.3}},
    {id: 'flawless', group: 'quality', emoji: '💎', test: (p) => measured(p) && p.struggled <= 0.02, example: {struggled: 0.01}},
    {id: 'perfectionist', group: 'quality', emoji: '📐', test: (p) => measured(p) && p.struggled <= 0.08 && p.hard <= 0.08, example: {struggled: 0.06, hard: 0.05}},
    {id: 'sniper', group: 'quality', emoji: '🎯', test: (p) => measured(p) && p.struggled <= 0.05, example: {struggled: 0.04}},
    {id: 'confident', group: 'quality', emoji: '😎', test: (p) => measured(p) && p.easy >= 0.4, example: {easy: 0.45}},
    {id: 'skeptic', group: 'quality', emoji: '🧐', test: (p) => measured(p) && p.hard >= 0.3, example: {hard: 0.35}},
    {id: 'doubter', group: 'quality', emoji: '🤔', test: (p) => measured(p) && p.hard >= 0.2, example: {hard: 0.22}},
    {id: 'tenacious', group: 'quality', emoji: '🐜', test: (p) => measured(p) && p.struggled >= 0.25 && p.accTrend >= 5, example: {struggled: 0.28, accTrend: 6}},
    {id: 'fighter', group: 'quality', emoji: '🥊', test: (p) => measured(p) && p.struggled >= 0.35, example: {struggled: 0.4}},

    // how long things stay
    {id: 'elephant', group: 'memory', emoji: '🐘', test: (p) => p.longShare >= 0.5 && p.entries >= 100, example: {longShare: 0.6}},
    {id: 'longhaul', group: 'memory', emoji: '🧭', test: (p) => p.longShare >= 0.3 && p.entries >= 100, example: {longShare: 0.35}},
    {id: 'goldfish', group: 'memory', emoji: '🐠', test: (p) => p.shortShare >= 0.7 && p.entries >= 100, example: {shortShare: 0.8}},

    // where you are heading
    {id: 'risingStar', group: 'trend', emoji: '🌟', test: (p) => p.accTrend >= 8, example: {accTrend: 10}},
    {id: 'distracted', group: 'trend', emoji: '🦋', test: (p) => p.accTrend <= -8, example: {accTrend: -10}},
    {id: 'accelerating', group: 'trend', emoji: '⚡', test: (p) => p.volTrend >= 2 && p.recent >= 5, example: {volTrend: 2.5}},
    {id: 'cooling', group: 'trend', emoji: '🧊', test: (p) => p.volTrend <= 0.4 && p.days >= 15, example: {volTrend: 0.3}},
    {id: 'improving', group: 'trend', emoji: '📈', test: (p) => p.accTrend >= 3, example: {accTrend: 4}},
    {id: 'slipping', group: 'trend', emoji: '🍃', test: (p) => p.accTrend <= -4, example: {accTrend: -5}},

    // when you study
    {id: 'clockwork', group: 'time', emoji: '⏰', test: (p) => timed(p) && p.hoursUsed <= 2 && p.total >= 100, example: {hoursUsed: 2}},
    {id: 'vampire', group: 'time', emoji: '🧛', test: (p) => timed(p) && p.night >= 0.3 && p.peakHour >= 2 && p.peakHour <= 4, example: {night: 0.5, peakHour: 3}},
    {id: 'owl', group: 'time', emoji: '🦉', test: (p) => timed(p) && p.night >= 0.4, example: {night: 0.5, peakHour: 0}},
    {id: 'midnight', group: 'time', emoji: '🌙', test: (p) => timed(p) && p.night >= 0.25, example: {night: 0.3, peakHour: 23}},
    {id: 'lastCall', group: 'time', emoji: '🔔', test: (p) => timed(p) && (p.peakHour === 22 || p.peakHour === 23), example: {peakHour: 22, evening: 0.5}},
    {id: 'earlyBird', group: 'time', emoji: '🐓', test: (p) => timed(p) && p.morning >= 0.6 && p.peakHour <= 8, example: {morning: 0.7, peakHour: 7}},
    {id: 'morning', group: 'time', emoji: '🌅', test: (p) => timed(p) && p.morning >= 0.6, example: {morning: 0.7, peakHour: 10}},
    {id: 'coffee', group: 'time', emoji: '☕', test: (p) => timed(p) && p.morning >= 0.45 && p.peakHour >= 9 && p.peakHour <= 11, example: {morning: 0.5, peakHour: 10}},
    {id: 'siesta', group: 'time', emoji: '🥘', test: (p) => timed(p) && p.afternoon >= 0.5 && p.peakHour >= 12 && p.peakHour <= 14, example: {afternoon: 0.55, peakHour: 13}},
    {id: 'afternoon', group: 'time', emoji: '🌤️', test: (p) => timed(p) && p.afternoon >= 0.6, example: {afternoon: 0.7, peakHour: 16}},
    {id: 'evening', group: 'time', emoji: '🌆', test: (p) => timed(p) && p.evening >= 0.6, example: {evening: 0.7, peakHour: 20}},
    {id: 'allHours', group: 'time', emoji: '🕰️', test: (p) => timed(p) && p.hoursUsed >= 18, example: {hoursUsed: 20}},

    // which days
    {id: 'weekender', group: 'week', emoji: '🏖️', test: (p) => timed(p) && p.weekend >= 0.6, example: {weekend: 0.7}},
    {id: 'monday', group: 'week', emoji: '🗓️', test: weekdayIs(0), example: {topWeekday: 0, topShare: 0.35}},
    {id: 'tuesday', group: 'week', emoji: '🍵', test: weekdayIs(1), example: {topWeekday: 1, topShare: 0.35}},
    {id: 'wednesday', group: 'week', emoji: '🐫', test: weekdayIs(2), example: {topWeekday: 2, topShare: 0.35}},
    {id: 'thursday', group: 'week', emoji: '🎒', test: weekdayIs(3), example: {topWeekday: 3, topShare: 0.35}},
    {id: 'friday', group: 'week', emoji: '🎉', test: weekdayIs(4), example: {topWeekday: 4, topShare: 0.35}},
    {id: 'saturday', group: 'week', emoji: '🛋️', test: weekdayIs(5), example: {topWeekday: 5, topShare: 0.35}},
    {id: 'sunday', group: 'week', emoji: '📖', test: weekdayIs(6), example: {topWeekday: 6, topShare: 0.35}},
    {id: 'weekdayer', group: 'week', emoji: '💼', test: (p) => timed(p) && p.weekend <= 0.04 && p.days >= 15, example: {weekend: 0.02}},
    {id: 'sevenDays', group: 'week', emoji: '🌈', test: (p) => timed(p) && p.minShare >= 0.1, example: {minShare: 0.12}},

    // how much, how often
    {id: 'sprinter', group: 'pace', emoji: '💨', test: (p) => p.bestDay >= 80 && p.bestDay >= p.perDay * 4, example: {bestDay: 150, perDay: 30}},
    {id: 'devourer', group: 'pace', emoji: '🦖', test: (p) => p.perDay >= 120, example: {perDay: 130, bestDay: 200}},
    {id: 'turbo', group: 'pace', emoji: '🏎️', test: (p) => p.perDay >= 80, example: {perDay: 90, bestDay: 150}},
    {id: 'overachiever', group: 'pace', emoji: '🔥', test: (p) => p.today >= 50 && p.today >= p.perDay * 2, example: {today: 70, perDay: 30}},
    {id: 'scholar', group: 'pace', emoji: '🎓', test: (p) => p.perDay >= 40 && p.recent >= 15, example: {perDay: 45, bestDay: 100}},
    {id: 'steady', group: 'pace', emoji: '🧱', test: (p) => p.recent >= 24, example: {recent: 26}},
    {id: 'methodical', group: 'pace', emoji: '🗂️', test: (p) => p.recent >= 18 && p.perDay <= 30, example: {recent: 20}},
    {id: 'minimalist', group: 'pace', emoji: '🍃', test: (p) => p.perDay <= 8 && p.days >= 20, example: {perDay: 6, bestDay: 20}},
    {id: 'casual', group: 'pace', emoji: '🛶', test: (p) => p.recent <= 8 && p.days >= 10, example: {recent: 6}},
    {id: 'relaxed', group: 'pace', emoji: '🧘', test: (p) => p.recent <= 14, example: {recent: 12}},

    // what you have gathered
    {id: 'collector', group: 'content', emoji: '🏛️', test: (p) => p.entries >= 3000, example: {entries: 3500}},
    {id: 'librarian', group: 'content', emoji: '📚', test: (p) => p.entries >= 1500, example: {entries: 1800}},
    {id: 'hoarder', group: 'content', emoji: '📦', test: (p) => p.entries >= 300 && p.total < p.entries, example: {entries: 600, total: 400}},
    {id: 'sower', group: 'content', emoji: '🌾', test: (p) => p.growth >= 100, example: {growth: 120}},
    {id: 'gardener', group: 'content', emoji: '🪴', test: (p) => p.growth >= 40, example: {growth: 50}},
    {id: 'polyglot', group: 'content', emoji: '🌍', test: (p) => p.languages >= 4, example: {languages: 4}},
    {id: 'trilingual', group: 'content', emoji: '🧩', test: (p) => p.languages === 3, example: {languages: 3}},
    {id: 'bilingual', group: 'content', emoji: '🔀', test: (p) => p.languages === 2, example: {languages: 2}},
    {id: 'visual', group: 'content', emoji: '🖼️', test: (p) => p.imageShare >= 0.3, example: {imageShare: 0.4, cardShare: 0.5}},
    {id: 'notetaker', group: 'content', emoji: '📝', test: (p) => p.noteShare >= 0.4, example: {noteShare: 0.5, cardShare: 0.4}},
    {id: 'purist', group: 'content', emoji: '🔤', test: (p) => p.kinds === 1 && p.cardShare >= 0.99 && p.total >= 200, example: {kinds: 1, cardShare: 1, noteShare: 0, imageShare: 0}},
    {id: 'allRounder', group: 'content', emoji: '🎛️', test: (p) => p.balance >= 0.15, example: {balance: 0.2, cardShare: 0.4, noteShare: 0.3, imageShare: 0.2}},
    {id: 'inboxZero', group: 'content', emoji: '✅', test: (p) => p.overdue === 0 && p.today >= 1 && p.total >= 100, example: {overdue: 0, today: 10}},
    {id: 'buried', group: 'content', emoji: '⛰️', test: (p) => p.overdue >= 200, example: {overdue: 250}},
    {id: 'backlog', group: 'content', emoji: '📬', test: (p) => p.overdue >= 80, example: {overdue: 100}},
    {id: 'stubborn', group: 'content', emoji: '🐐', test: (p) => p.topFail >= 12, example: {topFail: 15}},
    {id: 'nemesis', group: 'content', emoji: '🦹', test: (p) => p.topFail >= 8, example: {topFail: 9}},

    // when nothing above fits: how far along you are (always one of these)
    {id: 'brilliant', group: 'level', emoji: '✨', test: (p) => rate(p) >= 0.92 && p.total >= 500, example: {struggled: 0.07, total: 800, hard: 0.1}},
    {id: 'solid', group: 'level', emoji: '🪨', test: (p) => rate(p) >= 0.85 && p.total >= 300, example: {}},
    {id: 'seasoned', group: 'level', emoji: '🌳', test: (p) => p.total >= 2000, example: {total: 2500, struggled: 0.2}},
    {id: 'applied', group: 'level', emoji: '✏️', test: (p) => p.total >= 800, example: {total: 1000, struggled: 0.2}},
    {id: 'apprentice', group: 'level', emoji: '🔨', test: (p) => p.total >= 100 && rate(p) >= 0.7, example: {total: 200, entries: 150, struggled: 0.2}},
    {id: 'brave', group: 'level', emoji: '🦁', test: (p) => p.total >= 100, example: {total: 200, entries: 150, struggled: 0.32, easy: 0.1, hard: 0.1}},
    {id: 'beginner', group: 'level', emoji: '🎈', test: () => true, example: {total: 50, entries: 40, struggled: 0.2}},
];

export interface Result {
    main: Persona;
    /** the other profiles that fit, the most striking first: one per group, never the main one's group or the plain "level" ones */
    also: Persona[];
}

export function personaFor(p: Profile, alsoMax = 3): Result {
    const fits = PERSONAS.filter((persona) => persona.test(p));
    const [main, ...rest] = fits;
    // one per group, and none from the main one's own: "the night owl" and "the midnight scholar" say the same thing
    const taken = new Set<Group>([main.group, 'level']);
    const also = rest.filter((persona) => !taken.has(persona.group) && taken.add(persona.group));
    // somebody who has only just started has no habits to describe yet
    return {main, also: main.id === 'newcomer' ? [] : also.slice(0, alsoMax)};
}

const SIGNALS: Record<Group, ((p: Profile) => SignalValue)[]> = {
    state: [
        (p) => ({key: 'idle', kind: 'int', n: p.idle >= 999 ? 0 : p.idle}),
        (p) => ({key: 'reviews', kind: 'int', n: p.total}),
        (p) => ({key: 'days', kind: 'int', n: p.days}),
    ],
    milestone: [
        (p) => ({key: 'reviews', kind: 'int', n: p.total}),
        (p) => ({key: 'streak', kind: 'int', n: p.streak}),
        (p) => ({key: 'days', kind: 'int', n: p.days}),
    ],
    quality: [
        (p) => ({key: 'easy', kind: 'percent', n: p.easy}),
        (p) => ({key: 'hard', kind: 'percent', n: p.hard}),
        (p) => ({key: 'struggled', kind: 'percent', n: p.struggled}),
    ],
    memory: [
        (p) => ({key: 'longTerm', kind: 'percent', n: p.longShare}),
        (p) => ({key: 'retention', kind: 'percent', n: rate(p)}),
        (p) => ({key: 'entries', kind: 'int', n: p.entries}),
    ],
    trend: [
        (p) => ({key: 'accTrend', kind: 'signed', n: p.accTrend}),
        (p) => ({key: 'volTrend', kind: 'ratio', n: p.volTrend}),
        (p) => ({key: 'retention', kind: 'percent', n: rate(p)}),
    ],
    time: [
        (p) => ({key: 'peak', kind: 'hour', n: p.peakHour}),
        (p) => ({key: 'dayPart', kind: 'percent', n: Math.max(p.morning, p.afternoon, p.evening, p.night)}),
        (p) => ({key: 'hours', kind: 'int', n: p.hoursUsed}),
    ],
    week: [
        (p) => ({key: 'topDay', kind: 'weekday', n: p.topWeekday}),
        (p) => ({key: 'topShare', kind: 'percent', n: p.topShare}),
        (p) => ({key: 'weekend', kind: 'percent', n: p.weekend}),
    ],
    pace: [
        (p) => ({key: 'perDay', kind: 'int', n: Math.round(p.perDay)}),
        (p) => ({key: 'bestDay', kind: 'int', n: p.bestDay}),
        (p) => ({key: 'active', kind: 'int', n: p.recent}),
    ],
    content: [
        (p) => ({key: 'entries', kind: 'int', n: p.entries}),
        (p) => ({key: 'growth', kind: 'int', n: p.growth}),
        (p) => ({key: 'overdue', kind: 'int', n: p.overdue}),
    ],
    level: [
        (p) => ({key: 'reviews', kind: 'int', n: p.total}),
        (p) => ({key: 'retention', kind: 'percent', n: rate(p)}),
        (p) => ({key: 'days', kind: 'int', n: p.days}),
    ],
};

/** The figures that explain a profile of this group: three, in the same order every time. */
export const signalsOf = (group: Group, p: Profile): SignalValue[] => SIGNALS[group].map((signal) => signal(p));

export const SIGNAL_KEYS = [...new Set(Object.values(SIGNALS).flatMap((list) => list.map((signal) => signal(NEUTRAL).key)))];
export const GROUPS = [...new Set(PERSONAS.map((persona) => persona.group))];
