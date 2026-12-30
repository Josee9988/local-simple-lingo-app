import {useEffect, useRef, type CSSProperties} from 'react';
import {dodge} from '../lib/fun';
import {canHover} from './effects';

/**
 * A few drifting glyphs behind each page, themed on what the page is for. They float on their own, shift a little with the
 * pointer (parallax), and run away from it when it comes close. Decoration only: hidden from assistive technology, never
 * in the way of a click, and still on small screens or when motion is reduced.
 */
export type SceneKind = 'home' | 'session' | 'entries' | 'import' | 'stats' | 'settings' | 'welcome';

export const GLYPHS: Record<SceneKind, string[]> = {
    home: ['☀️', '☁️', '🌈', '✨', '🕊️', '⭐', '🌤️'],
    session: ['🌱', '🍃', '🌿', '✨', '🦉', '🌼', '🍀'],
    entries: ['📚', '✏️', '📝', '🔖', '💭', '📖', '🖋️'],
    import: ['📬', '📦', '🗂️', '📥', '💌', '📎', '🧾'],
    stats: ['📊', '📈', '🏆', '🎯', '⏱️', '🔥', '🥇'],
    settings: ['⚙️', '🔧', '🎛️', '🛠️', '🧰', '🔩', '💡'],
    welcome: ['🌍', '🗺️', '✈️', '🧭', '💬', '🎒', '🌐'],
};

/** Where each glyph lives (percent of the screen), how big it is, how strongly it follows the pointer, and how it drifts. */
const SPOTS = [
    {x: 4, y: 18, size: 44, depth: 26, time: 7.2}, {x: 91, y: 14, size: 38, depth: 18, time: 8.6}, {x: 7, y: 62, size: 36, depth: -22, time: 9.4},
    {x: 93, y: 58, size: 48, depth: -30, time: 6.8}, {x: 12, y: 86, size: 34, depth: 16, time: 10.2}, {x: 86, y: 84, size: 40, depth: -14, time: 7.9},
    {x: 50, y: 4, size: 30, depth: 12, time: 8.2},
];

export function Scene({kind}: {kind: SceneKind}) {
    const root = useRef<HTMLDivElement>(null);

    useEffect(() => {
        if (!canHover()) return;
        let frame = 0;
        const move = (event: PointerEvent) => {
            if (frame) return;
            frame = requestAnimationFrame(() => {
                frame = 0;
                const element = root.current;
                if (!element) return;
                element.style.setProperty('--mx', String((event.clientX / innerWidth) * 2 - 1));
                element.style.setProperty('--my', String((event.clientY / innerHeight) * 2 - 1));
                element.querySelectorAll<HTMLElement>('.glyph').forEach((glyph) => {
                    const box = glyph.getBoundingClientRect();
                    const push = dodge(box.left + box.width / 2 - event.clientX, box.top + box.height / 2 - event.clientY, 110, 70);
                    glyph.style.setProperty('--ox', `${push.x.toFixed(1)}px`);
                    glyph.style.setProperty('--oy', `${push.y.toFixed(1)}px`);
                    glyph.classList.toggle('scared', push.x !== 0 || push.y !== 0);
                });
            });
        };
        document.addEventListener('pointermove', move, {passive: true});
        return () => {
            document.removeEventListener('pointermove', move);
            cancelAnimationFrame(frame);
        };
    }, [kind]);

    return (
        <div ref={root} className={`scene scene-${kind}`} aria-hidden="true" data-scene={kind}>
            {GLYPHS[kind].map((glyph, i) => {
                const spot = SPOTS[i % SPOTS.length];
                return <span key={`${kind}-${i}`} className="glyph" data-g={glyph}
                             style={{'--x': `${spot.x}%`, '--y': `${spot.y}%`, '--z': `${spot.size}px`, '--d': spot.depth, '--t': `${spot.time}s`, '--delay': `${-i * 1.3}s`} as CSSProperties} />;
            })}
        </div>
    );
}

/** Which scene belongs to a route. */
export function sceneFor(pathname: string): SceneKind {
    if (pathname.startsWith('/session')) return 'session';
    if (pathname.startsWith('/entries')) return 'entries';
    if (pathname.startsWith('/import')) return 'import';
    if (pathname.startsWith('/stats')) return 'stats';
    if (pathname.startsWith('/settings')) return 'settings';
    if (pathname.startsWith('/welcome') || pathname.startsWith('/offline')) return 'welcome';
    return 'home';
}
