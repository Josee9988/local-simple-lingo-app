import {useCallback, useEffect, useRef, useState, type MouseEvent, type PointerEvent as ReactPointerEvent, type ReactNode} from 'react';
import {useApp} from '../context/AppContext';
import {useToast} from '../context/Toasts';
import {burst, floatUp, reducedMotion} from '../lib/fx';
import {directionChanges, pupilOffset} from '../lib/fun';
import {canHover} from './effects';

/**
 * The little companions of each section, all drawn here (no borrowed artwork): a sun for Today, an owl for the review, a book
 * for Entries, a mailbox for Import, a bar-chart for Stats, a gear for Settings and a globe for the welcome. Together with the
 * sprout of the empty screens they behave alike: their eyes follow the pointer, they blink, hover makes them stir, a click
 * makes them react in their own way, five quick clicks make them do something special, and
 *  - stroking them (moving the pointer back and forth over them) makes hearts float up,
 *  - you can pick one up and let go: it springs back,
 *  - if the pointer rests on one for a moment it thinks of something,
 *  - and when nobody moves the mouse for a while, they fall asleep (and wake up when it moves).
 * They are decoration only (hidden from assistive technology, not focusable), and they stand still when motion is reduced.
 */
export type PetKind = 'sun' | 'book' | 'mailbox' | 'bars' | 'gear' | 'owl' | 'globe';
/** What just happened in the page the companion lives in (the review): `n` changes with every event so each one is noticed. */
export type PetReaction = {kind: 'good' | 'bad' | 'hard' | 'easy'; n: number} | null;

const PARTICLES = {sun: 'spark', book: 'leaf', mailbox: 'confetti', bars: 'spark', gear: 'poof', owl: 'leaf', globe: 'confetti'} as const;
/** What a companion thinks of when the pointer rests on it. */
export const THOUGHTS: Record<PetKind, string[]> = {
    sun: ['😎', '🌈', '☀️'], book: ['💡', '📖', '🤓'], mailbox: ['💌', '📦', '📬'], bars: ['🏆', '📈', '🎯'], gear: ['🔧', '💡', '⚙️'], owl: ['🎓', '🌙', '📚'], globe: ['🗺️', '✈️', '🌍'],
};
const SPECIAL_MS = 2600;
const ACT_MS = 900;
const IDLE_MS = 25_000;
const RUB_WINDOW = 1300;
const STREAK = 5;

