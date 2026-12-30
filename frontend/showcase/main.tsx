import {flushSync} from 'react-dom';
import {createRoot} from 'react-dom/client';
import {AppProvider} from '../src/context/AppContext';
import {ColumnsProvider} from '../src/context/Columns';
import {DialogProvider} from '../src/context/Dialogs';
import {InstallProvider} from '../src/context/Install';
import {ToastProvider} from '../src/context/Toasts';
import {assetUrl, setBlockedText} from '../src/lib/showcase';
import {applyAppearance} from '../src/lib/theme';
import '../src/styles/app.css';
import {SECTIONS, ShowcaseApp, loadSections} from './App';
import {guardBackend} from './guard';
import {LANGUAGE_KEY, SUPPORTED, pickLanguage} from './language';
import {LEVEL, gradient, studiedBy} from './learner';
import type {DemoServer} from './server';

/**
 * The version published on the web: the landing and the real pages of SimpleLingo, running without any server. It speaks the
 * visitor's language (the texts are plain files next to the page) and shows an invented learner; nothing it does can reach a backend.
 */
const base = import.meta.env.BASE_URL;

async function texts(locale: string): Promise<Record<string, string>> {
    const bundle = await fetch(`${base}i18n/${locale}.json`).then((response) => response.json() as Promise<Record<string, string>>);
    setBlockedText(bundle['showcase.blocked']);
    return bundle;
}

/** The language asked for in the address (?lang=fr) or chosen in Settings lasts as long as the tab, whatever page is opened next. */
function remember(language: string) {
    try {
        sessionStorage.setItem(LANGUAGE_KEY, language);
    } catch {
        // it just lasts until the page is loaded again
    }
}

function chosenLanguage(): string[] {
    try {
        const saved = sessionStorage.getItem(LANGUAGE_KEY);
        return saved ? [saved] : [];
    } catch {
        return [];
    }
}

async function start() {
    applyAppearance();
    const locale = pickLanguage(location.search, [...chosenLanguage(), ...(navigator.languages ?? [navigator.language])]);
    if (new URLSearchParams(location.search).has('lang')) remember(locale);
    let blocked = '';
    let server: Promise<DemoServer> | null = null;
    const learner = () => (server ??= loadSections().then(({DemoServer}) => new DemoServer({
        base: locale, supported: SUPPORTED, asset: assetUrl,
        texts: async (language) => {
            const bundle = await texts(language);
            blocked = bundle['showcase.blocked'];
            return bundle;
        },
        onBase: remember,
    })).catch((error: unknown) => {
        server = null;
        throw error;
    }));
    guardBackend(async (...request) => (await learner()).handle(...request), () => blocked);

    const bundle = await texts(locale).catch(() => ({} as Record<string, string>));
    blocked = bundle['showcase.blocked'] ?? '';
    document.documentElement.lang = locale;
    // the landing does not need the rest; a section does, and it is better to wait a moment than to draw it twice
    const path = location.pathname.slice(base.length - 1).replace(/(.)\/$/, '$1');
    if (path in SECTIONS) await learner().catch(() => undefined);
    else addEventListener('load', () => setTimeout(() => void loadSections().catch(() => undefined), 2500));

    const languages = studiedBy(locale).map((code) => ({code, level: LEVEL, entries: 0}));
    const boot = {context: {locale, base: locale, scope: null, onboarded: true, supported: SUPPORTED, flag: gradient(locale), languages}, bundle, initialBatch: null};
    flushSync(() => createRoot(document.getElementById('root')!).render(
        <AppProvider boot={boot}>
            <ToastProvider>
                <DialogProvider>
                    <ColumnsProvider>
                        <InstallProvider>
                            <ShowcaseApp basename={base.replace(/\/$/, '')} />
                        </InstallProvider>
                    </ColumnsProvider>
                </DialogProvider>
            </ToastProvider>
        </AppProvider>,
    ));
}

void start();
