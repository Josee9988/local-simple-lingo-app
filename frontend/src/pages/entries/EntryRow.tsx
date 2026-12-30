import {memo, useEffect, useRef, useState, type PointerEvent as ReactPointerEvent} from 'react';
import {Icon} from '../../components/Icon';
import {rise} from '../../components/ui';
import {useApp} from '../../context/AppContext';
import {useColumns} from '../../context/Columns';
import {useToast} from '../../context/Toasts';
import {api} from '../../lib/api';
import {dueLabel, percent} from '../../lib/format';
import type {Entry} from '../../lib/types';

/** Edits still waiting for their pause: flushed when the tab is hidden or closed, so nothing typed is lost. */
const unsaved = new Set<() => void>();
const flushAll = () => [...unsaved].forEach((flush) => flush());
document.addEventListener('visibilitychange', () => document.visibilityState === 'hidden' && flushAll());
addEventListener('pagehide', flushAll);

/**
 * Edited in place and saved as you type (after a short pause), when you leave the field, and when the
 * tab is hidden or closed: there is no save button and nothing to lose.
 */
function TextInput({entry, field, onSaved}: {entry: Entry; field: 'front' | 'back'; onSaved: (entry: Entry) => void}) {
    const {t, languageName, base} = useApp();
    const toast = useToast();
    const input = useRef<HTMLInputElement>(null);
    const [value, setValue] = useState(entry[field]);
    const [state, setState] = useState<'' | 'saved' | 'invalid'>('');
    const timer = useRef(0);
    const latest = useRef({value, entry});
    latest.current = {value, entry};
    const saveRef = useRef<(keepalive?: boolean, silent?: boolean) => Promise<void>>(async () => undefined);
    const sent = useRef(entry[field]); // the last text the server has been given, which may still be on its way
    const atFocus = useRef(entry[field]); // what Escape goes back to
    const flush = useRef(() => void saveRef.current(true)).current; // one stable function per input, so it can be added and removed

    // follow the entry when it changes from elsewhere, but never while the learner is typing here
    useEffect(() => {
        sent.current = entry[field];
        if (document.activeElement !== input.current) setValue(entry[field]);
    }, [entry, field]);

    const save = async (keepalive = false, silent = false) => {
        clearTimeout(timer.current);
        unsaved.delete(flush);
        const {value: text, entry: current} = latest.current;
        if (text === sent.current) return;
        if (!text.trim() && current.type !== 'IMAGE') {
            // an emptied box is left alone while the learner is still in it
            if (!silent && document.activeElement !== input.current) setValue(sent.current);
            return;
        }
        const before = sent.current;
        sent.current = text;
        try {
            onSaved(await api.patch<Entry>(`/api/entries/${current.id}`, {[field]: text}, {keepalive}));
            if (silent) return;
            setState('saved');
            setTimeout(() => setState(''), 900);
        } catch (error) {
            if (sent.current === text) sent.current = before;
            if (silent) return;
            setState('invalid');
            toast((error as Error).message, {kind: 'error'});
        }
    };
    saveRef.current = save;

    // a row can vanish (filter, search, leaving the page) before the pause is over: save what is waiting
    useEffect(() => () => {
        clearTimeout(timer.current);
        if (unsaved.has(flush)) void saveRef.current(true, true);
    }, [flush]);

    const label = languageName(field === 'front' ? entry.language : base);
    const placeholder = entry.type === 'IMAGE' ? (field === 'front' ? t('entry.imageTitle') : t('entry.imageNotes')) : undefined;
    return (
        <input ref={input} className={state} value={value} aria-label={t('entry.front', label)} autoComplete="off" placeholder={placeholder}
               lang={field === 'front' ? entry.language : base}
               onChange={(event) => {
                   setValue(event.target.value);
                   latest.current.value = event.target.value;
                   unsaved.add(flush);
                   clearTimeout(timer.current);
                   timer.current = window.setTimeout(() => void save(), 700);
               }}
               onFocus={() => { atFocus.current = latest.current.value; }}
               onBlur={() => void save()}
               onKeyDown={(event) => {
                   if (event.key === 'Enter' && !event.nativeEvent.isComposing) input.current?.blur();
                   if (event.key === 'Escape') {
                       setValue(atFocus.current);
                       latest.current.value = atFocus.current;
                       void save(); // an autosave may have happened since: this puts the old text back
                       input.current?.blur();
                   }
               }} />
    );
}

