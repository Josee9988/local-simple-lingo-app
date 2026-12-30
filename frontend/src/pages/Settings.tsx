import {useEffect, useRef, useState} from 'react';
import {Pet} from '../fun/Pet';
import {Link, useNavigate} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {LanguageOptions, LanguageRows} from '../components/languages';
import {rise, usePageMeta} from '../components/ui';
import {useApp} from '../context/AppContext';
import {useConfirm} from '../context/Dialogs';
import {useInstall} from '../context/Install';
import {useToast} from '../context/Toasts';
import {api} from '../lib/api';
import {setSuggestionsOn, useSuggestions} from '../lib/suggest';
import {LEVELS} from '../lib/tips';
import {About, Appearance, Backups, StudyGoal} from './settings-extras';
import type {Level, Profile} from '../lib/types';

/** A language written in itself ("Deutsch", "Português"): anyone can find theirs, whatever language the app is showing. */
const autonym = (code: string) => {
    const name = new Intl.DisplayNames([code], {type: 'language'}).of(code) ?? code;
    return name.charAt(0).toLocaleUpperCase(code) + name.slice(1);
};

/** The next CEFR level up (A1 when none is set yet), or null at the top. */
const nextLevel = (level: Level | null): Level | null => (level === null ? LEVELS[0] : LEVELS[LEVELS.indexOf(level) + 1] ?? null);

/** The level just below (null at A1, or when no level is set). */
const previousLevel = (level: Level | null): Level | null => (level === null ? null : LEVELS[LEVELS.indexOf(level) - 1] ?? null);

const POPULAR = ['en', 'es', 'fr', 'de', 'it', 'pt', 'ja', 'zh', 'ru', 'ar', 'ko', 'nl', 'sv', 'pl', 'tr'];

