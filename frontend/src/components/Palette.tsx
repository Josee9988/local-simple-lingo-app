import {useEffect, useRef, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {useApp} from '../context/AppContext';
import {useColumns} from '../context/Columns';
import {useInstall} from '../context/Install';
import {api, queryString} from '../lib/api';
import {fold} from '../lib/format';
import {HOME, notifyBlocked, SHOWCASE} from '../lib/showcase';
import {toggleTheme} from '../lib/theme';
import type {Entry} from '../lib/types';
import {Icon} from './Icon';
import {SHOW_SHORTCUTS} from './Shortcuts';

const OPEN = 'open-palette';
export const openPalette = () => document.dispatchEvent(new CustomEvent(OPEN));

interface Row {
    label: string;
    keys?: string;
    icon: string;
    hint?: string | null;
    meta?: string;
    run: () => void;
}

/** Command palette (Ctrl/Cmd+K): actions you can filter, plus a live search of your entries. */
export function Palette() {
    const {t, scope} = useApp();
    const navigate = useNavigate();
    const {toggle: toggleColumns} = useColumns();
    const {canInstall, install} = useInstall();
    const [open, setOpen] = useState(false);
    const [times, setTimes] = useState(0);
    // Every request to open is counted. A dialog's close is reported a moment after it happens, so it can arrive after
    // the next request to open: it only counts if nobody has asked to open since the dialog was shown.
    const requested = useRef(0);
    const shownFor = useRef(0);
    const [query, setQuery] = useState('');
    const [found, setFound] = useState<Entry[]>([]);
    const [selected, setSelected] = useState(0);
    const dialog = useRef<HTMLDialogElement>(null);
    const input = useRef<HTMLInputElement>(null);
    const list = useRef<HTMLUListElement>(null);
    const token = useRef(0);

    useEffect(() => {
        const show = () => {
            setQuery('');
            setFound([]);
            setSelected(0);
            requested.current++;
            setTimes((n) => n + 1);
            setOpen(true);
        };
        document.addEventListener(OPEN, show);
        return () => document.removeEventListener(OPEN, show);
    }, []);

    useEffect(() => {
        if (!open) return;
        shownFor.current = requested.current;
        if (!dialog.current?.open) dialog.current?.showModal();
        input.current?.focus();
    }, [open, times]);

    // live search of entries, a little after the last keystroke
    useEffect(() => {
        const text = query.trim();
        const mine = ++token.current;
        if (text.length < 2) {
            setFound([]);
            return;
        }
        const timer = setTimeout(async () => {
            try {
                const result = await api.get<Entry[]>(`/api/entries${queryString({q: text, language: scope})}`);
                if (mine === token.current) setFound(result.slice(0, 6));
            } catch {
                setFound([]);
            }
        }, 120);
        return () => clearTimeout(timer);
    }, [query, scope]);

    const go = (url: string) => () => {
        dialog.current?.close();
        navigate(url, {viewTransition: true});
    };
    const close = (fn: () => void) => () => {
        dialog.current?.close();
        fn();
    };
    const commands: Row[] = ([
        ['start', 'play', 'g r', go('/session')],
        ['failed', 'target', null, go('/session?mode=failed')],
        ['home', 'home', 'g h', go(HOME)],
        ['entries', 'list', 'g e', go('/entries')],
        ['stats', 'chart', 'g s', go('/stats')],
        ['import', 'upload', 'g i', go('/import')],
        ['settings', 'sparkle', null, go('/settings')],
        ['export', 'download', null, close(() => (SHOWCASE ? notifyBlocked() : location.assign('/api/export.csv')))],
        ['api', 'code', null, close(() => (SHOWCASE ? notifyBlocked() : location.assign('/swagger-ui.html')))],
        ['theme', 'moon', null, close(() => toggleTheme())],
        ['swap', 'swap', null, close(toggleColumns)],
        ['shortcuts', 'keyboard', '?', close(() => document.dispatchEvent(new CustomEvent(SHOW_SHORTCUTS)))],
        ['install', 'download', null, close(() => void install())],
    ] as [string, string, string | null, () => void][])
        .filter(([id]) => id !== 'install' || canInstall)
        .map(([id, icon, hint, run]) => ({label: t(`palette.cmd.${id}`), keys: t(`palette.cmd.${id}Keys`), icon, hint, run}));

    const needle = fold(query.trim());
    const shown = commands.filter((command) => !needle || fold(`${command.label} ${command.keys}`).includes(needle));
    const entries: Row[] = found.map((entry) => ({
        label: `${entry.front}  →  ${entry.back}`,
        icon: 'search',
        meta: entry.suspended ? t('palette.paused') : entry.failures > 0 ? t('palette.fails', entry.failures) : '',
        run: go(`/entries?q=${encodeURIComponent(entry.front)}`),
    }));
    const rows = [...shown, ...entries];
    const active = Math.min(selected, Math.max(rows.length - 1, 0));

    const move = (delta: number) => {
        if (!rows.length) return;
        const next = (active + delta + rows.length) % rows.length;
        setSelected(next);
        requestAnimationFrame(() => list.current?.querySelectorAll('.palette-item')[next]?.scrollIntoView({block: 'nearest'}));
    };

    const item = (row: Row, position: number) => (
        <li key={`${row.label}-${position}`} id={`palette-option-${position}`} className="palette-item" role="option" aria-selected={position === active}
            onClick={row.run} onPointerMove={() => setSelected(position)}>
            <Icon name={row.icon} />
            <span className="label">{row.label}</span>
            {row.meta ? <span className="meta">{row.meta}</span> : null}
            {row.hint ? <kbd>{row.hint}</kbd> : null}
        </li>
    );

    if (!open) return null;
    return (
        <dialog ref={dialog} className="palette" aria-label={t('palette.dialog')} onClose={() => { if (!dialog.current?.open && requested.current === shownFor.current) setOpen(false); }}
                onClick={(event) => { if (event.target === dialog.current) dialog.current?.close(); }}>
            <input ref={input} className="palette-input" type="text" placeholder={t('palette.placeholder')} aria-label={t('palette.label')}
                   autoComplete="off" spellCheck={false} role="combobox" aria-expanded="true" aria-controls="palette-list" value={query}
                   aria-activedescendant={rows.length ? `palette-option-${active}` : undefined}
                   onChange={(event) => { setQuery(event.target.value); setSelected(0); }}
                   onKeyDown={(event) => {
                       if (event.key === 'ArrowDown') { event.preventDefault(); move(1); }
                       else if (event.key === 'ArrowUp') { event.preventDefault(); move(-1); }
                       else if (event.key === 'Enter') { event.preventDefault(); rows[active]?.run(); }
                   }} />
            <ul ref={list} className="palette-list" id="palette-list" role="listbox" aria-label={t('palette.dialog')}>
                {rows.length === 0 && <li className="palette-empty" role="presentation">{t('palette.empty')}</li>}
                {shown.length > 0 && <li className="palette-group" role="presentation">{needle ? t('palette.actions') : t('palette.goTo')}</li>}
                {shown.map((row, index) => item(row, index))}
                {entries.length > 0 && <li className="palette-group" role="presentation">{t('palette.entries')}</li>}
                {entries.map((row, index) => item(row, shown.length + index))}
            </ul>
            <div className="palette-foot">
                <span><kbd>↑↓</kbd> {t('palette.move')}</span>
                <span><kbd>↵</kbd> {t('palette.open')}</span>
                <span><kbd>esc</kbd> {t('palette.closeKey')}</span>
            </div>
        </dialog>
    );
}
