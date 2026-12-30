/**
 * The maths behind SimpleLingo's small delights, kept free of the DOM so it can be tested: where a pupil looks,
 * how far a card tilts, how hard a button is pulled toward the cursor, the shape of each kind of particle, and the
 * secret code. Randomness is injected so the same inputs always give the same result in tests.
 */
export interface Point {
    x: number;
    y: number;
}

/** Where a pupil sits, `max` px at most from the middle of the eye, easing in so a nearby cursor moves it only a little. */
export function pupilOffset(dx: number, dy: number, max: number): Point {
    const distance = Math.hypot(dx, dy);
    if (distance === 0) return {x: 0, y: 0};
    const reach = Math.min(1, distance / 220);
    const eased = 1 - (1 - reach) ** 2;
    return {x: (dx / distance) * max * eased, y: (dy / distance) * max * eased};
}

export interface Tilt {
    /** degrees around the horizontal axis (the top leans away when the pointer is high) */
    rx: number;
    /** degrees around the vertical axis (the right side leans away when the pointer is on the right) */
    ry: number;
    /** where the glare sits, in percent of the element */
    gx: number;
    gy: number;
}

/** The tilt of an element of `width` x `height` when the pointer is at (`px`, `py`) inside it. */
export function tiltFor(px: number, py: number, width: number, height: number, max: number): Tilt {
    const nx = Math.min(1, Math.max(0, px / width)) - 0.5;
    const ny = Math.min(1, Math.max(0, py / height)) - 0.5;
    return {rx: -ny * 2 * max, ry: nx * 2 * max, gx: (nx + 0.5) * 100, gy: (ny + 0.5) * 100};
}

/**
 * How far (px) a button is drawn toward a pointer `dx`, `dy` away from its centre. `outside` is how far the pointer is from the
 * button's edge (0 when over it): nothing beyond `radius`, the full pull over the button, never more than `max` px.
 */
export function magneticPull(dx: number, dy: number, outside: number, radius: number, strength: number, max = 9): Point {
    if (outside >= radius) return {x: 0, y: 0};
    const factor = (1 - outside / radius) ** 1.5 * strength;
    const limit = (value: number) => Math.max(-max, Math.min(max, value));
    return {x: limit(dx * factor), y: limit(dy * factor)};
}

// ---- the secret code ---------------------------------------------------------------------------------------------

export const KONAMI = ['arrowup', 'arrowup', 'arrowdown', 'arrowdown', 'arrowleft', 'arrowright', 'arrowleft', 'arrowright', 'b', 'a'];

/** The last keys pressed, including this one (case does not matter). */
export function pushKey(buffer: string[], key: string, size = KONAMI.length): string[] {
    return [...buffer, key.toLowerCase()].slice(-size);
}

export const isKonami = (buffer: string[]) => buffer.length === KONAMI.length && buffer.every((key, i) => key === KONAMI[i]);

// ---- particles ---------------------------------------------------------------------------------------------------

export type ParticleKind = 'confetti' | 'leaf' | 'spark' | 'poof';

export interface Particle {
    /** direction of travel, radians */
    angle: number;
    /** px per second at the start */
    speed: number;
    /** px */
    size: number;
    /** degrees turned over its life */
    spin: number;
    color: string;
    /** ms before it starts */
    delay: number;
    /** ms it lives */
    life: number;
}

const PALETTES: Record<ParticleKind, string[]> = {
    confetti: ['#2a78d6', '#eb6834', '#1baf7a', '#eda100', '#e87ba4', '#6250d6'],
    leaf: ['#3fd08d', '#1faa6b', '#0b7a4b', '#8be0b3'],
    spark: ['#ffd23f', '#ffb703', '#ff8c42', '#fff1d6'],
    poof: ['#9aa0aa', '#b8bdc6', '#7d838f'],
};

/** `count` particles of one kind, each with its own direction, speed, size, spin and colour. */
export function particles(kind: ParticleKind, count: number, random: () => number = Math.random): Particle[] {
    const palette = PALETTES[kind];
    return Array.from({length: count}, (_, i) => {
        const base = random() * Math.PI * 2;
        switch (kind) {
            case 'leaf': // thrown up and out, then they drift down
                return {angle: -Math.PI / 2 + (random() - 0.5) * 2.4, speed: 120 + random() * 220, size: 10 + random() * 8, spin: (random() - 0.5) * 720, color: palette[i % palette.length], delay: random() * 120, life: 1500 + random() * 900};
            case 'spark': // a quick star-shaped fizz in every direction
                return {angle: base, speed: 140 + random() * 260, size: 8 + random() * 9, spin: (random() - 0.5) * 360, color: palette[i % palette.length], delay: random() * 60, life: 520 + random() * 380};
            case 'poof': // a small puff that swells and fades
                return {angle: base, speed: 40 + random() * 90, size: 10 + random() * 12, spin: 0, color: palette[i % palette.length], delay: random() * 40, life: 480 + random() * 260};
            default:
                return {angle: base, speed: 180 + random() * 380, size: 9 + random() * 5, spin: (random() - 0.5) * 900, color: palette[i % palette.length], delay: 0, life: 1400 + random() * 900};
        }
    });
}

// ---- mouse easter eggs -------------------------------------------------------------------------------------------

/**
 * Remembers when the last clicks happened and says whether `needed` of them fall inside `windowMs` (then it starts over).
 * Pure: the caller keeps the list.
 */
export function rapidClicks(times: number[], now: number, needed: number, windowMs: number): {times: number[]; fired: boolean} {
    const recent = [...times.filter((t) => now - t <= windowMs), now];
    return recent.length >= needed ? {times: [], fired: true} : {times: recent, fired: false};
}

/** How many times the pointer turned around horizontally, ignoring movements smaller than `minStep` px: stroking a pet. */
export function directionChanges(xs: number[], minStep = 8): number {
    let changes = 0;
    let direction = 0;
    let anchor = xs[0] ?? 0;
    for (const x of xs) {
        const delta = x - anchor;
        if (Math.abs(delta) < minStep) continue;
        const now = Math.sign(delta);
        if (direction !== 0 && now !== direction) changes++;
        direction = now;
        anchor = x;
    }
    return changes;
}

/** Where a drifting glyph is pushed when the pointer comes within `radius` of it: straight away from the pointer, harder when closer. */
export function dodge(dx: number, dy: number, radius: number, max: number): Point {
    const distance = Math.hypot(dx, dy);
    if (distance >= radius) return {x: 0, y: 0};
    if (distance === 0) return {x: max, y: 0};
    const push = ((radius - distance) / radius) * max;
    return {x: (dx / distance) * push, y: (dy / distance) * push};
}
