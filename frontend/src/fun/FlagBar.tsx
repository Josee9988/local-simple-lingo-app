import {useEffect, useLayoutEffect, useRef, useState, type PointerEvent as ReactPointerEvent} from 'react';
import {useApp} from '../context/AppContext';
import {useToast} from '../context/Toasts';
import {api} from '../lib/api';
import {reducedMotion} from '../lib/fx';

/**
 * The thin bar on top wears the flag of the language being studied. It is also a little toy: it swells under the pointer,
 * a highlight follows it, and a click sweeps in the colours of another language (and tells you which one).
 */
export function FlagBar() {
    const {flag, t, languageName} = useApp();
    const toast = useToast();
    const bar = useRef<HTMLDivElement>(null);
    const layer = useRef<HTMLElement>(null);
    const [party, setParty] = useState<{gradient: string; x: number} | null>(null);
    const flags = useRef<{language: string; gradient: string}[] | null>(null);
    const index = useRef(-1);
    const timer = useRef(0);

    // the real flag changing (another language in focus) always wins over a visitor from the toy
    useEffect(() => setParty(null), [flag]);

    useLayoutEffect(() => {
        if (party && layer.current && !reducedMotion()) {
            const from = party.x * 100;
            layer.current.animate({clipPath: [`inset(0 ${100 - from}% 0 ${from}%)`, 'inset(0 0 0 0)']}, {duration: 650, easing: 'cubic-bezier(.2,.8,.2,1)'});
        }
    }, [party]);

    const track = (event: ReactPointerEvent) => {
        bar.current?.style.setProperty('--bx', `${(event.clientX / innerWidth) * 100}%`);
    };

    const next = async (event: ReactPointerEvent) => {
        try {
            flags.current ??= await api.get<{language: string; gradient: string}[]>('/api/ui/flags');
        } catch {
            return;
        }
        const all = flags.current;
        index.current = (index.current + 1 + Math.floor(Math.random() * 4)) % all.length;
        const item = all[index.current];
        setParty({gradient: item.gradient, x: event.clientX / innerWidth});
        toast(t('egg.flag', languageName(item.language)), {timeout: 1800});
        clearTimeout(timer.current);
        timer.current = window.setTimeout(() => setParty(null), 7000);
    };

    return (
        <div ref={bar} className="flag-bar" aria-hidden="true" style={flag ? {background: flag} : undefined} onPointerMove={track} onPointerDown={(event) => void next(event)}>
            {party && <i ref={layer as React.RefObject<HTMLElement>} key={party.gradient} className="flag-party" style={{background: party.gradient}} />}
        </div>
    );
}
