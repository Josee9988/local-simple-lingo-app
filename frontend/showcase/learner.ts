import type {Studies} from './data';

/**
 * The invented learner, as far as the page needs to know before the rest of the demo is loaded: what they study and the colours of
 * the bar on top. (The flags follow FlagColors.java.)
 */
export const LEVEL = 'A2' as const;

/** Never the visitor's own language: English and one more, or Spanish and Italian for an English speaker. */
export function studiedBy(base: string): [Studies, Studies] {
    if (base === 'en') return ['es', 'it'];
    if (base === 'es') return ['en', 'it'];
    return ['en', 'es'];
}

const FLAGS: Record<string, string[]> = {
    es: ['#aa151b', '#f1bf00', '#aa151b'], it: ['#009246', '#f4f4f0', '#ce2b37'], fr: ['#0055a4', '#f4f4f0', '#ef4135'],
    de: ['#1a1a1a', '#dd0000', '#ffce00'], en: ['#012169', '#f4f4f0', '#c8102e'], pt: ['#006600', '#006600', '#ff0000', '#ff0000', '#ff0000'],
    ja: ['#f4f4f0', '#bc002d', '#f4f4f0'], pl: ['#f4f4f0', '#dc143c'], sv: ['#006aa7', '#fecc00', '#006aa7'], uk: ['#0057b7', '#ffd700'],
};
export const FLAG_CODES = Object.keys(FLAGS);

export function gradient(code: string): string {
    const colours = FLAGS[code] ?? FLAGS.es;
    const at = (i: number) => `${Math.round((i * 10_000) / colours.length) / 100}%`;
    return `linear-gradient(90deg, ${colours.map((colour, i) => `${colour} ${at(i)} ${at(i + 1)}`).join(', ')})`;
}
