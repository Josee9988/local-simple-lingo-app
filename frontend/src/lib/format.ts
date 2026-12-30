/**
 * Pure formatting helpers. No DOM and no globals: text comes from the translator passed in, so the same code
 * serves every interface language and runs unchanged under `vitest`.
 */
import type {CardState, Next} from './types';

type T = (key: string, ...args: (string | number)[]) => string;

/** Lower-cases and strips accents: "Perché" -> "perche". Mirrors the server's TextNormalizer closely enough for filtering. */
export function fold(text: unknown): string {
    return String(text ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}

/** A short, human interval: 600 -> "10 min", 259200 -> "3 d", 5184000 -> "2 m". */
export function formatInterval(seconds: number, t: T): string {
    if (!Number.isFinite(seconds) || seconds < 60) return t('time.now');
    const minutes = Math.round(seconds / 60);
    if (minutes < 60) return t('time.min', minutes);
    const hours = Math.round(seconds / 3600);
    if (hours < 24) return t('time.hour', hours);
    const days = Math.round(seconds / 86_400);
    if (days < 60) return t('time.day', days);
    if (days < 365) return t('time.month', Math.round(days / 30));
    return t('time.year', (days / 365).toFixed(1).replace(/\.0$/, ''));
}

/** When an entry is due: "new", "now", "in 3 min", "tomorrow", "in 12 d". */
export function dueLabel(iso: string, state: CardState | string, t: T, now = Date.now()): string {
    if (state === 'NEW') return t('time.new');
    const diff = new Date(iso).getTime() - now;
    if (diff <= 0) return t('time.now');
    if (diff < 3_600_000) return t('time.inMin', Math.max(1, Math.round(diff / 60_000)));
    // "tomorrow" is a date in the learner's calendar, not 24 hours from now (round absorbs clock changes)
    const days = Math.round((startOfDay(new Date(iso).getTime()) - startOfDay(now)) / 86_400_000);
    if (days === 0) return t('time.in', formatInterval(diff / 1000, t));
    return days === 1 ? t('time.tomorrow') : t('time.in', formatInterval(days * 86_400, t));
}

const startOfDay = (time: number) => new Date(time).setHours(0, 0, 0, 0);

/** Label for "when would this card come back": later today uses the clock, later days use the calendar. */
export function formatNext({seconds, days}: Next, t: T): string {
    if (days <= 0) return formatInterval(seconds, t);
    return days === 1 ? t('time.tomorrow') : formatInterval(days * 86_400, t);
}

/** 0.873 -> "87 %", written the way the locale does when one is given; `signed` adds "+" to gains. */
export function percent(fraction: number | null | undefined, locale?: string, signed = false): string {
    if (fraction == null || Number.isNaN(fraction)) return '–';
    if (!locale) return `${signed && Math.round(fraction * 100) > 0 ? '+' : ''}${Math.round(fraction * 100)} %`;
    return new Intl.NumberFormat(locale, {style: 'percent', maximumFractionDigits: 0, signDisplay: signed ? 'exceptZero' : 'auto'}).format(fraction);
}

/** Share of reviews that were failed, 0 when never reviewed. */
export function failureRate(reviews: number, failures: number): number {
    return reviews > 0 ? failures / reviews : 0;
}

/** "2026-03-10" -> "10 mar" / "Mar 10" (local, no timezone shifts), in the interface language. */
export function shortDate(isoDate: string, locale: string): string {
    const [year, month, day] = isoDate.split('-').map(Number);
    return new Date(year, month - 1, day).toLocaleDateString(locale, {day: 'numeric', month: 'short'}).replace('.', '');
}

/**
 * Rounds a chart maximum up so the axis has four equal intervals of a whole, tidy step:
 * 7 -> 8 (steps of 2), 23 -> 24 (steps of 6), 140 -> 160 (steps of 40).
 */
export function niceMax(value: number): number {
    if (!(value > 4)) return 4;
    const raw = Math.ceil(value / 4);
    const magnitude = 10 ** Math.floor(Math.log10(raw));
    const step = [1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10].map((m) => m * magnitude).find((s) => s >= raw) ?? raw;
    return 4 * Math.ceil(step);
}
