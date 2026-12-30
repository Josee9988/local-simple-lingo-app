import {useEffect, useRef} from 'react';
import {Icon} from '../../components/Icon';
import {useApp} from '../../context/AppContext';
import type {Entry} from '../../lib/types';

export interface MenuActions {
    patch: (entry: Entry, body: Record<string, unknown>, message?: string) => void;
    reset: (entry: Entry) => void;
    tags: (entry: Entry) => void;
    remove: (entry: Entry) => void;
}

/** The per-row menu, a popover anchored to the row's "more" button. */
export function EntryMenu({target, actions, onMove, onClose}: {
    target: {entry: Entry; anchor: HTMLElement} | null; actions: MenuActions;
    /** Given only while the list can be reordered. */
    onMove?: (entry: Entry, direction: -1 | 1) => void;
    onClose: () => void;
}) {
    const {t, languages, languageName} = useApp();
    const menu = useRef<HTMLDivElement>(null);

    useEffect(() => {
        const element = menu.current;
        if (!element || !target) return;
        element.showPopover();
        const box = target.anchor.getBoundingClientRect();
        const width = element.offsetWidth;
        const height = element.offsetHeight;
        element.style.left = `${Math.max(8, Math.min(box.right - width, innerWidth - width - 8))}px`;
        element.style.top = `${box.bottom + height + 14 > innerHeight ? Math.max(8, box.top - height - 6) : box.bottom + 6}px`;
        element.querySelector('button')?.focus();
    }, [target]);

    const entry = target?.entry;
    const act = (fn: () => void) => () => {
        menu.current?.hidePopover();
        fn();
    };
    const typeItem = (value: string, label: string) => entry && (
        <button type="button" role="menuitemradio" key={value}
                aria-checked={(value === 'AUTO' && !entry.typeOverridden) || (entry.typeOverridden && entry.type === value)}
                onClick={act(() => actions.patch(entry, {type: value}))}>
            <Icon name="check" />{label}
        </button>
    );
    const moves = entry ? languages.filter((l) => l.code !== entry.language) : [];

    return (
        <div id="entry-menu" className="menu" popover="auto" role="menu" ref={menu} aria-label={entry ? t('menu.title', entry.front) : undefined}
             onKeyDown={(event) => {
                 const items = [...(menu.current?.querySelectorAll('button') ?? [])];
                 const at = items.indexOf(document.activeElement as HTMLButtonElement);
                 const next = ({ArrowDown: at + 1, ArrowUp: at - 1, Home: 0, End: items.length - 1} as Record<string, number>)[event.key];
                 if (next === undefined || !items.length) return;
                 event.preventDefault();
                 items[(next + items.length) % items.length]?.focus();
             }}
             onToggle={(event) => { if ((event.nativeEvent as ToggleEvent).newState === 'closed') onClose(); }}>
            {entry && (
                <>
                    {entry.type !== 'IMAGE' && (
                        <>
                            <div className="menu-title">{t('menu.type')}</div>
                            {typeItem('AUTO', t('menu.typeAuto'))}{typeItem('CARD', t('menu.typeCard'))}{typeItem('NOTE', t('menu.typeNote'))}
                            <hr />
                        </>
                    )}
                    {moves.map((language) => (
                        <button type="button" role="menuitem" key={language.code} onClick={act(() => actions.patch(entry, {language: language.code}, t('toast.moved', languageName(language.code))))}>
                            <Icon name="swap" />{t('menu.language', languageName(language.code))}
                        </button>
                    ))}
                    {moves.length > 0 && <hr />}
                    {onMove && (
                        <>
                            <button type="button" role="menuitem" onClick={act(() => onMove(entry, -1))}><Icon name="grip" />{t('menu.moveUp')}</button>
                            <button type="button" role="menuitem" onClick={act(() => onMove(entry, 1))}><Icon name="grip" />{t('menu.moveDown')}</button>
                            <hr />
                        </>
                    )}
                    <button type="button" role="menuitem" onClick={act(() => actions.tags(entry))}><Icon name="tag" />{t('menu.tags')}</button>
                    {entry.suspended
                        ? <button type="button" role="menuitem" onClick={act(() => actions.patch(entry, {suspended: false}, t('toast.resumed')))}><Icon name="play" />{t('menu.resume')}</button>
                        : <button type="button" role="menuitem" onClick={act(() => actions.patch(entry, {suspended: true}, t('toast.paused')))}><Icon name="pause" />{t('menu.pause')}</button>}
                    <button type="button" role="menuitem" onClick={act(() => actions.reset(entry))}><Icon name="reset" />{t('menu.reset')}</button>
                    <hr />
                    <button type="button" role="menuitem" className="danger" onClick={act(() => actions.remove(entry))}><Icon name="trash" />{t('menu.delete')}</button>
                </>
            )}
        </div>
    );
}
