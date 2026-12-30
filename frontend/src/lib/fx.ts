import type {ParticleKind} from './fun';
import {particles} from './fun';

/** Motion helpers. Everything degrades to "no animation" under prefers-reduced-motion. */

export const reducedMotion = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Web Animations API wrapper that skips straight to the end state when motion is reduced. */
export function animate(element: Element, keyframes: Keyframe[], options: KeyframeAnimationOptions): Animation {
    return element.animate(keyframes, reducedMotion() ? {...options, duration: 1, delay: 0} : options);
}

/**
 * A burst of particles from a point. Four kinds: `confetti` (a party), `leaf` (thrown up, then they drift down),
 * `spark` (a quick fizz of stars) and `poof` (a small puff). Nothing happens under reduced motion.
 */
export function burst(x: number, y: number, {kind = 'confetti', count = 24, random = Math.random}: {kind?: ParticleKind; count?: number; random?: () => number} = {}): void {
    if (reducedMotion()) return;
    const layer = document.createElement('div');
    layer.className = 'confetti-layer';
    layer.setAttribute('aria-hidden', 'true');
    let longest = 0;
    for (const p of particles(kind, count, random)) {
        const piece = document.createElement('i');
        piece.className = `p-${kind}`;
        piece.style.setProperty('--c', p.color);
        piece.style.setProperty('--s', `${p.size}px`);
        piece.style.left = `${x}px`;
        piece.style.top = `${y}px`;
        const dx = Math.cos(p.angle) * p.speed;
        const dy = Math.sin(p.angle) * p.speed;
        const options = {duration: p.life, delay: p.delay, fill: 'forwards' as const};
        if (kind === 'confetti') {
            piece.animate([
                {transform: 'translate(0,0) rotate(0)', opacity: 1},
                {transform: `translate(${dx * 0.6}px, ${dy * 0.6 - 180}px) rotate(${p.spin / 2}deg)`, opacity: 1, offset: 0.45},
                {transform: `translate(${dx}px, ${dy - 180 + 520}px) rotate(${p.spin}deg)`, opacity: 0},
            ], {...options, easing: 'cubic-bezier(.2,.7,.3,1)'});
        } else if (kind === 'leaf') {
            const sway = (random() - 0.5) * 90;
            piece.animate([
                {transform: 'translate(0,0) rotate(0) scale(.4)', opacity: 0},
                {transform: `translate(${dx * 0.5}px, ${dy * 0.5}px) rotate(${p.spin * 0.3}deg) scale(1)`, opacity: 1, offset: 0.3},
                {transform: `translate(${dx * 0.7 + sway}px, ${dy * 0.2 + 120}px) rotate(${p.spin * 0.7}deg) scale(1)`, opacity: 1, offset: 0.7},
                {transform: `translate(${dx * 0.8 - sway}px, ${dy * 0.1 + 240}px) rotate(${p.spin}deg) scale(.9)`, opacity: 0},
            ], {...options, easing: 'cubic-bezier(.25,.6,.35,1)'});
        } else if (kind === 'spark') {
            piece.animate([
                {transform: 'translate(0,0) rotate(0) scale(.2)', opacity: 1},
                {transform: `translate(${dx * 0.35}px, ${dy * 0.35}px) rotate(${p.spin / 2}deg) scale(1.15)`, opacity: 1, offset: 0.35},
                {transform: `translate(${dx * 0.6}px, ${dy * 0.6}px) rotate(${p.spin}deg) scale(0)`, opacity: 0},
            ], {...options, easing: 'cubic-bezier(.2,.8,.3,1)'});
        } else {
            piece.animate([
                {transform: 'translate(0,0) scale(.3)', opacity: 0.7},
                {transform: `translate(${dx * 0.5}px, ${dy * 0.5}px) scale(1.5)`, opacity: 0},
            ], {...options, easing: 'ease-out'});
        }
        longest = Math.max(longest, p.life + p.delay);
        layer.append(piece);
    }
    document.body.append(layer);
    setTimeout(() => layer.remove(), longest + 300);
}