/** Eyes, blinking, pointer-following and the reactions that every companion shares. */
function usePet(kind: PetKind, reaction: PetReaction) {
    const {t} = useApp();
    const toast = useToast();
    const svg = useRef<SVGSVGElement>(null);
    const clicks = useRef({count: 0, first: 0});
    const actTimer = useRef(0);
    const lastMove = useRef(performance.now());
    const rub = useRef<{x: number; t: number}[]>([]);
    const lastLove = useRef(0);
    const drag = useRef<{x: number; y: number; moved: boolean} | null>(null);
    const dragged = useRef(false);
    const streak = useRef(0);
    const [special, setSpecial] = useState(false);
    const [asleep, setAsleep] = useState(false);
    const [thought, setThought] = useState<string | null>(null);
    const thinkTimer = useRef(0);
    const calm = reducedMotion();

    const centre = () => {
        const box = svg.current?.getBoundingClientRect();
        return box ? {x: box.left + box.width / 2, y: box.top + box.height * 0.35} : {x: innerWidth / 2, y: innerHeight / 2};
    };
    const play = useCallback(() => { // restart the reaction even when the previous one is still playing
        const element = svg.current;
        if (!element) return;
        element.classList.remove('act');
        void element.getBoundingClientRect();
        element.classList.add('act');
        clearTimeout(actTimer.current);
        actTimer.current = window.setTimeout(() => element.classList.remove('act'), ACT_MS);
    }, []);

    useEffect(() => {
        if (!canHover()) return;
        let frame = 0;
        const move = (event: PointerEvent) => {
            lastMove.current = performance.now();
            setAsleep((was) => (was ? false : was));
            const element = svg.current;
            if (element) {
                // stroking: the pointer going back and forth over the companion
                const box = element.getBoundingClientRect();
                const over = event.clientX >= box.left && event.clientX <= box.right && event.clientY >= box.top && event.clientY <= box.bottom;
                if (over && !drag.current) {
                    const now = performance.now();
                    rub.current = [...rub.current.filter((p) => now - p.t < RUB_WINDOW), {x: event.clientX, t: now}];
                    if (directionChanges(rub.current.map((p) => p.x)) >= 5 && now - lastLove.current > 1800) {
                        lastLove.current = now;
                        rub.current = [];
                        floatUp(box.left + box.width / 2, box.top + box.height * 0.3, ['❤️', '💖', '💕'], 7);
                        element.classList.add('loved');
                        window.setTimeout(() => element.classList.remove('loved'), 1400);
                    }
                } else if (!over) {
                    rub.current = [];
                }
            }
            if (frame) return;
            frame = requestAnimationFrame(() => {
                frame = 0;
                const target = svg.current;
                if (!target) return;
                const box = target.getBoundingClientRect();
                const eye = pupilOffset(event.clientX - (box.left + box.width / 2), event.clientY - (box.top + box.height * 0.5), 3.2);
                target.style.setProperty('--px', `${eye.x.toFixed(2)}px`);
                target.style.setProperty('--py', `${eye.y.toFixed(2)}px`);
            });
        };
        document.addEventListener('pointermove', move, {passive: true});
        const sleepy = window.setInterval(() => {
            if (performance.now() - lastMove.current > IDLE_MS) setAsleep(true);
        }, 3000);
        return () => {
            document.removeEventListener('pointermove', move);
            clearInterval(sleepy);
            cancelAnimationFrame(frame);
        };
    }, []);

    useEffect(() => {
        if (calm) return;
        let timer = 0;
        const blink = () => {
            timer = window.setTimeout(() => {
                svg.current?.classList.add('blink');
                window.setTimeout(() => svg.current?.classList.remove('blink'), 140);
                blink();
            }, 2200 + Math.random() * 3600);
        };
        blink();
        return () => clearTimeout(timer);
    }, [calm]);

    useEffect(() => () => { clearTimeout(actTimer.current); clearTimeout(thinkTimer.current); }, []);
    useEffect(() => {
        if (!special) return;
        const timer = window.setTimeout(() => setSpecial(false), SPECIAL_MS);
        return () => clearTimeout(timer);
    }, [special]);

    const celebrate = useCallback((message: boolean) => {
        const at = centre();
        setSpecial(true);
        if (message) toast(t(`pet.${kind}`));
        burst(at.x, at.y, {kind: 'confetti', count: 46});
        burst(at.x, at.y, {kind: PARTICLES[kind], count: 14});
    }, [kind, t, toast]);

    // the page tells the companion how things went (e.g. each answer of the review)
    useEffect(() => {
        if (!reaction) return;
        const element = svg.current;
        const at = centre();
        play();
        if (reaction.kind === 'bad') {
            streak.current = 0;
            element?.classList.remove('oops');
            void element?.getBoundingClientRect();
            element?.classList.add('oops');
            window.setTimeout(() => element?.classList.remove('oops'), 700);
            burst(at.x, at.y, {kind: 'poof', count: 5});
            return;
        }
        streak.current++;
        burst(at.x, at.y, {kind: reaction.kind === 'easy' ? 'spark' : PARTICLES[kind], count: reaction.kind === 'hard' ? 3 : 6});
        if (streak.current >= STREAK) {
            streak.current = 0;
            celebrate(true);
        }
    }, [reaction]); // eslint-disable-line react-hooks/exhaustive-deps

    const onClick = useCallback((event: MouseEvent) => {
        if (dragged.current) { // it was picked up, not clicked
            dragged.current = false;
            return;
        }
        const at = svg.current ? centre() : {x: event.clientX, y: event.clientY};
        const now = performance.now();
        setAsleep(false);
        if (now - clicks.current.first > 6000) clicks.current = {count: 0, first: now};
        clicks.current.count++;
        play();
        if (clicks.current.count >= 5) {
            clicks.current = {count: 0, first: now};
            celebrate(true);
        } else {
            burst(at.x, at.y, {kind: PARTICLES[kind], count: 8});
        }
    }, [kind, celebrate, play]);

    // pick it up and let go: it springs back
    const onPointerDown = useCallback((event: ReactPointerEvent<SVGSVGElement>) => {
        if (event.button !== 0 || calm) return;
        drag.current = {x: event.clientX, y: event.clientY, moved: false};
        event.currentTarget.setPointerCapture(event.pointerId);
    }, [calm]);
    const onPointerMove = useCallback((event: ReactPointerEvent<SVGSVGElement>) => {
        const d = drag.current;
        const element = svg.current;
        if (!d || !element) return;
        const dx = event.clientX - d.x;
        const dy = event.clientY - d.y;
        if (!d.moved && Math.hypot(dx, dy) < 6) return;
        d.moved = true;
        element.classList.add('held');
        const limit = (v: number) => Math.max(-70, Math.min(70, v * 0.7));
        element.style.translate = `${limit(dx)}px ${limit(dy)}px`;
    }, []);
    const onPointerEnd = useCallback((event: ReactPointerEvent<SVGSVGElement>) => {
        const d = drag.current;
        const element = svg.current;
        drag.current = null;
        if (!d || !element) return;
        if (event.currentTarget.hasPointerCapture(event.pointerId)) event.currentTarget.releasePointerCapture(event.pointerId);
        if (!d.moved) return;
        dragged.current = true;
        window.setTimeout(() => { dragged.current = false; }, 0);
        const from = element.style.translate || '0px 0px';
        element.classList.remove('held');
        element.animate([{translate: from}, {translate: '0px 0px'}], {duration: 650, easing: 'cubic-bezier(.3,1.7,.5,1)'});
        element.style.translate = '';
        play();
    }, [play]);

    // resting the pointer on it for a moment: it thinks of something
    const onPointerEnter = useCallback(() => {
        clearTimeout(thinkTimer.current);
        thinkTimer.current = window.setTimeout(() => {
            const options = THOUGHTS[kind];
            setThought(options[Math.floor(Math.random() * options.length)]);
        }, 1400);
    }, [kind]);
    const onPointerLeave = useCallback(() => {
        clearTimeout(thinkTimer.current);
        setThought(null);
    }, []);

    return {svg, onClick, special, asleep, thought, handlers: {onPointerDown, onPointerMove, onPointerUp: onPointerEnd, onPointerCancel: onPointerEnd, onPointerEnter, onPointerLeave}};
}

