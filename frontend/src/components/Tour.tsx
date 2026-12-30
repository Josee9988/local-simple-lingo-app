import {useEffect, useRef, useState} from 'react';
import {useLocation} from 'react-router-dom';
import {useApp} from '../context/AppContext';
import {HOME} from '../lib/showcase';
import {finishTour, useTourDone} from '../lib/tour';
import {Icon} from './Icon';

/** The places the tour points at, in the order it visits them. */
export const TOUR_STEPS = [
    {key: 'home', href: HOME},
    {key: 'entries', href: '/entries'},
    {key: 'session', href: '/session'},
    {key: 'stats', href: '/stats'},
] as const;

/** Four short stops on the first visit, each lighting up its place in the menu. It never blocks the page, and Settings can replay it. */
export function Tour() {
    const {t} = useApp();
    const done = useTourDone();
    const {pathname} = useLocation();
    const [step, setStep] = useState(0);
    const next = useRef<HTMLButtonElement>(null);
    const open = !done && pathname === HOME;
    const current = TOUR_STEPS[step];

    useEffect(() => {
        if (!open) return;
        const link = document.querySelector<HTMLElement>(`.nav-links a[href$="${current.href}"]`);
        link?.classList.add('tour-spot');
        return () => link?.classList.remove('tour-spot');
    }, [open, current.href]);

    useEffect(() => {
        if (!open) return;
        const onKey = (event: KeyboardEvent) => {
            if (event.key === 'Escape' && !document.querySelector('dialog[open]')) finishTour();
        };
        document.addEventListener('keydown', onKey);
        return () => document.removeEventListener('keydown', onKey);
    }, [open]);

    useEffect(() => {
        if (open && step > 0) next.current?.focus({preventScroll: true});
    }, [open, step]);

    if (!open) return null;
    const last = step === TOUR_STEPS.length - 1;
    return (
        <aside id="tour" className="tour" role="region" aria-label={t('tour.label')}>
            <p className="tour-count muted small">{t('tour.step', step + 1, TOUR_STEPS.length)}</p>
            <div aria-live="polite">
                <h2>{t(`tour.${current.key}.title`)}</h2>
                <p>{t(`tour.${current.key}.text`)}</p>
            </div>
            <div className="tour-actions">
                <button type="button" className="btn btn-ghost" id="tour-skip" onClick={finishTour}>{t('tour.skip')}</button>
                <button type="button" className="btn btn-primary" id="tour-next" ref={next} onClick={() => (last ? finishTour() : setStep(step + 1))}>
                    <span>{last ? t('tour.done') : t('tour.next')}</span> <Icon name={last ? 'check' : 'play'} />
                </button>
            </div>
        </aside>
    );
}
