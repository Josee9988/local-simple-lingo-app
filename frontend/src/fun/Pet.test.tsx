import {act, fireEvent} from '@testing-library/react';
import {useState} from 'react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Pet, THOUGHTS, gearPath, type PetKind, type PetReaction} from './Pet';

let setReaction: (reaction: PetReaction) => void = () => undefined;
function Host() {
    const [reaction, set] = useState<PetReaction>(null);
    setReaction = set;
    return <Pet kind="owl" reaction={reaction} />;
}

const KINDS: PetKind[] = ['sun', 'book', 'mailbox', 'bars', 'gear', 'owl', 'globe'];

describe('the companions of each section', () => {
    it.each(KINDS)('the %s is decoration only: hidden from assistive technology and not focusable', (kind) => {
        const {container} = renderApp(<Pet kind={kind} />);
        const svg = container.querySelector('svg')!;
        expect(svg.getAttribute('aria-hidden')).toBe('true');
        expect(svg.getAttribute('focusable')).toBe('false');
        expect(svg.classList.contains(`pet-${kind}`)).toBe(true);
        expect(svg.querySelectorAll('.eye')).toHaveLength(2);
        expect(svg.querySelector('.mouth, .beak')).not.toBeNull();
    });

    it('reacts to a click with a movement of its own that can start again while it is still playing', () => {
        const {container} = renderApp(<Pet kind="gear" />);
        const svg = container.querySelector('svg')!;
        fireEvent.click(svg);
        expect(svg.classList.contains('act')).toBe(true);
        fireEvent.click(svg);
        expect(svg.classList.contains('act')).toBe(true);
        expect(svg.classList.contains('special')).toBe(false);
    });

    it('does something special after five quick clicks', () => {
        const {container} = renderApp(<Pet kind="sun" />);
        const svg = container.querySelector('svg')!;
        for (let i = 0; i < 4; i++) fireEvent.click(svg);
        expect(svg.classList.contains('special')).toBe(false);
        fireEvent.click(svg);
        expect(svg.classList.contains('special')).toBe(true);
    });

    it('draws a gear as one closed path with four points per tooth', () => {
        const path = gearPath(60, 60, 48, 38, 10);
        expect(path.startsWith('M')).toBe(true);
        expect(path.endsWith('Z')).toBe(true);
        expect(path.split(' L')).toHaveLength(40);
        const radii = path.slice(1, -2).split(' L').map((point) => {
            const [x, y] = point.split(' ').map(Number);
            return Math.hypot(x - 60, y - 60);
        });
        expect(Math.max(...radii)).toBeCloseTo(48, 0);
        expect(Math.min(...radii)).toBeCloseTo(38, 0);
    });

    it('has a cheerful message in every language for the special reaction', async () => {
        const {readdirSync, readFileSync} = await import('node:fs');
        const {resolve} = await import('node:path');
        const dir = resolve(process.cwd(), '../src/main/resources/static/i18n');
        for (const file of readdirSync(dir).filter((name) => name.endsWith('.json'))) {
            const texts = JSON.parse(readFileSync(resolve(dir, file), 'utf8')) as Record<string, string>;
            for (const kind of KINDS) expect(texts[`pet.${kind}`], `${file} pet.${kind}`).toBeTruthy();
        }
    });

    afterEach(() => vi.useRealTimers());

    it('thinks of something when the pointer rests on it, and forgets when it leaves', () => {
        vi.useFakeTimers();
        const {container} = renderApp(<Pet kind="book" />);
        const svg = container.querySelector('svg')!;
        fireEvent.pointerEnter(svg);
        expect(container.querySelector('.thought')).toBeNull();
        act(() => { vi.advanceTimersByTime(1500); });
        expect(container.querySelector('.thought')).not.toBeNull();
        expect(THOUGHTS.book).toContain(container.querySelector('.thought text')!.textContent);
        fireEvent.pointerLeave(svg);
        expect(container.querySelector('.thought')).toBeNull();
    });

    it('does not think when the pointer only passes by', () => {
        vi.useFakeTimers();
        const {container} = renderApp(<Pet kind="sun" />);
        const svg = container.querySelector('svg')!;
        fireEvent.pointerEnter(svg);
        act(() => { vi.advanceTimersByTime(500); });
        fireEvent.pointerLeave(svg);
        act(() => { vi.advanceTimersByTime(2000); });
        expect(container.querySelector('.thought')).toBeNull();
    });

    it('reacts to what happens in its page: it moves for a good answer, shakes for a bad one and celebrates a streak', () => {
        const {container} = renderApp(<Host />);
        const svg = container.querySelector('svg')!;
        const again = (reaction: PetReaction) => act(() => setReaction(reaction));
        again({kind: 'good', n: 1});
        expect(svg.classList.contains('act')).toBe(true);
        again({kind: 'bad', n: 2});
        expect(svg.classList.contains('oops')).toBe(true);
        for (let n = 3; n < 8; n++) again({kind: 'good', n});
        expect(svg.classList.contains('special')).toBe(true);
    });
});