function Eyes({left, right, y, r = 6.5}: {left: number; right: number; y: number; r?: number}) {
    return (
        <>
            {[left, right].map((x) => (
                <g className="eye" key={x}>
                    <ellipse className="sclera" cx={x} cy={y} rx={r} ry={r * 1.1} />
                    <circle className="pupil" cx={x} cy={y} r={r * 0.48} />
                    <circle className="shine" cx={x - r * 0.25} cy={y - r * 0.3} r={r * 0.17} />
                </g>
            ))}
        </>
    );
}

/** The teeth of a gear as one closed path. */
export function gearPath(cx: number, cy: number, outer: number, inner: number, teeth: number): string {
    const step = (Math.PI * 2) / teeth;
    const points: string[] = [];
    for (let i = 0; i < teeth; i++) {
        const a = i * step;
        for (const [angle, radius] of [[a - step * 0.28, inner], [a - step * 0.17, outer], [a + step * 0.17, outer], [a + step * 0.28, inner]] as const) {
            points.push(`${(cx + Math.cos(angle) * radius).toFixed(1)} ${(cy + Math.sin(angle) * radius).toFixed(1)}`);
        }
    }
    return `M${points.join(' L')} Z`;
}

function Sun() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="112" rx="26" ry="4" />
            <g className="body-g">
                <g className="rays">
                    {Array.from({length: 12}, (_, i) => <rect key={i} className="ray" x="57" y="12" width="6" height="16" rx="3" style={{transform: `rotate(${i * 30}deg)`, transformOrigin: '60px 60px'}} />)}
                </g>
                <circle className="sun-face" cx="60" cy="60" r="29" />
                <Eyes left={50} right={70} y={57} r={6} />
                <ellipse className="cheek" cx="42" cy="69" rx="5" ry="3" />
                <ellipse className="cheek" cx="78" cy="69" rx="5" ry="3" />
                <path className="mouth" d="M52 70 Q60 78 68 70" />
                <g className="shades"><rect x="40" y="50" width="19" height="13" rx="5" /><rect x="61" y="50" width="19" height="13" rx="5" /><path d="M59 55 H61" /></g>
            </g>
        </>
    );
}

