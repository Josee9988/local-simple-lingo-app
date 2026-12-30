import {useCallback, useEffect, useMemo, useRef, useState, type PointerEvent as ReactPointerEvent} from 'react';
import {Pet} from '../fun/Pet';
import {Link, useSearchParams} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {PairForm} from '../components/PairForm';
import {rise, usePageMeta} from '../components/ui';
import {Sprout} from '../fun/Sprout';
import {useApp} from '../context/AppContext';
import {useColumns} from '../context/Columns';
import {useConfirm} from '../context/Dialogs';
import {useToast} from '../context/Toasts';
import {api, queryString} from '../lib/api';
import {dialogOpen, isTyping} from '../lib/text';
import type {Entry, Facets, TagCount} from '../lib/types';
import {Lightbox, PhotoIntake, TagsDialog} from './entries/Dialogs';
import {EntryMenu} from './entries/EntryMenu';
import {EntryRow, type RowHandlers} from './entries/EntryRow';

/**
 * The vocabulary list: live search, quick filters with counts, sorting, in-place editing, a per-row menu and
 * manual ordering (drag the handle, or focus it and use ↑ / ↓). Long lists are drawn in batches that load by
 * themselves as you scroll, so a few thousand entries cost no more than a few dozen.
 */
const FILTERS: [string, string, keyof Facets][] = [
    ['ALL', 'filter.all', 'all'], ['DUE', 'filter.due', 'due'], ['NEW', 'filter.new', 'newEntries'],
    ['LEARNING', 'filter.learning', 'learning'], ['REVIEW', 'filter.review', 'graduated'],
    ['FAILED', 'filter.failed', 'failed'], ['HARD', 'filter.hard', 'hard'],
    ['LEECH', 'filter.leech', 'leeches'], ['SUSPENDED', 'filter.suspended', 'suspended'],
    ['OWN', 'filter.own', 'own'], ['STARTER', 'filter.starter', 'starter'],
];
const TYPES: [string | null, string, keyof Facets][] = [[null, 'type.all', 'all'], ['CARD', 'type.cards', 'cards'], ['NOTE', 'type.notes', 'notes'], ['IMAGE', 'type.images', 'images']];
const SORTS = [['MANUAL', 'manual'], ['FAILED', 'failed'], ['HARD', 'hard'], ['RECALL', 'recall'], ['DUE', 'due'], ['NEWEST', 'newest'], ['OLDEST', 'oldest'], ['ALPHABETICAL', 'alpha']];
const BATCH = 100;

