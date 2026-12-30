import {useEffect, useRef, useState, type CSSProperties} from 'react';
import {useApp} from '../context/AppContext';
import {reducedMotion} from '../lib/fx';

/** Shown instead of a page that failed to draw, in the learner's language. */
export function RouteError() {
    const {t} = useApp();
    return (
        <main className="page center" id="main" role="alert">
            <h1>{t('crash.title')}</h1>
            <p style={{marginTop: '1rem'}}><button type="button" className="btn btn-primary" onClick={() => location.reload()}>{t('crash.reload')}</button></p>
        </main>
    );
}

/** `--i` for the staggered entrance animations. */
export const rise = (i: number): CSSProperties => ({'--i': i} as CSSProperties);

/** Sets the document title and description for a page, from the `page.<name>.title` / `.description` messages. */
export function usePageMeta(name: string) {
    const {t} = useApp();
    const title = `${t(`page.${name}.title`)} · ${t('app.name')}`;
    const description = t(`page.${name}.description`);
    useEffect(() => {
        document.title = title;
        document.querySelector('meta[name="description"]')?.setAttribute('content', description);
        document.querySelector('meta[property="og:title"]')?.setAttribute('content', title);
        document.querySelector('meta[property="og:description"]')?.setAttribute('content', description);
    }, [title, description]);
    return title;
}

/** A number that counts up to its value with an ease-out curve (immediately under reduced motion). */
export function useCountUp(to: number | null, {duration = 800, decimals = 0, suffix = '', replay = 0} = {}): string {
    const format = (value: number) => `${value.toFixed(decimals)}${suffix}`;
    const [text, setText] = useState(() => (to == null || !Number.isFinite(to) ? '–' : reducedMotion() ? format(to) : format(0)));
    useEffect(() => {
        if (to == null || !Number.isFinite(to)) {
            setText('–');
            return;
        }
        if (reducedMotion()) {
            setText(format(to));
            return;
        }
        let frame = 0;
        const start = performance.now();
        const tick = (now: number) => {
            const progress = Math.min((now - start) / duration, 1);
            setText(format(to * (1 - (1 - progress) ** 3)));
            if (progress < 1) frame = requestAnimationFrame(tick);
        };
        frame = requestAnimationFrame(tick);
        return () => cancelAnimationFrame(frame);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [to, duration, decimals, suffix, replay]);
    return text;
}

/** A progress ring (SVG circle driven by --circ / --pct) that fills on mount so the CSS transition plays. */
export function Ring({fraction, good, id, children, label, className = ''}: {
    fraction: number; good?: boolean; id?: string; children: React.ReactNode; label?: string; className?: string;
}) {
    const [on, setOn] = useState(false);
    const radius = 74;
    useEffect(() => {
        setOn(false);
        const frame = requestAnimationFrame(() => requestAnimationFrame(() => setOn(true)));
        return () => cancelAnimationFrame(frame);
    }, [fraction]);
    const style = {'--circ': 2 * Math.PI * radius, '--pct': Math.max(0, Math.min(1, fraction))} as CSSProperties;
    return (
        <div className={`ring${on ? ' is-on' : ''} ${className}`.trim()} id={id} style={style} role={label ? 'img' : undefined} aria-label={label} aria-hidden={label ? undefined : true}>
            <svg viewBox="0 0 168 168" aria-hidden="true">
                <circle className="track" cx="84" cy="84" r={radius} />
                <circle className={`value${good ? ' good' : ''}`} cx="84" cy="84" r={radius} />
            </svg>
            {children}
        </div>
    );
}

/** Runs `handler` when a key is pressed anywhere, unless the learner is typing or a dialog is open. */
export function useLatest<T>(value: T) {
    const ref = useRef(value);
    ref.current = value;
    return ref;
}
