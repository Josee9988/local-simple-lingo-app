import {useCallback, useEffect, useId, useRef, useState} from 'react';
import {useApp} from '../context/AppContext';
import {useToast} from '../context/Toasts';
import {burst, reducedMotion} from '../lib/fx';
import {pupilOffset} from '../lib/fun';
import {canHover} from './effects';

/**
 * "Brote", SimpleLingo's little sprout in a pot. It replaces the plain icons on empty and finished screens, and it is
 * alive: its eyes follow the pointer and it blinks; a sleeping one wakes up when you come near; hover makes its leaves
 * flutter; a click makes it hop and throw leaves; and five quick clicks make it bloom. It is decoration only (hidden from
 * assistive technology, not focusable), and it stands still when motion is reduced.
 */
export type Mood = 'happy' | 'sleepy' | 'search' | 'sad';

export function Sprout({mood}: {mood: Mood}) {
    const {t} = useApp();
    const toast = useToast();
    const gradient = useId().replace(/:/g, '');
    const svg = useRef<SVGSVGElement>(null);
    const body = useRef<SVGGElement>(null);
    const clicks = useRef({count: 0, first: 0});
    const [awake, setAwake] = useState(mood !== 'sleepy');
    const [bloomed, setBloomed] = useState(false);
    const calm = reducedMotion();

    // eyes follow the pointer; a sleeper wakes when it comes near and dozes off again a moment after it leaves
    useEffect(() => {
        if (!canHover()) return;
        let frame = 0;
        let doze = 0;
        const move = (event: PointerEvent) => {
            if (frame) return;
            frame = requestAnimationFrame(() => {
                frame = 0;
                const element = svg.current;
                if (!element) return;
                const box = element.getBoundingClientRect();
                const dx = event.clientX - (box.left + box.width / 2);
                const dy = event.clientY - (box.top + box.height * 0.8);
                const eye = pupilOffset(dx, dy, 3.6);
                element.style.setProperty('--px', `${eye.x.toFixed(2)}px`);
                element.style.setProperty('--py', `${eye.y.toFixed(2)}px`);
                if (mood === 'sleepy' && Math.hypot(dx, dy) < 190) {
                    setAwake(true);
                    clearTimeout(doze);
                    doze = window.setTimeout(() => setAwake(false), 2800);
                }
            });
        };
        document.addEventListener('pointermove', move, {passive: true});
        return () => {
            document.removeEventListener('pointermove', move);
            cancelAnimationFrame(frame);
            clearTimeout(doze);
        };
    }, [mood]);

    // an occasional blink
    useEffect(() => {
        if (calm) return;
        let timer = 0;
        const blink = () => {
            timer = window.setTimeout(() => {
                svg.current?.classList.add('blink');
                window.setTimeout(() => svg.current?.classList.remove('blink'), 140);
                blink();
            }, 2400 + Math.random() * 3200);
        };
        blink();
        return () => clearTimeout(timer);
    }, [calm]);

    const hop = useCallback(() => {
        body.current?.animate([
            {transform: 'translateY(0) scale(1, 1)'},
            {transform: 'translateY(3px) scale(1.07, .9)', offset: 0.16},
            {transform: 'translateY(-32px) scale(.94, 1.1)', offset: 0.5},
            {transform: 'translateY(0) scale(1.09, .87)', offset: 0.78},
            {transform: 'translateY(0) scale(1, 1)'},
        ], {duration: 640, easing: 'cubic-bezier(.3, .7, .4, 1)'});
    }, []);

    const onClick = (event: React.MouseEvent) => {
        setAwake(true);
        if (!calm) hop();
        const box = svg.current?.getBoundingClientRect();
        const top = box ? {x: box.left + box.width / 2, y: box.top + box.height * 0.28} : {x: event.clientX, y: event.clientY};
        const now = performance.now();
        if (now - clicks.current.first > 6000) clicks.current = {count: 0, first: now};
        clicks.current.count++;
        if (clicks.current.count >= 5 && !bloomed) {
            setBloomed(true);
            toast(t('egg.bloom'));
            burst(top.x, top.y, {kind: 'confetti', count: 50});
            burst(top.x, top.y, {kind: 'spark', count: 16});
        } else {
            burst(top.x, top.y, {kind: bloomed ? 'spark' : 'leaf', count: bloomed ? 14 : 9});
        }
    };

    const sleeping = mood === 'sleepy' && !awake;
    const surprised = mood === 'sleepy' && awake;
    const mouth = mood === 'sad' ? 'M71 153 Q80 146 89 153' : sleeping ? 'M75 151 H85' : 'M70 149 Q80 158 90 149';

    return (
        <svg ref={svg} className={`sprout mood-${mood}${sleeping ? ' is-sleeping' : ''}${bloomed ? ' bloomed' : ''}`} viewBox="0 0 160 172" aria-hidden="true" focusable="false" onClick={onClick}>
            <defs>
                <linearGradient id={gradient} x1="0" y1="1" x2="1" y2="0"><stop offset="0" stopColor="#0b7a4b" /><stop offset="1" stopColor="#3fd08d" /></linearGradient>
            </defs>
            <ellipse className="shadow" cx="80" cy="167" rx="38" ry="5" />
            <g ref={body} className="body">
                <g className="plant">
                    <path className="stem" d="M80 108 C80 92 78 78 80 60" />
                    <path className="leaf leaf-l" d="M79 84 C58 88 40 76 36 56 C58 54 76 66 79 84 Z" fill={`url(#${gradient})`} />
                    <path className="leaf leaf-r" d="M81 76 C102 80 120 68 124 48 C102 46 84 58 81 76 Z" fill={`url(#${gradient})`} />
                    <path className="leaf bud" d="M80 62 C71 54 72 40 80 30 C88 40 89 54 80 62 Z" fill={`url(#${gradient})`} />
                    <g className="flower">
                        {[0, 60, 120, 180, 240, 300].map((angle, i) => (
                            <circle key={angle} className={`petal p${i % 2}`} cx="80" cy="16" r="8" style={{transform: `rotate(${angle}deg)`, transformOrigin: '80px 30px', animationDelay: `${i * 60}ms`}} />
                        ))}
                        <circle className="heart" cx="80" cy="30" r="7" />
                    </g>
                </g>
                <rect className="soil" x="40" y="101" width="80" height="10" rx="5" />
                <path className="pot" d="M44 118 H116 L109 158 Q108 164 102 164 H58 Q52 164 51 158 Z" />
                <rect className="rim" x="36" y="106" width="88" height="16" rx="8" />
                <g className="face">
                    {sleeping ? (
                        <>
                            <path className="lid" d="M55 139 Q64 146 73 139" />
                            <path className="lid" d="M87 139 Q96 146 105 139" />
                        </>
                    ) : (
                        <>
                            <g className="eye"><ellipse className="sclera" cx="64" cy="139" rx="8.5" ry="9.5" /><circle className="pupil" cx="64" cy="139" r="4.2" /><circle className="shine" cx="62.5" cy="136.5" r="1.4" /></g>
                            <g className="eye"><ellipse className="sclera" cx="96" cy="139" rx="8.5" ry="9.5" /><circle className="pupil" cx="96" cy="139" r="4.2" /><circle className="shine" cx="94.5" cy="136.5" r="1.4" /></g>
                        </>
                    )}
                    <ellipse className="cheek" cx="52" cy="150" rx="5.5" ry="3.2" />
                    <ellipse className="cheek" cx="108" cy="150" rx="5.5" ry="3.2" />
                    {surprised ? <ellipse className="mouth-o" cx="80" cy="152" rx="4" ry="5" /> : <path className="mouth" d={mouth} />}
                </g>
            </g>
            {mood === 'happy' && [[28, 70], [134, 56], [126, 98]].map(([x, y], i) => (
                <path key={i} className="sparkle" d="M0 -7 L2 -2 L7 0 L2 2 L0 7 L-2 2 L-7 0 L-2 -2 Z" style={{transform: `translate(${x}px, ${y}px)`, animationDelay: `${i * 0.5}s`}} />
            ))}
            {sleeping && ['z', 'z', 'Z'].map((letter, i) => (
                <text key={i} className="zzz" x={106 + i * 12} y={92 - i * 14} style={{animationDelay: `${i * 0.7}s`, fontSize: 11 + i * 4}}>{letter}</text>
            ))}
            {mood === 'search' && (
                <g className="glass">
                    <circle cx="100" cy="132" r="17" className="lens" />
                    <path d="M112 144 L128 162" className="handle" />
                </g>
            )}
            {mood === 'sad' && (
                <g className="wifi" transform="translate(70 -4) scale(.72)">
                    <path d="M58 52 Q80 34 102 52 M66 62 Q80 51 94 62" />
                    <circle cx="80" cy="71" r="2.6" />
                    <path className="slash" d="M54 40 L106 82" />
                </g>
            )}
        </svg>
    );
}