function Book() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="108" rx="34" ry="4" />
            <g className="body-g">
                <rect className="cover" x="20" y="26" width="80" height="76" rx="9" />
                <rect className="pages" x="28" y="32" width="64" height="64" rx="5" />
                <g className="turn"><rect className="page" x="60" y="32" width="32" height="64" rx="4" /><path className="lines" d="M66 46 H86 M66 56 H86 M66 66 H80" /></g>
                <path className="spine" d="M60 32 V96" />
                <path className="mark" d="M82 26 V44 L87 39 L92 44 V26 Z" />
                <Eyes left={44} right={76} y={60} r={6.5} />
                <ellipse className="cheek" cx="35" cy="73" rx="5" ry="3" />
                <ellipse className="cheek" cx="85" cy="73" rx="5" ry="3" />
                <path className="mouth" d="M53 74 Q60 82 67 74" />
            </g>
        </>
    );
}

function Mailbox() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="112" rx="32" ry="4" />
            <g className="body-g">
                <rect className="post" x="55" y="90" width="10" height="22" rx="3" />
                <path className="flag" d="M95 56 V30 H108 V40 H98" />
                <rect className="card-in" x="42" y="16" width="36" height="24" rx="4" />
                <path className="card-in-line" d="M48 24 H72 M48 31 H64" />
                <rect className="box" x="22" y="42" width="76" height="52" rx="14" />
                <path className="lid" d="M22 62 V56 Q22 42 36 42 H84 Q98 42 98 56 V62 Z" />
                <rect className="slot" x="40" y="52" width="40" height="5" rx="2.5" />
                <Eyes left={46} right={74} y={74} r={6} />
                <ellipse className="cheek" cx="35" cy="84" rx="4.5" ry="2.8" />
                <ellipse className="cheek" cx="85" cy="84" rx="4.5" ry="2.8" />
                <path className="mouth" d="M54 85 Q60 91 66 85" />
            </g>
        </>
    );
}

function Bars() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="108" rx="40" ry="4" />
            <g className="body-g">
                <rect className="bar bar-a" x="18" y="62" width="26" height="42" rx="8" />
                <rect className="bar bar-b" x="76" y="50" width="26" height="54" rx="8" />
                <g className="bar-c-g"><rect className="bar bar-c" x="44" y="26" width="32" height="78" rx="10" />
                    <Eyes left={53} right={67} y={50} r={5.2} />
                    <ellipse className="cheek" cx="47" cy="61" rx="3.6" ry="2.4" />
                    <ellipse className="cheek" cx="73" cy="61" rx="3.6" ry="2.4" />
                    <path className="mouth" d="M55 62 Q60 68 65 62" />
                    <path className="crown" d="M49 26 L52 15 L57 22 L60 12 L63 22 L68 15 L71 26 Z" />
                </g>
            </g>
        </>
    );
}

function Gear() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="112" rx="30" ry="4" />
            <g className="body-g">
                <g className="cog"><path className="gear" d={gearPath(60, 60, 48, 38, 10)} /><circle className="hub" cx="60" cy="60" r="29" /></g>
                <g className="cog small-cog"><path className="gear gear-2" d={gearPath(98, 98, 16, 12, 8)} /></g>
                <Eyes left={50} right={70} y={56} r={6} />
                <ellipse className="cheek" cx="42" cy="68" rx="4.6" ry="2.8" />
                <ellipse className="cheek" cx="78" cy="68" rx="4.6" ry="2.8" />
                <path className="mouth" d="M53 69 Q60 76 67 69" />
            </g>
        </>
    );
}

