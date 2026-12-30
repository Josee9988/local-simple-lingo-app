import {useEffect, useRef, useState, type DragEvent} from 'react';
import {Pet} from '../fun/Pet';
import {useSearchParams} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {PackLibrary} from '../components/PackLibrary';
import {rise, usePageMeta} from '../components/ui';
import {useApp} from '../context/AppContext';
import {useColumns} from '../context/Columns';
import {useToast} from '../context/Toasts';
import {api} from '../lib/api';
import {decodeText} from '../lib/decode';
import type {ImportPreview, PackInfo} from '../lib/types';

/** The server also sends what a CSV row says about its language and labels, to be sent back on import. */
type Row = ImportPreview['rows'][number] & {language?: string | null; tags?: string | null};

/** Bulk entry: paste text or drop a CSV / Markdown file, check the preview, import. Optional starter packs below. */
export function Import() {
    usePageMeta('import');
    const {t, languages, scope, languageName, base, refresh} = useApp();
    const {sides, swapped, toggle} = useColumns();
    const toast = useToast();
    const [params] = useSearchParams();
    const [text, setText] = useState('');
    const [filename, setFilename] = useState<string | null>(null);
    const [format, setFormat] = useState('');
    const [language, setLanguage] = useState('');
    const [preview, setPreview] = useState<(Omit<ImportPreview, 'rows'> & {rows: Row[]}) | null>(null);
    const [previewOf, setPreviewOf] = useState(''); // what the preview on screen was made from
    const [busy, setBusy] = useState(false);
    const importing = useRef(false);
    const [result, setResult] = useState('');
    const [over, setOver] = useState(false);
    const [packs, setPacks] = useState<PackInfo[]>([]);
    const packsRef = useRef<HTMLElement>(null);
    const token = useRef(0);

    const several = languages.length > 1;
    const chosen = several ? (language || scope || languages[0]?.code) : (scope ?? languages[0]?.code ?? null);

    const request = JSON.stringify([text, format, chosen, filename]);
    const stale = previewOf !== request;

    // the preview follows what is pasted, a moment after the last keystroke
    useEffect(() => {
        const mine = ++token.current; // before anything: an answer on its way must not bring back a cleared preview
        if (!text.trim()) {
            setPreview(null);
            setPreviewOf('');
            return;
        }
        const timer = setTimeout(async () => {
            setResult('');
            try {
                const found = await api.post<Omit<ImportPreview, 'rows'> & {rows: Row[]}>('/api/import/preview', {filename, text, format: format || null, language: chosen});
                if (mine !== token.current) return;
                setPreview(found);
                setPreviewOf(JSON.stringify([text, format, chosen, filename]));
            } catch (error) {
                if (mine !== token.current) return;
                setPreview(null);
                setResult((error as Error).message);
            }
        }, 300);
        return () => clearTimeout(timer);
    }, [text, filename, format, chosen]);

    const loadPacks = async () => setPacks(await api.get<PackInfo[]>('/api/packs').catch(() => []));
    useEffect(() => {
        void loadPacks();
    }, []);
    useEffect(() => {
        if (params.has('packs') && packs.length) packsRef.current?.scrollIntoView({behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'center'});
    }, [params, packs.length]);

    const load = async (file: File | undefined) => {
        if (!file) return;
        setFilename(file.name);
        setText(decodeText(await file.arrayBuffer()));
    };

    const rowsToImport = preview?.rows.filter((row) => !row.duplicate).map(({front, back, language, tags}) => ({front, back, language: language ?? null, tags: tags ?? null})) ?? [];
    const studied = languageName(chosen);

    const commit = async () => {
        if (importing.current || stale) return;
        importing.current = true;
        setBusy(true);
        try {
            const outcome = await api.post<{created: number; duplicates: number}>('/api/import/commit', {rows: rowsToImport, language: chosen});
            setResult(t('import.done', outcome.created, outcome.duplicates));
            toast(t('import.doneToast', outcome.created));
            setText('');
            setFilename(null);
            setPreview(null);
            void refresh();
        } catch (error) {
            setResult((error as Error).message);
        } finally {
            importing.current = false;
            setBusy(false);
        }
    };

    const setPackVisible = async (pack: PackInfo, visible: boolean) => {
        try {
            await api.put(`/api/packs/${pack.id}/visibility`, {visible});
            toast(t(visible ? 'packs.shownToast' : 'packs.hiddenToast'));
            await loadPacks();
            void refresh();
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const installPack = async (pack: PackInfo) => {
        try {
            const outcome = await api.post<{created: number}>(`/api/packs/${pack.id}/install`);
            toast(t('packs.added', outcome.created));
            await loadPacks();
            void refresh();
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const drop = (event: DragEvent) => {
        event.preventDefault();
        setOver(false);
        void load(event.dataTransfer.files[0]);
    };

    return (
        <main className="page wide" id="main" tabIndex={-1}>
            <div className="page-head rise">
                <div className="head-lead">
                    <Pet kind="mailbox" />
                    <div>
                        <p className="eyebrow">{t('import.eyebrow')}</p>
                        <h1>{t('import.title')}</h1>
                        <p className="muted" style={{marginTop: '.4rem'}}>{t('import.intro')}</p>
                    </div>
                </div>
            </div>

            <label id="drop" className={`drop rise${over ? ' over' : ''}`} style={rise(1)}
                   onDragEnter={(event) => { event.preventDefault(); setOver(true); }} onDragOver={(event) => { event.preventDefault(); setOver(true); }}
                   onDragLeave={() => setOver(false)} onDrop={drop}>
                <Icon name="upload" />
                <strong>{t('import.drop')}</strong>
                <span className="small">{t('import.dropTypes')}</span>
                <input id="file" type="file" accept=".csv,.tsv,.md,.markdown,.txt" aria-label={t('import.file')} onChange={(event) => {
                    void load(event.target.files?.[0]);
                    event.target.value = ''; // so that choosing the same file again is noticed
                }} />
            </label>

            <textarea id="text" className="paste rise" style={rise(2)} rows={7} spellCheck={false} aria-label={t('import.paste')}
                      placeholder={t('import.placeholder')} value={text} onChange={(event) => { setFilename(null); setText(event.target.value); }} />

            <div className="import-controls rise" style={rise(3)}>
                <label className="muted small"><span>{t('import.format')}</span>
                    <select id="format" style={{marginLeft: '.4rem'}} value={format} onChange={(event) => setFormat(event.target.value)}>
                        <option value="">{t('import.formatDetect')}</option>
                        <option value="CSV">CSV</option>
                        <option value="MARKDOWN">Markdown</option>
                        <option value="TEXT">{t('import.formatText')}</option>
                    </select>
                </label>
                <label className="muted small" id="language-wrap" hidden={!several}><span>{t('import.intoLanguage')}</span>
                    <select id="language" style={{marginLeft: '.4rem'}} value={chosen ?? ''} onChange={(event) => setLanguage(event.target.value)}>
                        {languages.map((l) => <option key={l.code} value={l.code}>{languageName(l.code)}</option>)}
                    </select>
                </label>
            </div>

            <section id="preview" className="card" style={{marginTop: '1.2rem'}} hidden={!preview}>
                {preview && (
                    <>
                        <p id="summary" role="status" style={{marginBottom: '.8rem', fontWeight: 600}}>{t('import.summary', preview.newCount, preview.duplicateCount, preview.format)}</p>
                        <div style={{overflowX: 'auto'}}>
                            <table className="preview-table">
                                <thead>
                                    <tr id="preview-head">
                                        {sides.map((side, index) => (
                                            <th scope="col" key={side}>
                                                {side === 'front' ? studied : languageName(base)}{' '}
                                                {index === 0 && (
                                                    <button type="button" className="icon-btn" aria-label={t('entries.swap')} title={swapped ? t('entries.swapTitleBack', studied) : t('entries.swapTitle', studied)} onClick={toggle}>
                                                        <Icon name="swap" />
                                                    </button>
                                                )}
                                            </th>
                                        ))}
                                        <th scope="col">{t('import.type')}</th>
                                        <th scope="col"><span className="sr-only">{t('import.exists')}</span></th>
                                    </tr>
                                </thead>
                                <tbody id="preview-rows">
                                    {preview.rows.map((row, index) => (
                                        <tr key={index} className={row.duplicate ? 'dim' : ''}>
                                            {sides.map((side) => <td key={side}>{row[side]}</td>)}
                                            <td>{t(row.type === 'NOTE' ? 'type.note' : 'type.card')}</td>
                                            <td>{row.duplicate ? t('import.exists') : ''}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                        <ul id="skipped" className="muted small">
                            {preview.skipped.map((note) => {
                                const [kind, number] = note.split(':'); // "row:3" or "line:5": the wording is up to the interface language
                                return <li key={note}>{t('import.skipped', t(`import.note.${kind}`, number))}</li>;
                            })}
                        </ul>
                        <div style={{marginTop: '1rem'}}>
                            <button id="commit" type="button" className="btn btn-primary btn-xl" disabled={rowsToImport.length === 0 || stale || busy} onClick={() => void commit()}>
                                {rowsToImport.length ? t('import.commitN', rowsToImport.length) : t('import.nothing')}
                            </button>
                        </div>
                    </>
                )}
            </section>
            <p id="result" className="muted" role="status" style={{marginTop: '1rem'}}>{result}</p>

            {/* Optional starter material: never the main way to fill the app */}
            <section id="packs" ref={packsRef} className="card rise" style={{...rise(4), marginTop: '2rem'}} aria-labelledby="packs-title" hidden={packs.length === 0}>
                <h2 id="packs-title">{t('packs.title')}</h2>
                <p className="muted small" style={{margin: '.4rem 0 1rem'}}>{t('packs.text')}</p>
                <PackLibrary packs={packs} onAdd={(pack) => void installPack(pack)} onVisible={(pack, visible) => void setPackVisible(pack, visible)}/>
            </section>
        </main>
    );
}
