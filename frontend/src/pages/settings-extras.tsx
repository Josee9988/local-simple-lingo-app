import {useEffect, useRef, useState, useSyncExternalStore, type KeyboardEvent} from 'react';
import {useNavigate} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {useApp} from '../context/AppContext';
import {useConfirm} from '../context/Dialogs';
import {useToast} from '../context/Toasts';
import {api} from '../lib/api';
import {setAutoSpeak, useAutoSpeak} from '../lib/speech';
import {copyText} from './Landing';
import {ACCENTS, FONTS, currentAccent, currentFont, setAccent, setFont, subscribeAppearance, type Accent, type Font} from '../lib/theme';
import {HOME} from '../lib/showcase';
import {restartTour} from '../lib/tour';
import {ISSUES, RELEASES, REPO, SPONSORS} from '../lib/links';
import type {About as AboutInfo, Backup, Profile} from '../lib/types';

export const GOALS = [5, 10, 15, 20, 30, 50, 100];
export const RETENTIONS = [0.8, 0.85, 0.9, 0.95];

/** The values of a list, plus the current one when it is not in it (set through the API, for example). */
const withCurrent = (values: number[], current: number) => (values.includes(current) ? values : [...values, current].sort((a, b) => a - b));

/** How many reviews a day you aim for, and how sure you want to be of remembering a card when it comes back. */
export function StudyGoal({profile, onSaved}: {profile: Profile; onSaved: () => Promise<void>}) {
    const {t} = useApp();
    const toast = useToast();
    const save = async (patch: {dailyGoal?: number; desiredRetention?: number}) => {
        try {
            await api.put('/api/profile', patch);
            await onSaved();
            toast(t('toast.saved'));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };
    return (
        <section className="card rise" aria-labelledby="goal-title">
            <h2 id="goal-title">{t('settings.goal.title')}</h2>
            <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.goal.text')}</p>
            <div className="row-fields">
                <label className="field"><span>{t('settings.goal.daily')}</span>
                    <select id="daily-goal" value={profile.dailyGoal} onChange={(event) => void save({dailyGoal: Number(event.target.value)})}>
                        {withCurrent(GOALS, profile.dailyGoal).map((n) => <option key={n} value={n}>{t('settings.goal.reviews', n)}</option>)}
                    </select>
                </label>
                <label className="field"><span>{t('settings.retention.label')}</span>
                    <select id="retention" value={profile.desiredRetention} onChange={(event) => void save({desiredRetention: Number(event.target.value)})}>
                        {withCurrent(RETENTIONS, profile.desiredRetention).map((r) => <option key={r} value={r}>{`${Math.round(r * 100)} %`}</option>)}
                    </select>
                </label>
            </div>
            <p className="muted small" style={{marginTop: '.7rem'}}>{t('settings.retention.text')}</p>
        </section>
    );
}

const appearance = () => `${currentAccent()}|${currentFont()}`;

/** The accent colour, the reading font, reading aloud and the guided tour: things that are about you and this browser only. */
export function Appearance() {
    const {t} = useApp();
    const navigate = useNavigate();
    const [accent, font] = useSyncExternalStore(subscribeAppearance, appearance).split('|') as [Accent, Font];
    const speakAloud = useAutoSpeak();
    const hasVoices = typeof speechSynthesis !== 'undefined';
    const arrows = (event: KeyboardEvent<HTMLDivElement>) => {
        const step = {ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1}[event.key];
        if (!step) return;
        event.preventDefault();
        const next = ACCENTS[(ACCENTS.indexOf(accent) + step + ACCENTS.length) % ACCENTS.length];
        setAccent(next);
        event.currentTarget.querySelector<HTMLButtonElement>(`[data-accent-choice="${next}"]`)?.focus();
    };
    return (
        <section className="card rise" aria-labelledby="look-title">
            <h2 id="look-title">{t('settings.look.title')}</h2>
            <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.look.text')}</p>
            <div role="radiogroup" aria-label={t('settings.accent')} className="swatches" id="accents" onKeyDown={arrows}>
                {ACCENTS.map((name) => (
                    <button key={name} type="button" role="radio" aria-checked={accent === name} tabIndex={accent === name ? 0 : -1} data-accent-choice={name} className={`swatch${accent === name ? ' on' : ''}`}
                            aria-label={t(`settings.accent.${name}`)} title={t(`settings.accent.${name}`)} onClick={() => setAccent(name)}><span /></button>
                ))}
            </div>
            <div style={{display: 'grid', gap: '.6rem', marginTop: '1rem'}}>
                <label className="check"><input id="font-toggle" type="checkbox" checked={font === FONTS[1]} onChange={(event) => setFont(event.target.checked ? 'readable' : 'system')} /> <span>{t('settings.font')}</span></label>
                <label className="check"><input id="speak-toggle" type="checkbox" checked={speakAloud && hasVoices} disabled={!hasVoices} onChange={(event) => setAutoSpeak(event.target.checked)} /> <span>{t('settings.speak')}</span></label>
            </div>
            <p className="muted small" style={{marginTop: '.5rem'}}>{hasVoices ? t('settings.speak.text') : t('settings.speak.none')}</p>
            <p style={{marginTop: '1rem'}}>
                <button id="restart-tour" type="button" className="btn" onClick={() => { restartTour(); navigate(HOME, {viewTransition: true}); }}><Icon name="sparkle" /> <span>{t('settings.tour')}</span></button>
            </p>
        </section>
    );
}

const size = (bytes: number, locale: string) => (bytes < 1024 * 1024
    ? `${new Intl.NumberFormat(locale, {maximumFractionDigits: 0}).format(bytes / 1024)} kB`
    : `${new Intl.NumberFormat(locale, {maximumFractionDigits: 1}).format(bytes / 1024 / 1024)} MB`);

/** Copies of everything: one is made a day on its own; make one now, download it, or bring one back. */
export function Backups() {
    const {t, locale} = useApp();
    const toast = useToast();
    const confirm = useConfirm();
    const file = useRef<HTMLInputElement>(null);
    const [copies, setCopies] = useState<Backup[] | null>(null);
    const [busy, setBusy] = useState(false);

    const [failed, setFailed] = useState(false);

    const load = () => {
        setFailed(false);
        return api.get<Backup[]>('/api/backups').then(setCopies).catch(() => setFailed(true));
    };
    useEffect(() => {
        void load();
    }, []);

    const fail = (error: unknown) => toast((error as Error).message, {kind: 'error'});

    const create = async () => {
        setBusy(true);
        try {
            await api.post('/api/backups');
            await load();
            toast(t('backup.created'));
        } catch (error) {
            fail(error);
        } finally {
            setBusy(false);
        }
    };

    const remove = async (name: string) => {
        if (!(await confirm({title: t('backup.deleteTitle'), message: t('backup.deleteText'), confirm: t('common.remove'), danger: true}))) return;
        try {
            await api.del(`/api/backups/${name}`);
            await load();
        } catch (error) {
            fail(error);
        }
    };

    const restored = (result: {entries: number; reviews: number} | null) => {
        toast(t('backup.restored', result?.entries ?? 0, result?.reviews ?? 0));
        setTimeout(() => location.assign('/'), 900); // everything on screen belongs to the old library
    };

    const ask = () => confirm({title: t('backup.restoreTitle'), message: t('backup.restoreText'), confirm: t('backup.restore'), danger: true});

    const restore = async (name: string) => {
        if (!(await ask())) return;
        try {
            restored(await api.post<{entries: number; reviews: number}>(`/api/backups/${name}/restore?confirm=true`));
        } catch (error) {
            fail(error);
        }
    };

    const upload = async (chosen: File | undefined) => {
        if (file.current) file.current.value = '';
        if (!chosen || !(await ask())) return;
        const form = new FormData();
        form.append('file', chosen);
        try {
            restored(await api.upload<{entries: number; reviews: number}>('/api/backups/restore?confirm=true', form));
        } catch (error) {
            fail(error);
        }
    };

    return (
        <section className="card rise" aria-labelledby="backup-title">
            <h2 id="backup-title">{t('backup.title')}</h2>
            <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('backup.text')}</p>
            <div className="chips" style={{marginBottom: '.8rem'}}>
                <button id="backup-now" type="button" className="btn btn-primary" disabled={busy} onClick={() => void create()}><Icon name="shield" /> <span>{t('backup.now')}</span></button>
                <a id="backup-live" className="btn" href="/api/backups/live" download><Icon name="download" /> <span>{t('backup.download')}</span></a>
                <button id="backup-upload" type="button" className="btn" onClick={() => file.current?.click()}><Icon name="upload" /> <span>{t('backup.fromFile')}</span></button>
                <input ref={file} type="file" accept=".gz,.json,application/gzip,application/json" hidden onChange={(event) => void upload(event.target.files?.[0])} />
            </div>
            {failed && (
                <div className="chips" style={{marginBottom: '.8rem'}}>
                    <p className="error small" role="alert">{t('backup.loadError')}</p>
                    <button type="button" className="btn" onClick={() => void load()}><span>{t('common.retry')}</span></button>
                </div>
            )}
            {!failed && copies && copies.length === 0 && <p className="muted small" id="backup-none">{t('backup.none')}</p>}
            <ul id="backup-list" className="backup-list">
                {(copies ?? []).map((copy) => (
                    <li key={copy.name}>
                        <span><strong>{new Date(copy.createdAt).toLocaleString(locale, {dateStyle: 'medium', timeStyle: 'short'})}</strong> <span className="muted small">{size(copy.bytes, locale)}</span></span>
                        <span className="level-actions">
                            <a className="btn" href={`/api/backups/${copy.name}`} download><Icon name="download" /> <span>{t('backup.get')}</span></a>
                            <button type="button" className="btn" onClick={() => void restore(copy.name)}><Icon name="reset" /> <span>{t('backup.restore')}</span></button>
                            <button type="button" className="icon-btn" aria-label={t('backup.delete')} title={t('backup.delete')} onClick={() => void remove(copy.name)}><Icon name="trash" /></button>
                        </span>
                    </li>
                ))}
            </ul>
        </section>
    );
}

