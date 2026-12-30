import {useEffect, useRef, useState, type FormEvent} from 'react';
import {useNavigate} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {Pet} from '../fun/Pet';
import {LanguageOptions, LanguageRows, type LanguageRow} from '../components/languages';
import {rise, usePageMeta} from '../components/ui';
import {useApp} from '../context/AppContext';
import {api} from '../lib/api';
import type {Facets, Profile} from '../lib/types';

/** Languages offered first when adding another one to study. */
const POPULAR = ['en', 'es', 'fr', 'de', 'it', 'pt', 'ja', 'zh', 'ru', 'ar', 'ko', 'nl', 'sv', 'pl', 'tr'];

/**
 * First-run steps: which language you speak and which you study, with your level in each.
 * Deliberately short: after this the app asks for one thing, your own notes.
 */
export function Welcome() {
    usePageMeta('welcome');
    const {t, refresh} = useApp();
    const navigate = useNavigate();
    const [catalog, setCatalog] = useState<string[]>([]);
    const [profile, setProfile] = useState<Profile | null>(null);
    const [base, setBase] = useState('');
    const [rows, setRows] = useState<LanguageRow[]>([]);
    const [error, setError] = useState('');
    const [loadError, setLoadError] = useState('');
    const [saving, setSaving] = useState(false);
    const busy = useRef(false); // state alone is too late for a double click

    const load = async () => {
        setLoadError('');
        try {
            const [codes, current] = await Promise.all([api.get<string[]>('/api/languages/catalog'), api.get<Profile>('/api/profile')]);
            const browser = (navigator.language || 'en').slice(0, 2).toLowerCase();
            setCatalog(codes);
            setProfile(current);
            setBase(current.onboarded ? current.baseLanguage : codes.includes(browser) ? browser : current.baseLanguage);
            const existing = current.languages.map((l) => ({code: l.code, level: l.level, entries: l.entries, fixed: l.fixed}));
            const spoken = current.onboarded ? current.baseLanguage : codes.includes(browser) ? browser : current.baseLanguage;
            setRows(existing.length ? existing : [{code: suggest(codes, [], spoken), level: null}]);
        } catch (failure) {
            setLoadError((failure as Error).message);
        }
    };
    useEffect(() => {
        void load();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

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

    // nobody studies the language they speak: a row that would become it moves on to another one
    const chooseBase = (code: string) => {
        setBase(code);
        setRows((current) => current.map((r) => (r.code === code && !(r.fixed ?? r.entries)
            ? {...r, code: suggest(catalog, current.map((other) => other.code), code)} : r)));
    };

    const addLanguage = () => {
        setRows((current) => [...current, {code: suggest(catalog, current.map((r) => r.code), base), level: null, entries: 0}]);
        requestAnimationFrame(() => document.querySelector<HTMLSelectElement>('#study .lang-row:last-child select')?.focus());
    };

    const submit = async (event: FormEvent) => {
        event.preventDefault();
        setError('');
        if (rows.length === 0) {
            setError(t('welcome.needLanguage'));
            return;
        }
        if (rows.some((r) => r.code === base)) {
            setError(t('welcome.sameLanguage'));
            return;
        }
        if (busy.current) return;
        busy.current = true;
        setSaving(true);
        try {
            await api.put('/api/profile', {baseLanguage: base, onboarded: true});
            for (const language of profile.languages.filter((l) => !rows.some((r) => r.code === l.code))) {
                await api.del(`/api/languages/${language.code}`).catch(() => null); // languages with entries simply stay
            }
            for (const row of rows) await api.post('/api/languages', {code: row.code, level: row.level});
            const facets = await api.get<Facets>('/api/entries/facets');
            await refresh();
            navigate(facets.all === 0 ? '/entries' : '/', {viewTransition: true});
        } catch (failure) {
            setError(t('welcome.saveError', (failure as Error).message));
        } finally {
            busy.current = false;
            setSaving(false);
        }
    };

    return (
        <main className="page" id="main" tabIndex={-1}>
            <div className="page-head rise">
                <div className="head-lead">
                    <Pet kind="globe" className="welcome-pet" />
                    <div>
                        <p className="eyebrow">{t('welcome.eyebrow')}</p>
                        <h1>{t('welcome.title')}</h1>
                        <p className="muted" style={{marginTop: '.5rem'}}>{t('welcome.intro')}</p>
                    </div>
                </div>
            </div>

            <form id="welcome" className="stack" noValidate onSubmit={submit}>
                <section className="card rise" style={rise(1)} aria-labelledby="step1">
                    <h2 id="step1">{t('welcome.step1')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('welcome.step1Text')}</p>
                    <label className="field"><span>{t('welcome.baseLabel')}</span>
                        <select id="base" name="base" value={base} onChange={(event) => chooseBase(event.target.value)}>
                            <LanguageOptions codes={catalog} selected={base} />
                        </select>
                    </label>
                    <p id="no-bundle" className="hint" hidden={profile.supportedUi.includes(base)}>{t('welcome.noBundle')}</p>
                </section>

                <section className="card rise" style={rise(2)} aria-labelledby="step2">
                    <h2 id="step2">{t('welcome.step2')}</h2>
                    <p className="muted small" style={{margin: '.3rem 0 .8rem'}}>{t('welcome.step2Text')}</p>
                    <div id="study" className="stack">
                        <LanguageRows rows={rows} catalog={catalog.filter((code) => code !== base)}
                                      onLevel={(code, level) => setRows((current) => current.map((r) => (r.code === code ? {...r, level} : r)))}
                                      onRemove={(code) => setRows((current) => current.filter((r) => r.code !== code))}
                                      onChangeLanguage={(from, to) => setRows((current) => current.map((r) => (r.code === from ? {...r, code: to} : r)))} />
                    </div>
                    <button id="add-language" type="button" className="btn" style={{marginTop: '.8rem'}} onClick={addLanguage}>
                        <Icon name="sparkle" /> <span>{t('welcome.addLanguage')}</span>
                    </button>
                </section>

                <p id="welcome-error" className="error" role="alert" hidden={!error}>{error}</p>
                <button id="finish" data-magnetic type="submit" disabled={saving} className="btn btn-primary btn-xl rise" style={rise(3)}><span>{t('welcome.finish')}</span> <Icon name="play" /></button>
            </form>
        </main>
    );
}

function suggest(catalog: string[], used: string[], also: string): string {
    const taken = new Set([...used, also]);
    return POPULAR.find((code) => catalog.includes(code) && !taken.has(code)) ?? catalog.find((code) => !taken.has(code)) ?? 'en';
}