export function Entries() {
    usePageMeta('entries');
    const {t, tn, scope, languages, base, languageName} = useApp();
    const {sides, swapped, toggle} = useColumns();
    const toast = useToast();
    const confirm = useConfirm();
    const [params, setParams] = useSearchParams();

    // the address bar is the source of truth for the query, so links and the palette can open a search
    const query = {q: params.get('q') ?? '', type: params.get('type'), filter: params.get('filter') ?? 'ALL', sort: params.get('sort') ?? 'MANUAL', tag: params.get('tag')};
    const [search, setSearch] = useState(query.q);
    // the address holds the trimmed text: copying our own writes back would eat the space being typed
    const written = useRef(query.q);
    useEffect(() => {
        if (query.q === written.current) return;
        written.current = query.q;
        setSearch(query.q);
    }, [query.q]);

    const [entries, setEntries] = useState<Entry[]>([]);
    const [facets, setFacets] = useState<Facets | null>(null);
    const [tags, setTags] = useState<TagCount[]>([]);
    const [tagging, setTagging] = useState<Entry | null>(null);
    const [shown, setShown] = useState(BATCH);
    const [animate, setAnimate] = useState(true);
    const [flash, setFlash] = useState<number | null>(null);
    const [message, setMessage] = useState<{text: string; error: boolean} | null>(null);
    const [menu, setMenu] = useState<{entry: Entry; anchor: HTMLElement} | null>(null);
    const [zoom, setZoom] = useState<Entry | null>(null);
    const [pick, setPick] = useState(0);
    const list = useRef<HTMLUListElement>(null);
    const token = useRef(0);
    const entriesRef = useRef(entries);
    entriesRef.current = entries;
    const queryKey = params.toString();

    /** Reordering only makes sense on the complete list in manual order. */
    const canReorder = query.sort === 'MANUAL' && query.filter === 'ALL' && !query.type && !query.tag && !query.q.trim();

    const load = useCallback(async (animateRows: boolean) => {
        const mine = ++token.current;
        const p = new URLSearchParams(queryKey);
        const filters = {q: p.get('q')?.trim(), type: p.get('type'), filter: p.get('filter') !== 'ALL' ? p.get('filter') : null, sort: p.get('sort') !== 'MANUAL' ? p.get('sort') : null, tag: p.get('tag'), language: scope};
        try {
            const [found, counts, labels] = await Promise.all([
                api.get<Entry[]>(`/api/entries${queryString(filters)}`),
                api.get<Facets>(`/api/entries/facets${queryString({language: scope})}`),
                api.get<TagCount[]>(`/api/entries/tags${queryString({language: scope})}`).catch(() => [] as TagCount[]),
            ]);
            if (mine !== token.current) return; // a newer request superseded this one
            setEntries(found);
            setFacets(counts);
            setTags(labels);
            setAnimate(animateRows);
            if (animateRows) setShown(Math.min(BATCH, found.length));
        } catch (error) {
            toast(t('entries.loadError', (error as Error).message), {kind: 'error', timeout: 6000});
        }
    }, [queryKey, scope, t, toast]);

    useEffect(() => {
        void load(true);
    }, [load]);

    const reload = () => load(false);

    /** Changes part of the query. It starts from the address as it is right now, so two quick changes (typing, then sorting) never undo each other. */
    const setQuery = (patch: Partial<typeof query>) => {
        const now = new URLSearchParams(window.location.search);
        const next = {q: now.get('q') ?? '', type: now.get('type'), filter: now.get('filter') ?? 'ALL', sort: now.get('sort') ?? 'MANUAL', tag: now.get('tag'), ...patch};
        const out = new URLSearchParams();
        written.current = next.q.trim();
        if (next.q.trim()) out.set('q', next.q.trim());
        if (next.type) out.set('type', next.type);
        if (next.filter !== 'ALL') out.set('filter', next.filter);
        if (next.sort !== 'MANUAL') out.set('sort', next.sort);
        if (next.tag) out.set('tag', next.tag);
        setParams(out, {replace: true});
    };

    // live search: a moment after the last keystroke
    useEffect(() => {
        if (search.trim() === query.q) return;
        const timer = setTimeout(() => setQuery({q: search}), 120);
        return () => clearTimeout(timer);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [search]);

    const flashRow = (id: number) => {
        setFlash(id);
        setTimeout(() => setFlash((current) => (current === id ? null : current)), 1500);
    };

    // ---- batches: the "show more" button also loads on its own when it scrolls into view ----
    const more = useRef<HTMLButtonElement>(null);
    const remaining = entries.length - shown;
    const showMore = useCallback(() => setShown((n) => Math.min(n + BATCH, entriesRef.current.length)), []);
    useEffect(() => {
        const element = more.current;
        if (!element) return;
        const observer = new IntersectionObserver((seen) => {
            if (seen.some((s) => s.isIntersecting)) showMore();
        }, {rootMargin: '400px'});
        observer.observe(element);
        return () => observer.disconnect();
    }, [showMore, remaining > 0]);

    // ---- editing, menu, dialogs ----
    const patch = async (entry: Entry, body: Record<string, unknown>, text = t('toast.saved')) => {
        try {
            await api.patch(`/api/entries/${entry.id}`, body);
            toast(text);
            void reload();
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };
    const resetEntry = async (entry: Entry) => {
        const ok = await confirm({title: t('dialog.reset.title'), message: t('dialog.reset.text', entry.front), confirm: t('dialog.reset.confirm')});
        if (!ok) return;
        try {
            await api.post(`/api/entries/${entry.id}/reset`);
            toast(t('toast.reset'));
            void reload();
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };
    const removeEntry = async (entry: Entry) => {
        const ok = await confirm({title: t('dialog.delete.title'), message: t('dialog.delete.text', entry.front), confirm: t('dialog.delete.confirm'), danger: true});
        if (!ok) return;
        try {
            await api.del(`/api/entries/${entry.id}`);
            list.current?.querySelector(`[data-id="${entry.id}"]`)?.animate([{opacity: 1, transform: 'none'}, {opacity: 0, transform: 'translateX(40px)'}], {duration: 220, fill: 'forwards'});
            setTimeout(() => void reload(), 200);
            toast(t('toast.deleted'));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    // ---- reordering: pointer events work for mouse, pen and touch ----
    /** Moves in the UI straight away and tells the server; reloads the list if the server disagrees. */
    const moveEntry = async (id: number, beforeId: number | null, refocus: boolean) => {
        if (id === beforeId) return;
        const current = [...entriesRef.current];
        const from = current.findIndex((e) => e.id === id);
        const [moved] = current.splice(from, 1);
        const to = beforeId === null ? current.length : current.findIndex((e) => e.id === beforeId);
        current.splice(to, 0, moved);
        setEntries(current);
        setAnimate(false);
        flashRow(id);
        if (refocus) requestAnimationFrame(() => list.current?.querySelector<HTMLElement>(`[data-id="${id}"] .handle`)?.focus());
        try {
            await api.post(`/api/entries/${id}/move`, {beforeId});
        } catch (error) {
            toast(t('entries.moveError', (error as Error).message), {kind: 'error'});
            void reload();
        }
    };

    const beginDrag = (event: ReactPointerEvent<HTMLButtonElement>, entry: Entry) => {
        if (!canReorder || event.button > 0 || !list.current) return;
        event.preventDefault();
        const handle = event.currentTarget;
        const container = list.current;
        const row = handle.closest<HTMLElement>('.entry')!;
        const startY = event.clientY;
        const startScroll = scrollY;
        let before = row.nextElementSibling as HTMLElement | null;
        row.classList.add('dragging');
        handle.setPointerCapture(event.pointerId);

        const mark = () => {
            container.querySelectorAll('.drop-before, .drop-after').forEach((r) => r.classList.remove('drop-before', 'drop-after'));
            if (before) before.classList.add('drop-before');
            else container.lastElementChild?.classList.add('drop-after');
        };
        const onMove = (e: PointerEvent) => {
            row.style.transform = `translateY(${e.clientY - startY + scrollY - startScroll}px)`;
            before = ([...container.children] as HTMLElement[]).filter((r) => r !== row).find((r) => {
                const box = r.getBoundingClientRect();
                return e.clientY < box.top + box.height / 2;
            }) ?? null;
            mark();
            if (e.clientY < 90) scrollBy(0, -14);
            else if (e.clientY > innerHeight - 90) scrollBy(0, 14);
        };
        const onEnd = (e: PointerEvent) => {
            handle.removeEventListener('pointermove', onMove);
            handle.removeEventListener('pointerup', onEnd);
            handle.removeEventListener('pointercancel', onEnd);
            row.classList.remove('dragging');
            row.style.transform = '';
            container.querySelectorAll('.drop-before, .drop-after').forEach((r) => r.classList.remove('drop-before', 'drop-after'));
            if (e.type === 'pointerup') {
                const all = entriesRef.current;
                void moveEntry(entry.id, before ? Number(before.dataset.id) : shown < all.length ? all[shown].id : null, false);
            }
        };
        handle.addEventListener('pointermove', onMove);
        handle.addEventListener('pointerup', onEnd);
        handle.addEventListener('pointercancel', onEnd);
        mark();
    };

    const keyMove = (entry: Entry, direction: -1 | 1) => {
        const row = list.current?.querySelector<HTMLElement>(`[data-id="${entry.id}"]`);
        const neighbour = (direction < 0 ? row?.previousElementSibling : row?.nextElementSibling) as HTMLElement | null | undefined;
        if (!neighbour) return;
        const before = direction < 0 ? neighbour : (neighbour.nextElementSibling as HTMLElement | null);
        const all = entriesRef.current;
        void moveEntry(entry.id, before ? Number(before.dataset.id) : shown < all.length ? all[shown].id : null, true); // (the list may go on below what is drawn)
    };

    const handlers = useMemo<RowHandlers>(() => ({
        onSaved: (saved) => setEntries((current) => current.map((e) => (e.id === saved.id ? saved : e))),
        onMenu: (entry, anchor) => setMenu({entry, anchor}),
        onThumb: setZoom,
        onDrag: beginDrag,
        onKeyMove: keyMove,
    // eslint-disable-next-line react-hooks/exhaustive-deps
    }), [canReorder, shown]);

    // ---- adding ----
    const add = async (front: string, back: string, language: string | null) => {
        try {
            const created = await api.post<Entry>('/api/entries', {front, back, language});
            setMessage({text: t('form.addedAs', t(created.type === 'CARD' ? 'type.card' : 'type.note')), error: false});
            await reload();
            flashRow(created.id);
            return true;
        } catch (error) {
            setMessage({text: (error as Error).message, error: true});
            return false;
        }
    };

    useEffect(() => {
        const onKey = (event: KeyboardEvent) => {
            if (event.key === 'n' && !event.ctrlKey && !event.metaKey && !event.altKey && !isTyping() && !dialogOpen()) {
                event.preventDefault();
                document.querySelector<HTMLInputElement>('#add input:not([name=language])')?.focus();
            }
        };
        document.addEventListener('keydown', onKey);
        return () => document.removeEventListener('keydown', onKey);
    }, []);

    const filtering = Boolean(query.q.trim() || query.type || query.tag || query.filter !== 'ALL');
    const hasEntries = Boolean(facets && facets.all > 0);
    const studied = scope ?? entries[0]?.language ?? languages[0]?.code;
    const caption = {front: languageName(studied), back: languageName(base)};

    return (
        <main className="page wide" id="main" tabIndex={-1}>
            <div className="page-head rise">
                <div className="head-lead">
                    <Pet kind="book" />
                    <div>
                        <p className="eyebrow">{t('entries.eyebrow')}</p>
                        <h1>{t('entries.title')}</h1>
                    </div>
                </div>
                <div className="page-actions">
                    <a className="btn" href="/api/export.csv" download><Icon name="download" /> <span>{t('entries.export')}</span></a>
                    <Link className="btn" to="/import" viewTransition><Icon name="upload" /> <span>{t('entries.import')}</span></Link>
                </div>
            </div>

            <section className="card add-card rise" style={rise(1)}>
                <PairForm formId="add" frontId="add-front" backId="add-back" draftKey="entries-add" autoFocus onAdd={add} />
                <p id="add-msg" className={`hint${message?.error ? ' error' : ''}`} role="status">{message?.text ?? t('form.hint')}</p>
                <p id="cloze-hint" className="hint">{t('form.cloze')}</p>
                <div className="photo-bar">
                    <button id="photo-btn" type="button" className="btn" onClick={() => setPick((n) => n + 1)}><Icon name="upload" /> <span>{t('photo.add')}</span></button>
                    <p className="hint">{t('photo.hint')}</p>
                </div>
                <PhotoIntake pick={pick} onAdded={(created) => { void reload().then(() => flashRow(created.id)); }} />
            </section>

            <section className="toolbar rise" style={rise(2)} role="search" hidden={!hasEntries}>
                <div className="search">
                    <Icon name="search" />
                    <input id="search" data-search type="search" placeholder={t('entries.search.placeholder')} aria-label={t('entries.search.label')} autoComplete="off"
                           value={search} onChange={(event) => setSearch(event.target.value)}
                           onKeyDown={(event) => {
                               if (event.key === 'Escape') {
                                   setSearch('');
                                   setQuery({q: ''});
                                   (event.target as HTMLElement).blur();
                               }
                           }} />
                    <kbd aria-hidden="true">/</kbd>
                </div>
                <div id="chips" className="chips" role="group" aria-label={t('entries.filters')}>
                    {FILTERS.filter(([key, , facet]) => key === 'ALL' || key === query.filter || (facets?.[facet] ?? 0) > 0)
                        // "only mine" is the same list as "all" until there is starter material to hide
                        .filter(([key]) => key !== 'OWN' || key === query.filter || (facets?.starter ?? 0) > 0).map(([key, label, facet]) => (
                        <button key={key} type="button" className="fchip" aria-pressed={query.filter === key} onClick={() => setQuery({filter: key})}>
                            {t(label)}<span className="n">{facets?.[facet] ?? 0}</span>
                        </button>
                    ))}
                </div>
                {tags.length > 0 && (
                    <div id="tags" className="chips" role="group" aria-label={t('entries.tags')}>
                        {tags.map(({tag, entries: n}) => (
                            <button key={tag} type="button" className="fchip tagchip" aria-pressed={query.tag === tag} onClick={() => setQuery({tag: query.tag === tag ? null : tag})}>
                                <Icon name="tag" />{tag}<span className="n">{n}</span>
                            </button>
                        ))}
                        {query.tag && <Link id="study-tag" className="btn" to={`/session?mode=PRACTICE&tag=${encodeURIComponent(query.tag)}`} viewTransition><Icon name="play" /> <span>{t('entries.studyTag', query.tag)}</span></Link>}
                    </div>
                )}
                <div className="toolbar-row">
                    <div id="types" className="seg" role="group" aria-label={t('entries.types')}>
                        {TYPES.map(([key, label, facet]) => (
                            <button key={String(key)} type="button" aria-pressed={query.type === key} onClick={() => setQuery({type: key})}>{`${t(label)} ${facets?.[facet] ?? ''}`.trim()}</button>
                        ))}
                    </div>
                    <label className="muted small"><span>{t('entries.sort.label')}</span>
                        <select id="sort" value={query.sort} onChange={(event) => setQuery({sort: event.target.value})}>
                            {SORTS.map(([value, key]) => <option key={value} value={value}>{t(`entries.sort.${key}`)}</option>)}
                        </select>
                    </label>
                    <span id="count" className="muted small" aria-live="polite">{facets ? tn('entries.count', facets.all, entries.length) : ''}</span>
                </div>
            </section>

            <div id="columns" className="entry-columns" hidden={!hasEntries}>
                <span />
                <span className="swap">{caption[sides[0]]}
                    <button type="button" title={swapped ? t('entries.swapTitleBack', caption.front) : t('entries.swapTitle', caption.front)} aria-label={t('entries.swap')} onClick={toggle}><Icon name="swap" /></button>
                </span>
                <span>{caption[sides[1]]}</span>
                <span className="meta-col" style={{textAlign: 'right'}}>{t('entries.stateColumn')}</span>
                <span />
            </div>
            <ul id="list" className="entry-list" ref={list} aria-label={t('entries.list')}>
                {entries.slice(0, shown).map((entry, index) => (
                    <EntryRow key={entry.id} entry={entry} index={index} animate={animate} reorderable={canReorder} flash={flash === entry.id} handlers={handlers} />
                ))}
            </ul>
            <div className="center" id="more-wrap" hidden={remaining <= 0}>
                <button id="more" ref={more} type="button" className="btn" onClick={showMore}>{t('entries.showMore', Math.max(remaining, 0))}</button>
            </div>
            <div id="empty" className="empty-state" hidden={entries.length > 0 || facets === null}>
                <div className="empty-art mascot" aria-hidden="true"><Sprout mood={filtering ? 'search' : 'happy'} /></div>
                <strong id="empty-title">{filtering ? t('entries.noMatch.title') : t('entries.none.title')}</strong>
                <span id="empty-text">{filtering ? t('entries.noMatch.text') : t('entries.none.text')}</span>
            </div>

            <EntryMenu target={menu} onMove={canReorder ? keyMove : undefined} onClose={() => setMenu(null)} actions={{patch: (e, b, m) => void patch(e, b, m), reset: (e) => void resetEntry(e), tags: setTagging, remove: (e) => void removeEntry(e)}} />
            {tagging && <TagsDialog key={tagging.id} entry={tagging} known={tags.map((x) => x.tag)} onDone={(updated) => { setTagging(null); if (updated) void reload().then(() => flashRow(updated.id)); }} />}
            {zoom && zoom.imageUrl && <Lightbox src={zoom.imageUrl} alt={zoom.front} onClose={() => setZoom(null)} />}
        </main>
    );
}