/** Your language, the languages you study and your level in each, installing the app, your data and starting over. */
export function Settings() {
    usePageMeta('settings');
    const {t, languageName, refresh, supported, locale} = useApp();
    const toast = useToast();
    const confirm = useConfirm();
    const navigate = useNavigate();
    const {canInstall, installed, install} = useInstall();
    const suggestions = useSuggestions();
    const [catalog, setCatalog] = useState<string[]>([]);
    const [profile, setProfile] = useState<Profile | null>(null);
    const [erasing, setErasing] = useState(false);
    const [loadError, setLoadError] = useState('');
    const scrolled = useRef(false);
    const [other, setOther] = useState<{removable: number; kept: number} | null>(null);

    const loadOther = async () => setOther(await api.get<{removable: number; kept: number}>('/api/packs/other-levels').catch(() => null));

    const reload = async () => {
        setProfile(await refresh());
    };
    const load = async () => {
        setLoadError('');
        try {
            const [codes] = await Promise.all([api.get<string[]>('/api/languages/catalog'), reload()]);
            setCatalog(codes);
        } catch (error) {
            setLoadError((error as Error).message);
        }
    };
    useEffect(() => {
        void load();
        void loadOther();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    useEffect(() => {
        // once per visit: saving something must not drag the page back there
        if (!profile || scrolled.current || window.location.hash !== '#starter') return;
        scrolled.current = true;
        const calm = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
        document.getElementById('starter')?.scrollIntoView({behavior: calm ? 'auto' : 'smooth', block: 'start'});
    }, [profile]);

    if (!profile) {
        return (
            <main className="page" id="main" tabIndex={-1} aria-busy={!loadError}>
                {loadError && (
                    <div className="card">
                        <p className="error" role="alert">{t('profile.loadError', loadError)}</p>
                        <button type="button" className="btn" onClick={() => void load()}><span>{t('common.retry')}</span></button>
                    </div>
                )}
            </main>
        );
    }

    const changeBase = async (code: string) => {
        try {
            await api.put('/api/profile', {baseLanguage: code});
            await reload(); // the interface switches language on the spot
            toast(t('toast.saved'));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const addLanguage = async () => {
        const used = new Set([...profile.languages.map((l) => l.code), profile.baseLanguage]);
        const code = POPULAR.find((c) => catalog.includes(c) && !used.has(c)) ?? catalog.find((c) => !used.has(c));
        try {
            await api.post('/api/languages', {code, level: null});
            await reload();
            toast(t('settings.added'));
            requestAnimationFrame(() => document.querySelector<HTMLSelectElement>('#study .lang-row:last-child select')?.focus());
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const setStarter = async (on: boolean) => {
        try {
            await api.put('/api/profile', {starterMaterial: on});
            await reload();
            void loadOther();
            toast(t(on ? 'settings.starter.on' : 'settings.starter.off'));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const changeLevel = async (code: string, level: Level, done: 'settings.levelUp.done' | 'settings.levelDown.done') => {
        try {
            await api.patch(`/api/languages/${code}`, {level});
            await reload();
            void loadOther();
            toast(t(done, languageName(code), level));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const cleanOtherLevels = async () => {
        if (!other) return;
        const ok = await confirm({title: t('settings.clean.confirmTitle'), message: t('settings.clean.confirmText', other.removable, other.kept), confirm: t('common.remove'), danger: true});
        if (!ok) return;
        try {
            const result = await api.del<{removed: number}>('/api/packs/other-levels');
            toast(t('settings.clean.done', result?.removed ?? 0));
            await reload();
            await loadOther();
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    const status = installed ? t('install.installed') : canInstall ? t('install.ready') : t('install.manual');

    return (
        <main className="page" id="main" tabIndex={-1}>
            <div className="page-head rise">
                <div className="head-lead">
                    <Pet kind="gear" />
                    <div>
                        <p className="eyebrow">{t('settings.eyebrow')}</p>
                        <h1>{t('settings.title')}</h1>
                    </div>
                </div>
            </div>

            <div className="stack">
                <section className="card rise" style={rise(1)} aria-labelledby="base-title">
                    <h2 id="base-title">{t('settings.base')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.baseText')}</p>
                    <label className="field"><span className="sr-only">{t('settings.base')}</span>
                        <select id="base" value={profile.baseLanguage} onChange={(event) => void changeBase(event.target.value)}>
                            <LanguageOptions codes={catalog} selected={profile.baseLanguage} />
                        </select>
                    </label>
                    <p id="no-bundle" className="hint" hidden={profile.supportedUi.includes(profile.baseLanguage)}>{t('welcome.noBundle')}</p>
                </section>

                <section className="card rise" style={rise(2)} aria-labelledby="langs-title">
                    <h2 id="langs-title">{t('settings.languages')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.languagesText')}</p>
                    <div id="study" className="stack">
                        <LanguageRows rows={profile.languages} catalog={catalog}
                            onLevel={async (code: string, level: Level | null) => {
                                try {
                                    await api.patch(`/api/languages/${code}`, {level});
                                    await reload();
                                    toast(t('settings.levelSaved'));
                                } catch (error) {
                                    toast((error as Error).message, {kind: 'error'});
                                }
                            }}
                            onRemove={async (code) => {
                                const ok = await confirm({title: t('settings.removeConfirmTitle'), message: t('settings.removeConfirmText', languageName(code)), confirm: t('common.remove'), danger: true});
                                if (!ok) return;
                                try {
                                    await api.del(`/api/languages/${code}`);
                                    toast(t('settings.removed'));
                                    await reload();
                                } catch (error) {
                                    toast((error as Error).message, {kind: 'error'});
                                }
                            }}
                            onChangeLanguage={async (from, to) => {
                                const level = profile.languages.find((l) => l.code === from)?.level ?? null;
                                try {
                                    // add first: if anything fails, the old language is still there
                                    await api.post('/api/languages', {code: to, level});
                                    await api.del(`/api/languages/${from}`);
                                } catch (error) {
                                    toast((error as Error).message, {kind: 'error'});
                                } finally {
                                    await reload();
                                }
                            }} />
                    </div>
                    <button id="add-language" type="button" className="btn" style={{marginTop: '.8rem'}} onClick={() => void addLanguage()}>
                        <Icon name="sparkle" /> <span>{t('welcome.addLanguage')}</span>
                    </button>
                </section>

                <section id="starter" className="card rise" style={rise(2)} aria-labelledby="starter-title">
                    <h2 id="starter-title">{t('settings.starter.title')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.starter.text')}</p>
                    <label className="check"><input id="starter-toggle" type="checkbox" checked={profile.starterMaterial} onChange={(event) => void setStarter(event.target.checked)} /> <span>{t('settings.starter.toggle')}</span></label>
                    <h3 id="clean-title" style={{margin: '1.2rem 0 .3rem'}}>{t('settings.clean.title')}</h3>
                    <p className="muted small" style={{margin: '0 0 .8rem'}}>{t('settings.clean.text')}</p>
                    <button id="clean-starter" type="button" className="btn" disabled={!other || other.removable === 0} onClick={() => void cleanOtherLevels()}>
                        <Icon name="trash" /> <span>{other && other.removable > 0 ? t('settings.clean.button', other.removable) : t('settings.clean.none')}</span>
                    </button>
                    <h3 id="levelup-title" style={{margin: '1.2rem 0 .3rem'}}>{t('settings.levelUp.title')}</h3>
                    <p className="muted small" style={{margin: '0 0 .8rem'}}>{t('settings.levelUp.text')}</p>
                    <ul id="level-up" className="level-list">
                        {profile.languages.map((language) => {
                            const next = nextLevel(language.level);
                            const previous = previousLevel(language.level);
                            return (
                                <li key={language.code} className="level-row" data-language={language.code}>
                                    <span><strong>{languageName(language.code)}</strong> · {language.level ? t(`level.${language.level}`) : t('welcome.levelUnknown')}</span>
                                    <span className="level-actions">
                                        {previous && <button type="button" className="btn level-down" onClick={() => void changeLevel(language.code, previous, 'settings.levelDown.done')}><span>{t('settings.levelDown.button', previous)}</span></button>}
                                        {next
                                            ? <button type="button" className="btn level-up" onClick={() => void changeLevel(language.code, next, 'settings.levelUp.done')}><Icon name="zap" /> <span>{t('settings.levelUp.button', next)}</span></button>
                                            : <span className="muted small">{t('settings.levelUp.top')}</span>}
                                    </span>
                                </li>
                            );
                        })}
                    </ul>
                </section>

                <StudyGoal profile={profile} onSaved={reload} />

                <section className="card rise" style={rise(3)} aria-labelledby="suggest-title">
                    <h2 id="suggest-title">{t('settings.suggest.title')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.suggest.text')}</p>
                    <label className="check"><input id="suggest" type="checkbox" checked={suggestions} onChange={(event) => setSuggestionsOn(event.target.checked)} /> <span>{t('settings.suggest.toggle')}</span></label>
                    <p className="muted small" style={{marginTop: '.7rem'}}>{t('settings.suggest.credit')} <a href="https://freedict.org" target="_blank" rel="noreferrer">FreeDict</a></p>
                </section>

                <section className="card rise" style={rise(3)} aria-labelledby="install-title">
                    <h2 id="install-title">{t('install.title')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('install.text')}</p>
                    {canInstall && <button type="button" className="btn btn-primary" data-install onClick={() => void install()}><Icon name="download" /> <span>{t('install.button')}</span></button>}
                    <p className="muted small" data-install-status role="status" style={{marginTop: '.6rem'}}>{status}</p>
                </section>

                <Appearance />

                <Backups />

                <section className="card rise" style={rise(4)} aria-labelledby="data-title">
                    <h2 id="data-title">{t('settings.data')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.dataText')}</p>
                    <a className="btn" href="/api/export.csv" download><Icon name="download" /> <span>{t('settings.export')}</span></a>
                </section>

                <section className="card rise" style={rise(5)} aria-labelledby="ui-title">
                    <h2 id="ui-title">{t('settings.interface')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('settings.interfaceText')}</p>
                    <p id="supported" className="chips">
                        {[...supported].sort((a, b) => autonym(a).localeCompare(autonym(b), locale)).map((code) => (
                            <span key={code} lang={code} className={`chip${code === locale ? ' good' : ''}`} aria-current={code === locale ? 'true' : undefined}>{autonym(code)}</span>
                        ))}
                    </p>
                    <p style={{marginTop: '1rem'}}><Link to="/welcome" viewTransition>{t('settings.welcomeAgain')}</Link></p>
                    <p style={{marginTop: '.6rem'}}><Link id="see-landing" className="btn" to="/landing" viewTransition><Icon name="sparkle" /> <span>{t('settings.landing')}</span></Link></p>
                </section>

                <About />

                <section className="card danger-zone rise" style={rise(6)} aria-labelledby="reset-title">
                    <h2 id="reset-title">{t('reset.title')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('reset.text')}</p>
                    <button id="reset" type="button" className="btn btn-danger" onClick={() => setErasing(true)}><Icon name="trash" /> <span>{t('reset.button')}</span></button>
                </section>
            </div>

            {erasing && <EraseDialog entries={profile.languages.reduce((sum, l) => sum + l.entries, 0)} onClose={() => setErasing(false)} onErased={async () => {
                for (const key of Object.keys(localStorage)) {
                    if (key.startsWith('simplelingo.') && !['simplelingo.theme', 'simplelingo.accent', 'simplelingo.font'].includes(key)) localStorage.removeItem(key);
                }
                await refresh();
                toast(t('reset.done'));
                navigate('/', {viewTransition: true}); // nothing left: the landing
            }} />}
        </main>
    );
}

/** Deleting everything asks for a word to be typed: a slip of the finger cannot do it. */
function EraseDialog({entries, onClose, onErased}: {entries: number; onClose: () => void; onErased: () => Promise<void>}) {
    const {t, tn} = useApp();
    const toast = useToast();
    const dialog = useRef<HTMLDialogElement>(null);
    const input = useRef<HTMLInputElement>(null);
    const [typed, setTyped] = useState('');
    const word = t('reset.word');

    useEffect(() => {
        dialog.current?.showModal();
        input.current?.focus();
    }, []);

    return (
        <dialog ref={dialog} aria-labelledby="erase-title" onClose={async () => {
            const confirmed = dialog.current?.returnValue === 'ok';
            onClose();
            if (!confirmed) return;
            try {
                await api.del('/api/data?confirm=true');
                await onErased();
            } catch (error) {
                toast(t('reset.error', (error as Error).message), {kind: 'error'});
            }
        }}>
            <form method="dialog" className="dialog-body">
                <h2 id="erase-title">{t('reset.dialogTitle')}</h2>
                <p>{entries > 0 ? tn('reset.dialogCount', entries) : t('reset.dialogNothing')}</p>
                <p className="muted small">{t('reset.dialogExport')} <a href="/api/export.csv" download>{t('settings.export')}</a></p>
                <label className="erase-confirm" htmlFor="erase-word">{t('reset.typeWord', word)}
                    <input ref={input} id="erase-word" type="text" autoComplete="off" autoCapitalize="characters" spellCheck={false} value={typed}
                           onChange={(event) => setTyped(event.target.value)} />
                </label>
                <div className="dialog-actions">
                    <button className="btn btn-ghost" type="button" onClick={() => dialog.current?.close('cancel')}>{t('common.cancel')}</button>
                    <button className="btn btn-danger" type="submit" value="ok" disabled={typed.trim().toLowerCase() !== word.toLowerCase()}>{t('reset.confirm')}</button>
                </div>
            </form>
        </dialog>
    );
}
