import {createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode} from 'react';
import {api, queryString} from '../lib/api';
import {createLanguageNamer, createTranslator, type Translator} from '../lib/translator';
import type {BootData, Level, Profile, StudyLanguage} from '../lib/types';

/**
 * Who the learner is and the language the app speaks. It starts from what the server embedded in the page (so the
 * first paint needs no request) and stays current as the learner changes languages, level or focus: nothing reloads.
 */
interface AppValue extends Translator {
    locale: string;
    base: string;
    scope: string | null;
    onboarded: boolean;
    supported: string[];
    flag: string;
    languages: StudyLanguage[];
    languageName: (code: string | null | undefined) => string;
    levelOf: (code: string) => Level | null;
    /** The language a new entry should go to: the one in focus, else the first studied. */
    defaultLanguage: () => string | null;
    /** Focuses a language (or all of them with null). */
    setScope: (code: string | null) => Promise<void>;
    /** Re-reads the profile (after changing languages, level or base language) and the texts if the language changed. */
    refresh: () => Promise<Profile>;
}

const Context = createContext<AppValue | null>(null);
const COOKIE = 'sl_scope';

export function readBoot(): BootData {
    const read = <T,>(id: string, fallback: T): T => {
        try {
            return JSON.parse(document.getElementById(id)?.textContent ?? '') as T;
        } catch {
            return fallback;
        }
    };
    const context = read<Partial<BootData['context']>>('app-context', {});
    return {
        context: {locale: 'en', base: 'en', scope: null, onboarded: false, supported: ['en'], flag: '', languages: [], ...context},
        bundle: read('i18n-bundle', {}),
        initialBatch: read('initial-batch', null),
    };
}

function writeScopeCookie(code: string | null) {
    document.cookie = code
        ? `${COOKIE}=${encodeURIComponent(code)}; path=/; max-age=31536000; SameSite=Lax`
        : `${COOKIE}=; path=/; max-age=0; SameSite=Lax`;
}

export function AppProvider({boot, children}: {boot: BootData; children: ReactNode}) {
    const [state, setState] = useState(boot.context);
    const [bundle, setBundle] = useState(boot.bundle);
    const stateRef = useRef(state);
    stateRef.current = state;

    // answers can arrive out of order when languages are switched quickly: only the latest request applies
    const flagRequest = useRef(0);
    const bundleRequest = useRef(0);

    const translator = useMemo(() => createTranslator(bundle, state.locale), [bundle, state.locale]);
    const languageName = useMemo(() => createLanguageNamer(state.locale), [state.locale]);

    useEffect(() => {
        document.documentElement.lang = state.locale;
    }, [state.locale]);

    const loadFlag = useCallback(async (scope: string | null) => {
        const request = ++flagRequest.current;
        try {
            const {gradient} = await api.get<{gradient: string}>(`/api/ui/flag${queryString({scope})}`);
            if (request !== flagRequest.current) return;
            setState((current) => ({...current, flag: gradient}));
        } catch {
            // the bar keeps its colours: purely decorative
        }
    }, []);

    const setScope = useCallback(async (code: string | null) => {
        writeScopeCookie(code);
        setState((current) => ({...current, scope: code}));
        await loadFlag(code);
    }, [loadFlag]);

    const refresh = useCallback(async () => {
        const request = ++bundleRequest.current;
        const profile = await api.get<Profile>('/api/profile');
        // a newer refresh is on its way: it will apply what is true now
        if (request !== bundleRequest.current) return profile;
        const current = stateRef.current;
        const scope = current.scope && profile.languages.some((l) => l.code === current.scope) ? current.scope : null;
        if (scope !== current.scope) writeScopeCookie(scope);
        if (profile.uiLanguage !== current.locale) {
            const {locale, messages} = await api.get<{locale: string; messages: Record<string, string>}>('/api/ui/bundle');
            if (request !== bundleRequest.current) return profile;
            setBundle(messages);
            setState((s) => ({...s, locale}));
        }
        setState((s) => ({
            ...s, base: profile.baseLanguage, onboarded: profile.onboarded, supported: profile.supportedUi, languages: profile.languages, scope,
        }));
        await loadFlag(scope);
        return profile;
    }, [loadFlag]);

    const value = useMemo<AppValue>(() => ({
        ...translator,
        ...state,
        languageName,
        levelOf: (code) => state.languages.find((l) => l.code === code)?.level ?? null,
        defaultLanguage: () => state.scope ?? state.languages[0]?.code ?? null,
        setScope,
        refresh,
    }), [translator, state, languageName, setScope, refresh]);

    return <Context.Provider value={value}>{children}</Context.Provider>;
}

export function useApp(): AppValue {
    const value = useContext(Context);
    if (!value) throw new Error('useApp needs an <AppProvider>');
    return value;
}
