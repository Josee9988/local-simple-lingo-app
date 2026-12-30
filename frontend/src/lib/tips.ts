/**
 * Study tips on the home page, matched to the learner's level so nobody advanced is told what a beginner needs.
 * Pure logic: the text lives in the interface bundles (`tip.*`), this only decides which tip applies.
 */
import type {Level} from './types';

export const LEVELS: Level[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'];

/** Each tip applies from `min` to `max` (inclusive). Tips for every level go from A1 to C2. */
export const TIPS: {key: string; min: Level; max: Level}[] = [
    {key: 'tip.words', min: 'A1', max: 'A2'},
    {key: 'tip.sentences', min: 'A1', max: 'B1'},
    {key: 'tip.photo', min: 'A1', max: 'C2'},
    {key: 'tip.real', min: 'B1', max: 'C2'},
    {key: 'tip.collocations', min: 'B2', max: 'C2'},
    {key: 'tip.nuance', min: 'C1', max: 'C2'},
    {key: 'tip.failed', min: 'A1', max: 'C2'},
    {key: 'tip.leech', min: 'A2', max: 'C2'},
    {key: 'tip.palette', min: 'A1', max: 'C2'},
    {key: 'tip.keyboard', min: 'A1', max: 'C2'},
];

/** The higher of the levels given; any of them may be missing. */
export function highest(levels: (Level | null | undefined)[]): Level | null {
    return levels.filter((l): l is Level => Boolean(l)).sort((a, b) => LEVELS.indexOf(b) - LEVELS.indexOf(a))[0] ?? null;
}

/**
 * Tips that suit a level. With no level known, only the ones that are useful at every level
 * (a tip about "your first ten words" would be noise for someone who might be advanced).
 */
export function tipsFor(level: Level | null | undefined) {
    const index = level ? LEVELS.indexOf(level) : -1;
    return TIPS.filter((tip) => {
        if (index < 0) return tip.min === 'A1' && tip.max === 'C2';
        return LEVELS.indexOf(tip.min) <= index && index <= LEVELS.indexOf(tip.max);
    });
}

/** A different suitable tip each day, the same one all day. */
export function pickTip(level: Level | null | undefined, date = new Date()) {
    const tips = tipsFor(level);
    const day = Math.floor(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) / 86_400_000);
    return tips[day % tips.length];
}
