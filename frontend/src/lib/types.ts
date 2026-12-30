/** Shapes of the JSON the API speaks (see /v3/api-docs). */

export type Level = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2';
export type EntryType = 'CARD' | 'NOTE' | 'IMAGE';
export type CardState = 'NEW' | 'LEARNING' | 'REVIEW' | 'RELEARNING';
export type Result = 'STRUGGLED' | 'HARD' | 'REMEMBERED' | 'EASY';
export type SessionMode = 'SMART' | 'PRACTICE' | 'FAILED';

export interface StudyLanguage {
    code: string;
    level: Level | null;
    entries: number;
    /** Entries that keep the language in use (yours, and starter entries you have reviewed). */
    fixed?: number;
}

export interface Profile {
    baseLanguage: string;
    uiLanguage: string;
    onboarded: boolean;
    starterMaterial: boolean;
    languages: StudyLanguage[];
    supportedUi: string[];
    /** Reviews a day you aim for. */
    dailyGoal: number;
    /** How likely you want to remember a card when it comes back (0.70 to 0.97). */
    desiredRetention: number;
}

export interface Entry {
    id: number;
    language: string;
    front: string;
    back: string;
    type: EntryType;
    typeOverridden: boolean;
    state: CardState;
    level: 'CHECKBOX' | 'TYPING';
    dueAt: string;
    lastReviewedAt: string | null;
    lapses: number;
    reviews: number;
    failures: number;
    difficulty: number | null;
    stability: number | null;
    recall: number | null;
    leech: boolean;
    suspended: boolean;
    createdAt: string;
    imageUrl: string | null;
    thumbnailUrl: string | null;
    /** From the starter material instead of written or imported by you. */
    starter: boolean;
    packId: string | null;
    tags: string[];
}

export interface Facets {
    all: number;
    cards: number;
    notes: number;
    images: number;
    due: number;
    newEntries: number;
    learning: number;
    graduated: number;
    failed: number;
    hard: number;
    leeches: number;
    suspended: number;
    own: number;
    starter: number;
}

export interface Next {
    seconds: number;
    days: number;
}

export interface Intervals {
    struggled: Next;
    hard: Next;
    remembered: Next;
    easy: Next;
}

export interface StudyCard {
    entryId: number;
    language: string;
    direction: 'FORWARD' | 'BACKWARD';
    exercise: 'CHECKBOX' | 'TYPING';
    type: EntryType;
    state: CardState;
    prompt: string;
    answer: string | null;
    failures: number;
    imageUrl: string | null;
    intervals: Intervals;
}

export interface Outcome {
    entryId: number;
    result: Result;
    verdict: 'EXACT' | 'TYPO' | 'WRONG' | null;
    expected: string | null;
    nextCard: StudyCard | null;
}

export interface Summary {
    due: number;
    newAvailable: number;
    pending: number;
    failed: number;
    nextDueAt: string | null;
}

export interface Overview {
    pending: number;
    due: number;
    newAvailable: number;
    failed: number;
    total: number;
    newCards: number;
    learning: number;
    graduated: number;
    reviewedToday: number;
    rememberedToday: number;
    streak: number;
    nextDueAt: string | null;
    progress: number;
    goal: number;
    streakFreezes: number;
    secondsToday: number;
    avgSeconds: number | null;
}

export interface Stats {
    byState: Record<'NEW' | 'LEARNING' | 'REVIEW' | 'RELEARNING', number>;
    entries: number;
    cards: number;
    notes: number;
    images: number;
    reviewedToday: number;
    rememberedToday: number;
    streakDays: number;
    retention30: number | null;
    daily: {date: string; reviews: number; remembered: number}[];
    forecast: {date: string; due: number}[];
    hardest: {id: number; front: string; back: string; failures: number; reviews: number; language?: string; leech?: boolean}[];
    totalReviews: number;
    longestStreak: number;
    bestDay: number;
    activeDays: number;
    /** The last 26 weeks, oldest first. */
    activity: {date: string; reviews: number; remembered: number}[];
    answers: Record<'STRUGGLED' | 'HARD' | 'REMEMBERED' | 'EASY', number>;
    /** 24 slots from 00:00. */
    byHour: {reviews: number; remembered: number}[];
    /** 7 slots, Monday first. */
    byWeekday: {reviews: number; remembered: number}[];
    /** Entries by how long they should be remembered: <1, 1-3, 3-7, 7-14, 14-30, 30-90, 90+ days. */
    memory: number[];
    growth: {date: string; value: number}[];
    byKind: {type: EntryType; language: string; reviews: number; remembered: number}[];
    range: 30 | 90 | 365;
    previous: Period;
    period: Period;
    /** Seconds spent studying each day of the period. */
    time: {date: string; value: number}[];
    secondsToday: number;
    avgSeconds: number | null;
    streakFreezes: number;
}

export interface Period {
    reviews: number;
    remembered: number;
    activeDays: number;
    seconds: number;
}

export interface About {
    name: string;
    version: string;
    buildTime: string | null;
    buildId: string;
    commit: string;
    java: string;
    springBoot: string;
    os: string;
    database: string;
    ownDatabase: boolean;
    mode: 'desktop' | 'server';
    dataDir: string | null;
    backupDir: string;
    startedAt: string;
    timezone: string;
    languages: number;
}

export interface Backup {
    name: string;
    bytes: number;
    createdAt: string;
}

export interface TagCount {
    tag: string;
    entries: number;
}

export interface EarnedProfile {
    id: string;
    earnedOn: string;
}

export interface PackInfo {
    id: string;
    language: string;
    level: Level;
    title: string;
    entries: number;
    alreadyAdded: number;
    examples: string[];
    /** false when you hid it: its entries are paused and it is not added again. */
    visible: boolean;
}

export interface ImportPreview {
    format: string;
    rows: {front: string; back: string; type: EntryType; duplicate: boolean}[];
    newCount: number;
    duplicateCount: number;
    skipped: string[];
}

/** What the server embeds in the page it serves, so the app starts without a single request. */
export interface BootData {
    context: {locale: string; base: string; scope: string | null; onboarded: boolean; supported: string[]; flag: string; languages: StudyLanguage[]};
    bundle: Record<string, string>;
    initialBatch: {mode: SessionMode; size: number | null; cards: StudyCard[]} | null;
}

export type Query = Record<string, string | number | boolean | null | undefined>;
