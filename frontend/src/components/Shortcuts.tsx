import {useEffect, useRef, useState, type ReactNode} from 'react';
import {useNavigate} from 'react-router-dom';
import {useApp} from '../context/AppContext';
import {dialogOpen, isTyping} from '../lib/text';
import {HOME} from '../lib/showcase';
import {openPalette} from './Palette';

const GO: Record<string, string> = {h: HOME, r: '/session', e: '/entries', s: '/stats', i: '/import'};

export const SHOW_SHORTCUTS = 'show-shortcuts';

/**
 * Global keyboard: Ctrl/Cmd+K opens the palette, "?" lists the shortcuts, "/" searches, and "g" then a letter
 * goes to a page. Also hosts the shortcuts dialog.
 */
export function Shortcuts() {
    const {t} = useApp();
    const navigate = useNavigate();
    const [open, setOpen] = useState(false);
    const [times, setTimes] = useState(0);
    const requested = useRef(0); // see Palette: a close reported late must not undo a newer request to open
    const shown = useRef(0);
    const dialog = useRef<HTMLDialogElement>(null);
    const chord = useRef(0);

    useEffect(() => {
        const show = () => { requested.current++; setTimes((n) => n + 1); setOpen(true); };
        document.addEventListener(SHOW_SHORTCUTS, show);
        const onKey = (event: KeyboardEvent) => {
            if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
                event.preventDefault();
                openPalette();
                return;
            }
            if (event.ctrlKey || event.metaKey || event.altKey || isTyping() || dialogOpen()) return;
            if (chord.current) {
                clearTimeout(chord.current);
                chord.current = 0;
                const url = GO[event.key.toLowerCase()];
                if (url) {
                    event.preventDefault();
                    navigate(url, {viewTransition: true});
                }
                return;
            }
            if (event.key === 'g' && !document.querySelector('.session')) {
                chord.current = window.setTimeout(() => { chord.current = 0; }, 900);
            } else if (event.key === '?') {
                requested.current++;
                setTimes((n) => n + 1);
                setOpen(true);
            } else if (event.key === '/') {
                const search = document.querySelector<HTMLInputElement>('[data-search]');
                event.preventDefault();
                if (search) search.focus();
                else openPalette();
            }
        };
        document.addEventListener('keydown', onKey);
        return () => {
            document.removeEventListener(SHOW_SHORTCUTS, show);
            document.removeEventListener('keydown', onKey);
        };
    }, [navigate]);

    useEffect(() => {
        shown.current = requested.current;
        if (open && !dialog.current?.open) dialog.current?.showModal();
    }, [open, times]);

    if (!open) return null;

    const row = (keys: string[], text: string): ReactNode => (
        <>
            <span>{keys.map((key, index) => <span key={key + index}>{index ? ' ' : ''}<kbd>{key}</kbd></span>)}</span>
            <span className="muted">{text}</span>
        </>
    );

    return (
        <dialog id="shortcuts" ref={dialog} aria-label={t('shortcuts.title')} onClose={() => { if (!dialog.current?.open && requested.current === shown.current) setOpen(false); }}>
            <form method="dialog" className="dialog-body">
                <h2>{t('shortcuts.title')}</h2>
                <div className="shortcut-grid">
                    <h3>{t('shortcuts.review')}</h3>
                    {row([t('shortcuts.spaceKey')], t('shortcuts.reveal'))}
                    {row(['←'], t('shortcuts.struggled'))}
                    {row(['→'], t('shortcuts.remembered'))}
                    {row(['↓'], t('shortcuts.half'))}
                    {row(['↑'], t('shortcuts.easy'))}
                    {row(['Enter'], t('shortcuts.enter'))}
                    {row(['Esc'], t('shortcuts.exit'))}
                    <h3>{t('shortcuts.anywhere')}</h3>
                    {row(['Ctrl', 'K'], t('shortcuts.palette'))}
                    {row(['/'], t('shortcuts.search'))}
                    {row(['g', 'h'], t('shortcuts.goHome'))}
                    {row(['g', 'r'], t('shortcuts.goReview'))}
                    {row(['g', 'e'], t('shortcuts.goEntries'))}
                    {row(['g', 's'], t('shortcuts.goStats'))}
                    {row(['g', 'i'], t('shortcuts.goImport'))}
                    {row(['?'], t('shortcuts.help'))}
                </div>
                <div className="dialog-actions"><button className="btn" value="close">{t('common.close')}</button></div>
            </form>
        </dialog>
    );
}
