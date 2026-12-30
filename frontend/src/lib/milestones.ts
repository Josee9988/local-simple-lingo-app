/** Round numbers worth a celebration: days in a row, and reviews in all. */
export const STREAK_MILESTONES = [3, 7, 14, 30, 60, 100, 200, 365];
export const REVIEW_MILESTONES = [100, 250, 500, 1000, 2500, 5000, 10000, 20000];

export interface Milestone {
    kind: 'streak' | 'reviews';
    value: number;
}

export interface Seen {
    streak: number;
    reviews: number;
}

const KEY = 'simplelingo.milestones';

/** The milestones passed since the last time they were looked at (the highest of each kind): none the first time, so old progress is not celebrated at once. */
export function crossed(seen: Seen | null, now: {streak: number; reviews: number}): Milestone[] {
    if (!seen) return [];
    const result: Milestone[] = [];
    const streak = STREAK_MILESTONES.filter((value) => value > seen.streak && value <= now.streak).pop();
    const reviews = REVIEW_MILESTONES.filter((value) => value > seen.reviews && value <= now.reviews).pop();
    if (streak) result.push({kind: 'streak', value: streak});
    if (reviews) result.push({kind: 'reviews', value: reviews});
    return result;
}

export function loadSeen(): Seen | null {
    try {
        const value = JSON.parse(localStorage.getItem(KEY) ?? 'null') as Seen | null;
        return value && Number.isFinite(value.streak) && Number.isFinite(value.reviews) ? value : null;
    } catch {
        return null;
    }
}

export function saveSeen(now: {streak: number; reviews: number}): void {
    try {
        localStorage.setItem(KEY, JSON.stringify({streak: now.streak, reviews: now.reviews}));
    } catch {
        // storage blocked: they are celebrated again next time
    }
}

/** Looks at the numbers, remembers them and says what is new. */
export function checkMilestones(now: {streak: number; reviews: number}): Milestone[] {
    const found = crossed(loadSeen(), now);
    saveSeen({streak: Math.max(now.streak, loadSeen()?.streak ?? 0), reviews: Math.max(now.reviews, loadSeen()?.reviews ?? 0)});
    return found;
}