function Meta({entry}: {entry: Entry}) {
    const {t, scope, languages, languageName} = useApp();
    const failureRate = entry.reviews ? entry.failures / entry.reviews : 0;
    return (
        <div className="entry-meta">
            {!scope && languages.length > 1 && <span className="chip">{languageName(entry.language)}</span>}
            {entry.starter && <span className="chip starter" title={t('chip.starterHint')}><Icon name="check" /> {t('chip.starter')}</span>}
            {entry.suspended && <span className="chip">{t('chip.paused')}</span>}
            {entry.tags.map((tag) => <span key={tag} className="chip tag"><Icon name="tag" />{tag}</span>)}
            {entry.leech && <span className="chip bad" title={t('chip.leechHint')}>{t('chip.leech')}</span>}
            {entry.type === 'NOTE' && <span className="chip">{t('type.note')}</span>}
            {entry.type === 'IMAGE' && <span className="chip">{t('type.image')}</span>}
            <span className={`chip ${entry.state === 'NEW' ? 'new' : entry.state === 'REVIEW' ? 'good' : 'again'}`}>
                {entry.state === 'NEW' ? t('state.NEW') : `${t(`state.${entry.state}`)} · ${dueLabel(entry.dueAt, entry.state, t)}`}
            </span>
            {entry.failures > 0 && (
                <span className={`chip ${failureRate > 0.3 ? 'bad' : ''}`} title={t('chip.failuresHint', entry.failures, entry.reviews)}>{t('chip.failures', entry.failures, entry.reviews)}</span>
            )}
            {entry.recall != null && (
                <span className={`recall ${entry.recall < 0.7 ? 'low' : entry.recall < 0.88 ? 'mid' : ''}`} title={t('chip.recallHint', percent(entry.recall))} role="img" aria-label={t('chip.recallLabel', percent(entry.recall))}>
                    <i style={{width: `${Math.round(entry.recall * 100)}%`}} />
                </span>
            )}
        </div>
    );
}

export interface RowHandlers {
    onSaved: (entry: Entry) => void;
    onMenu: (entry: Entry, anchor: HTMLElement) => void;
    onThumb: (entry: Entry) => void;
    onDrag: (event: ReactPointerEvent<HTMLButtonElement>, entry: Entry) => void;
    onKeyMove: (entry: Entry, direction: -1 | 1) => void;
}

/** One entry of the list: handle, the two texts (in column order), its state, and its menu. */
export const EntryRow = memo(function EntryRow({entry, index, animate, reorderable, flash, handlers}: {
    entry: Entry; index: number; animate: boolean; reorderable: boolean; flash: boolean; handlers: RowHandlers;
}) {
    const {t} = useApp();
    const {sides} = useColumns();
    const staged = animate && index < 14;
    const column = (field: 'front' | 'back', className: string) => {
        const withThumb = entry.type === 'IMAGE' && field === 'front';
        return (
            <div className={`${className}${withThumb ? ' with-thumb' : ''}`}>
                {withThumb && (
                    <button type="button" className="thumb-btn" onClick={() => handlers.onThumb(entry)}>
                        <img className="thumb" src={entry.thumbnailUrl ?? ''} alt={t('entry.imageAlt', entry.front)} loading="lazy" decoding="async" />
                    </button>
                )}
                <TextInput entry={entry} field={field} onSaved={handlers.onSaved} />
            </div>
        );
    };
    return (
        <li className={`entry${entry.suspended ? ' paused' : ''}${entry.starter ? ' starter' : ''}${staged ? ' rise' : ''}${flash ? ' flash' : ''}`} style={staged ? rise(index) : undefined} data-id={entry.id}>
            <button type="button" className="handle" disabled={!reorderable} title={reorderable ? t('entries.moveTitle') : t('entries.moveDisabled')}
                    aria-label={t('entries.moveLabel', entry.front)}
                    onPointerDown={(event) => handlers.onDrag(event, entry)}
                    onKeyDown={(event) => {
                        if (event.key !== 'ArrowUp' && event.key !== 'ArrowDown') return;
                        event.preventDefault();
                        handlers.onKeyMove(entry, event.key === 'ArrowUp' ? -1 : 1);
                    }}>
                <Icon name="grip" />
            </button>
            {column(sides[0], 'col-a')}
            {column(sides[1], 'col-b')}
            <Meta entry={entry} />
            <button type="button" className="icon-btn entry-menu-btn" aria-label={t('menu.title', entry.front)} aria-haspopup="menu"
                    onClick={(event) => handlers.onMenu(entry, event.currentTarget)}>
                <Icon name="more" />
            </button>
        </li>
    );
});