/** What this installation is: version, when it was built, how it runs and where it keeps things, and where to read more or help. */
export function About() {
    const {t, locale} = useApp();
    const [info, setInfo] = useState<AboutInfo | null>(null);
    const [copied, setCopied] = useState(false);
    useEffect(() => {
        void api.get<AboutInfo>('/api/about').then(setInfo).catch(() => undefined);
    }, []);
    useEffect(() => {
        if (!copied) return;
        const timer = window.setTimeout(() => setCopied(false), 1800);
        return () => clearTimeout(timer);
    }, [copied]);
    if (!info) return null;

    const when = (iso: string | null) => (iso ? new Date(iso).toLocaleString(locale, {dateStyle: 'medium', timeStyle: 'short'}) : t('about.unknown'));
    const rows: [string, string, string][] = [
        ['version', t('about.version'), info.version],
        ['buildDate', t('about.buildDate'), when(info.buildTime)],
        ['buildId', t('about.buildId'), info.buildId],
        ['mode', t('about.mode'), info.mode === 'desktop' ? t('about.mode.desktop') : t('about.mode.server')],
        ['database', t('about.database'), info.database],
        ['java', t('about.java'), info.java],
        ['springBoot', t('about.springBoot'), info.springBoot],
        ['system', t('about.system'), info.os],
        ['started', t('about.started'), when(info.startedAt)],
        ['timezone', t('about.timezone'), info.timezone],
        ...(info.dataDir ? [['dataDir', t('about.dataDir'), info.dataDir] as [string, string, string]] : []),
        ['backupDir', t('about.backupDir'), info.backupDir],
        ['languages', t('about.languages'), String(info.languages)],
    ];
    const report = `${info.name} ${info.version} (${t('about.buildId')} ${info.buildId}${info.commit !== 'unknown' ? `, ${info.commit}` : ''})\n${rows.map(([, label, value]) => `${label}: ${value}`).join('\n')}`;

    return (
        <section className="card rise" id="about" aria-labelledby="about-title">
            <h2 id="about-title">{t('about.title')}</h2>
            <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('about.text')}</p>
            <dl className="about-list">
                {rows.map(([key, label, value]) => (
                    <div key={key} data-about={key}><dt>{label}</dt><dd title={key === 'buildId' && info.commit !== 'unknown' ? info.commit : undefined}>{value}</dd></div>
                ))}
            </dl>
            <div className="chips" style={{marginTop: '1rem'}}>
                <button id="about-copy" type="button" className="btn" onClick={() => void copyText(report).then(setCopied)}>
                    <Icon name={copied ? 'check' : 'list'} /> <span role="status">{copied ? t('about.copied') : t('about.copy')}</span>
                </button>
                <a className="btn" href={REPO} target="_blank" rel="noopener noreferrer"><span>{t('about.repo')}</span></a>
                <a className="btn" href={ISSUES} target="_blank" rel="noopener noreferrer"><span>{t('about.issues')}</span></a>
                <a className="btn" href={RELEASES} target="_blank" rel="noopener noreferrer"><span>{t('about.releases')}</span></a>
                <a className="btn" href="/swagger-ui.html" target="_blank" rel="noopener noreferrer"><span>{t('about.api')}</span></a>
                <a className="btn" id="about-support" href={SPONSORS} target="_blank" rel="noopener noreferrer"><Icon name="sparkle" /> <span>{t('about.support')}</span></a>
            </div>
        </section>
    );
}