/** A burst of confetti from a point (defaults to the upper middle of the screen). */
export function confetti({x = innerWidth / 2, y = innerHeight * 0.35, count = 70} = {}): void {
    burst(x, y, {kind: 'confetti', count});
}

/** A burst from the middle of an element. */
export function burstFrom(element: Element, options?: Parameters<typeof burst>[2]): void {
    const box = element.getBoundingClientRect();
    burst(box.left + box.width / 2, box.top + box.height / 2, options);
}

/** Feeds the pointer position to `.glow` elements so their spotlight follows the cursor. */
export function initSpotlight(): void {
    let frame = 0;
    document.addEventListener('pointermove', (event) => {
        if (frame) return;
        frame = requestAnimationFrame(() => {
            frame = 0;
            const card = event.target instanceof Element ? event.target.closest<HTMLElement>('.glow') : null;
            if (!card) return;
            const box = card.getBoundingClientRect();
            card.style.setProperty('--mx', `${event.clientX - box.left}px`);
            card.style.setProperty('--my', `${event.clientY - box.top}px`);
        });
    }, {passive: true});
}

/** Glyphs (emoji) that float up from a point and fade: hearts when a companion is stroked. */
export function floatUp(x: number, y: number, glyphs: string[], count = 6, random: () => number = Math.random): void {
    if (reducedMotion()) return;
    const layer = document.createElement('div');
    layer.className = 'confetti-layer glyph-layer';
    layer.setAttribute('aria-hidden', 'true');
    for (let i = 0; i < count; i++) {
        const piece = document.createElement('span');
        piece.className = 'p-glyph';
        piece.textContent = glyphs[i % glyphs.length];
        piece.style.left = `${x + (random() - 0.5) * 60}px`;
        piece.style.top = `${y}px`;
        piece.style.fontSize = `${16 + random() * 14}px`;
        const sway = (random() - 0.5) * 70;
        piece.animate([
            {transform: 'translate(0, 0) scale(.4)', opacity: 0},
            {transform: `translate(${sway / 2}px, -40px) scale(1)`, opacity: 1, offset: 0.25},
            {transform: `translate(${sway}px, -${110 + random() * 60}px) scale(.9)`, opacity: 0},
        ], {duration: 1300 + random() * 700, delay: i * 90, easing: 'ease-out', fill: 'forwards'});
        layer.append(piece);
    }
    document.body.append(layer);
    setTimeout(() => layer.remove(), 2800 + count * 90);
}

/** A rain of glyphs falling from the top of the screen: the reward for a hidden gesture. */
export function rain(glyphs: string[], count = 28, random: () => number = Math.random): void {
    if (reducedMotion()) return;
    const layer = document.createElement('div');
    layer.className = 'confetti-layer glyph-layer';
    layer.setAttribute('aria-hidden', 'true');
    for (let i = 0; i < count; i++) {
        const piece = document.createElement('span');
        piece.className = 'p-glyph';
        piece.textContent = glyphs[Math.floor(random() * glyphs.length)];
        piece.style.left = `${random() * 100}%`;
        piece.style.top = '-40px';
        piece.style.fontSize = `${20 + random() * 24}px`;
        const drift = (random() - 0.5) * 120;
        piece.animate([
            {transform: 'translate(0, 0) rotate(0deg)', opacity: 1},
            {transform: `translate(${drift}px, ${innerHeight + 80}px) rotate(${(random() - 0.5) * 540}deg)`, opacity: 0.9},
        ], {duration: 2200 + random() * 1800, delay: random() * 1400, easing: 'cubic-bezier(.4,.1,.7,1)', fill: 'forwards'});
        layer.append(piece);
    }
    document.body.append(layer);
    setTimeout(() => layer.remove(), 6200);
}
