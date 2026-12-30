import {useCallback, useEffect, useRef} from 'react';
import {isKonami, magneticPull, pushKey, tiltFor} from '../lib/fun';
import {isTyping} from '../lib/text';

/** Hover effects only make sense with a real pointer, and never when the learner asked for less motion. */
export const canHover = () => matchMedia('(hover: hover) and (pointer: fine)').matches && !matchMedia('(prefers-reduced-motion: reduce)').matches;

/**
 * A card that leans toward the pointer, with a soft glare that follows it. Returns a ref callback, so it works even when
 * the element appears later (after data loads). Everything is CSS variables and transforms: no re-render per movement.
 */
export function useTilt<T extends HTMLElement>(max = 7) {
    return useCallback((element: T | null) => {
        if (!element || !canHover()) return;
        let frame = 0;
        const move = (event: PointerEvent) => {
            if (frame) return;
            frame = requestAnimationFrame(() => {
                frame = 0;
                const box = element.getBoundingClientRect();
                const tilt = tiltFor(event.clientX - box.left, event.clientY - box.top, box.width, box.height, max);
                element.classList.add('is-tilting');
                element.style.setProperty('--rx', `${tilt.rx.toFixed(2)}deg`);
                element.style.setProperty('--ry', `${tilt.ry.toFixed(2)}deg`);
                element.style.setProperty('--gx', `${tilt.gx.toFixed(1)}%`);
                element.style.setProperty('--gy', `${tilt.gy.toFixed(1)}%`);
            });
        };
        const leave = () => {
            cancelAnimationFrame(frame);
            frame = 0;
            element.classList.remove('is-tilting');
            element.style.setProperty('--rx', '0deg');
            element.style.setProperty('--ry', '0deg');
        };
        element.addEventListener('pointermove', move);
        element.addEventListener('pointerleave', leave);
        return () => {
            element.removeEventListener('pointermove', move);
            element.removeEventListener('pointerleave', leave);
            cancelAnimationFrame(frame);
        };
    }, [max]);
}

/** Buttons marked `data-magnetic` are drawn a little toward the pointer when it comes near, and let go when it leaves. */
export function initMagnetic(): () => void {
    if (!canHover()) return () => undefined;
    let frame = 0;
    const move = (event: PointerEvent) => {
        if (frame) return;
        frame = requestAnimationFrame(() => {
            frame = 0;
            document.querySelectorAll<HTMLElement>('[data-magnetic]').forEach((element) => {
                const box = element.getBoundingClientRect();
                const dx = event.clientX - (box.left + box.width / 2);
                const dy = event.clientY - (box.top + box.height / 2);
                // distance from the button's edge: a wide button feels the pointer as soon as it is near, not only near its middle
                const outside = Math.hypot(Math.max(Math.abs(dx) - box.width / 2, 0), Math.max(Math.abs(dy) - box.height / 2, 0));
                const pull = magneticPull(dx, dy, outside, 110, 0.12);
                element.style.translate = pull.x || pull.y ? `${pull.x.toFixed(1)}px ${pull.y.toFixed(1)}px` : '';
            });
        });
    };
    document.addEventListener('pointermove', move, {passive: true});
    return () => {
        document.removeEventListener('pointermove', move);
        cancelAnimationFrame(frame);
        document.querySelectorAll<HTMLElement>('[data-magnetic]').forEach((element) => { element.style.translate = ''; });
    };
}

/** A ripple spreads from the exact point where a button is pressed. */
export function initRipple(): () => void {
    const press = (event: PointerEvent) => {
        if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
        const button = (event.target as Element | null)?.closest<HTMLElement>('.btn');
        if (!button || (button as HTMLButtonElement).disabled) return;
        const box = button.getBoundingClientRect();
        const size = Math.max(box.width, box.height) * 2.2;
        const ripple = document.createElement('span');
        ripple.className = 'ripple';
        ripple.setAttribute('aria-hidden', 'true');
        Object.assign(ripple.style, {width: `${size}px`, height: `${size}px`, left: `${event.clientX - box.left - size / 2}px`, top: `${event.clientY - box.top - size / 2}px`});
        button.append(ripple);
        ripple.addEventListener('animationend', () => ripple.remove(), {once: true});
    };
    document.addEventListener('pointerdown', press, {passive: true});
    return () => document.removeEventListener('pointerdown', press);
}

/** Calls `onUnlock` when the secret code (↑ ↑ ↓ ↓ ← → ← → B A) is typed anywhere outside a text box. */
export function useKonami(onUnlock: () => void) {
    const latest = useRef(onUnlock);
    latest.current = onUnlock;
    useEffect(() => {
        let keys: string[] = [];
        const onKey = (event: KeyboardEvent) => {
            if (event.ctrlKey || event.metaKey || event.altKey || isTyping()) return;
            keys = pushKey(keys, event.key);
            if (isKonami(keys)) {
                keys = [];
                latest.current();
            }
        };
        document.addEventListener('keydown', onKey);
        return () => document.removeEventListener('keydown', onKey);
    }, []);
}
