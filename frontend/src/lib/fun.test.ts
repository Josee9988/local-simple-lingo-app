import {describe, expect, it} from 'vitest';
import {directionChanges, dodge, isKonami, KONAMI, magneticPull, particles, pupilOffset, pushKey, rapidClicks, tiltFor} from './fun';

describe('where the pupils look', () => {
    it('looks straight ahead when the pointer is right there', () => {
        expect(pupilOffset(0, 0, 4)).toEqual({x: 0, y: 0});
    });
    it('turns toward the pointer, never further than the eye allows', () => {
        const far = pupilOffset(900, 0, 4);
        expect(far.x).toBeCloseTo(4);
        expect(far.y).toBeCloseTo(0);
        const diagonal = pupilOffset(-600, 600, 4);
        expect(Math.hypot(diagonal.x, diagonal.y)).toBeCloseTo(4);
        expect(diagonal.x).toBeLessThan(0);
        expect(diagonal.y).toBeGreaterThan(0);
    });
    it('moves only a little for a pointer close by', () => {
        expect(Math.hypot(pupilOffset(20, 0, 4).x, 0)).toBeLessThan(1);
    });
});

describe('tilt', () => {
    it('is flat in the middle', () => {
        const tilt = tiltFor(100, 50, 200, 100, 8);
        expect(tilt.rx).toBeCloseTo(0);
        expect(tilt.ry).toBeCloseTo(0);
        expect([tilt.gx, tilt.gy]).toEqual([50, 50]);
    });
    it('leans toward the pointer: right side down when it is on the right, top away when it is high', () => {
        const corner = tiltFor(200, 0, 200, 100, 8);
        expect(corner.ry).toBeCloseTo(8);
        expect(corner.rx).toBeCloseTo(8);
    });
    it('stays inside its limit even if the pointer is outside the element', () => {
        const tilt = tiltFor(900, -300, 200, 100, 8);
        expect(Math.abs(tilt.rx)).toBeLessThanOrEqual(8);
        expect(Math.abs(tilt.ry)).toBeLessThanOrEqual(8);
    });
});

describe('the magnetic pull', () => {
    it('is nothing beyond the radius from the button edge', () => {
        expect(magneticPull(300, 0, 110, 110, 0.12)).toEqual({x: 0, y: 0});
    });
    it('draws toward the pointer, more the closer to the button it is', () => {
        const near = magneticPull(40, 0, 5, 110, 0.12);
        const farther = magneticPull(40, 0, 90, 110, 0.12);
        expect(near.x).toBeGreaterThan(farther.x);
        expect(farther.x).toBeGreaterThan(0);
    });
    it('is never more than a few pixels, however far the pointer is from the middle of a wide button', () => {
        expect(magneticPull(400, 0, 0, 110, 0.12).x).toBe(9);
        expect(magneticPull(-400, 0, 0, 110, 0.12).x).toBe(-9);
    });
    it('goes the right way on every side', () => {
        expect(magneticPull(-30, 0, 5, 110, 0.12).x).toBeLessThan(0);
        expect(magneticPull(0, 30, 5, 110, 0.12).y).toBeGreaterThan(0);
    });
});

describe('the secret code', () => {
    const press = (keys: string[]) => keys.reduce((buffer, key) => pushKey(buffer, key), [] as string[]);
    it('is recognised after exactly the right keys, in any case', () => {
        expect(isKonami(press(['ArrowUp', 'ArrowUp', 'ArrowDown', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'ArrowLeft', 'ArrowRight', 'B', 'A']))).toBe(true);
    });
    it('ignores whatever came before it', () => {
        expect(isKonami(press(['x', 'y', ...KONAMI]))).toBe(true);
    });
    it('is not recognised with a wrong or missing key', () => {
        expect(isKonami(press([...KONAMI.slice(0, 9), 'c']))).toBe(false);
        expect(isKonami(press(KONAMI.slice(0, 9)))).toBe(false);
    });
    it('keeps only as many keys as the code has', () => {
        expect(press(Array(40).fill('a'))).toHaveLength(KONAMI.length);
    });
});

describe('particles', () => {
    const steady = () => 0.5;
    it('makes the number asked for, each of the kind asked for', () => {
        for (const kind of ['confetti', 'leaf', 'spark', 'poof'] as const) {
            const list = particles(kind, 12, steady);
            expect(list).toHaveLength(12);
            expect(list.every((p) => p.size > 0 && p.life > 0 && p.color.startsWith('#'))).toBe(true);
        }
    });
    it('is repeatable with the same randomness', () => {
        expect(particles('leaf', 5, steady)).toEqual(particles('leaf', 5, steady));
    });
    it('throws leaves upward and sparks in every direction', () => {
        let step = 0;
        const sweep = () => (step++ % 10) / 10;
        expect(particles('leaf', 20, sweep).every((p) => Math.sin(p.angle) < 0.1)).toBe(true); // thrown up
        step = 0;
        const sparks = particles('spark', 20, sweep).map((p) => Math.sin(p.angle));
        expect(Math.max(...sparks)).toBeGreaterThan(0.3);
        expect(Math.min(...sparks)).toBeLessThan(-0.3);
    });
    it('uses the palette of its kind', () => {
        expect(particles('leaf', 8, steady).every((p) => ['#3fd08d', '#1faa6b', '#0b7a4b', '#8be0b3'].includes(p.color))).toBe(true);
    });
});

describe('the mouse easter eggs', () => {
    it('fires after enough quick clicks and starts over', () => {
        let times: number[] = [];
        let fired = false;
        for (let i = 0; i < 9; i++) ({times, fired} = rapidClicks(times, i * 300, 10, 6000));
        expect(fired).toBe(false);
        ({times, fired} = rapidClicks(times, 9 * 300, 10, 6000));
        expect(fired).toBe(true);
        expect(times).toEqual([]);
    });

    it('forgets clicks that are too old', () => {
        let times: number[] = [];
        for (let i = 0; i < 9; i++) ({times} = rapidClicks(times, i * 1000, 10, 6000));
        const next = rapidClicks(times, 20_000, 10, 6000);
        expect(next.fired).toBe(false);
        expect(next.times).toEqual([20_000]);
    });

    it('counts how often the pointer turns around, ignoring tiny wobbles', () => {
        expect(directionChanges([0, 30, 0, 30, 0, 30])).toBe(4);
        expect(directionChanges([0, 3, 1, 4, 2, 5])).toBe(0);
        expect(directionChanges([0, 10, 20, 30])).toBe(0);
        expect(directionChanges([])).toBe(0);
    });

    it('pushes a glyph straight away from a close pointer, harder the closer it is, and leaves far ones alone', () => {
        expect(dodge(200, 0, 100, 60)).toEqual({x: 0, y: 0});
        const near = dodge(20, 0, 100, 60);
        const nearer = dodge(5, 0, 100, 60);
        expect(near.x).toBeGreaterThan(0);
        expect(near.y).toBeCloseTo(0);
        expect(nearer.x).toBeGreaterThan(near.x);
        expect(dodge(0, -30, 100, 60).y).toBeLessThan(0);
        expect(dodge(0, 0, 100, 60).x).toBe(60);
    });
});