function Owl() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="112" rx="30" ry="4" />
            <g className="body-g">
                <path className="owl-ear" d="M32 40 L38 20 L52 34 Z M88 40 L82 20 L68 34 Z" />
                <ellipse className="owl-body" cx="60" cy="68" rx="35" ry="38" />
                <path className="wing wing-l" d="M27 62 Q14 80 30 98 Q36 80 33 62 Z" />
                <path className="wing wing-r" d="M93 62 Q106 80 90 98 Q84 80 87 62 Z" />
                <ellipse className="owl-belly" cx="60" cy="84" rx="21" ry="24" />
                <path className="owl-feathers" d="M50 78 q5 5 10 0 q5 5 10 0 M48 90 q6 5 12 0 q6 5 12 0" />
                <circle className="owl-disc" cx="46" cy="56" r="14" />
                <circle className="owl-disc" cx="74" cy="56" r="14" />
                <Eyes left={46} right={74} y={56} r={9} />
                <path className="beak" d="M54 66 L66 66 L60 77 Z" />
                <ellipse className="foot" cx="49" cy="106" rx="8" ry="3.4" /><ellipse className="foot" cx="71" cy="106" rx="8" ry="3.4" />
                <g className="cap"><path d="M30 31 L60 18 L90 31 L60 44 Z" /><path d="M42 38 V47 Q60 55 78 47 V38" className="cap-band" /><path className="tassel" d="M90 31 V45" /><circle cx="90" cy="47" r="3" /></g>
            </g>
        </>
    );
}

function Globe() {
    return (
        <>
            <ellipse className="shadow" cx="60" cy="112" rx="26" ry="4" />
            <g className="body-g">
                <defs><clipPath id="globe-clip"><circle cx="60" cy="58" r="34" /></clipPath></defs>
                <path className="stand" d="M26 58 A34 34 0 0 0 94 58" transform="translate(0 8)" />
                <rect className="base" x="44" y="100" width="32" height="8" rx="4" /><path className="stand-leg" d="M60 92 V100" />
                <circle className="sea" cx="60" cy="58" r="34" />
                <g clipPath="url(#globe-clip)">
                    <g className="land-spin">
                        {[0, 90].map((offset) => (
                            <g key={offset} transform={`translate(${offset - 20} 0)`}>
                                <path className="land" d="M20 44 Q30 34 44 40 Q50 50 42 58 Q34 54 26 60 Q18 54 20 44 Z" />
                                <path className="land" d="M54 62 Q66 58 72 70 Q70 84 62 88 Q56 76 54 62 Z" />
                                <path className="land" d="M62 34 Q76 30 84 38 Q80 46 70 44 Q64 42 62 34 Z" />
                            </g>
                        ))}
                    </g>
                    <ellipse className="gloss" cx="48" cy="40" rx="12" ry="7" transform="rotate(-30 48 40)" />
                </g>
                <Eyes left={50} right={70} y={56} r={6.4} />
                <ellipse className="cheek" cx="42" cy="68" rx="4.6" ry="2.8" />
                <ellipse className="cheek" cx="78" cy="68" rx="4.6" ry="2.8" />
                <path className="mouth" d="M53 69 Q60 77 67 69" />
            </g>
        </>
    );
}

const BODIES: Record<PetKind, () => ReactNode> = {sun: Sun, book: Book, mailbox: Mailbox, bars: Bars, gear: Gear, owl: Owl, globe: Globe};

export function Pet({kind, className = '', reaction = null}: {kind: PetKind; className?: string; reaction?: PetReaction}) {
    const {svg, onClick, special, asleep, thought, handlers} = usePet(kind, reaction);
    const Body = BODIES[kind];
    return (
        <svg ref={svg} className={`pet pet-${kind}${special ? ' special' : ''}${asleep ? ' asleep' : ''}${className ? ` ${className}` : ''}`}
             data-pet={kind} viewBox="0 0 120 120" aria-hidden="true" focusable="false" onClick={onClick} {...handlers}>
            <Body />
            <g className="zzz">{['z', 'z', 'Z'].map((letter, i) => <text key={i} x={86 + i * 10} y={26 - i * 11} style={{animationDelay: `${i * 0.7}s`, fontSize: 10 + i * 4}}>{letter}</text>)}</g>
            {thought && (
                <g className="thought">
                    <path d="M70 4 h38 a9 9 0 0 1 9 9 v14 a9 9 0 0 1 -9 9 h-26 l-9 9 v-9 a9 9 0 0 1 -3 -9 v-14 a9 9 0 0 1 0 -9 z" />
                    <text x="89" y="28" textAnchor="middle">{thought}</text>
                </g>
            )}
        </svg>
    );
}
