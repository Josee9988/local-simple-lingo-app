import {flushSync} from 'react-dom';
import {createRoot} from 'react-dom/client';
import {AppProvider} from '../src/context/AppContext';
import {ColumnsProvider} from '../src/context/Columns';
import {DialogProvider} from '../src/context/Dialogs';
import {InstallProvider} from '../src/context/Install';
import {ToastProvider} from '../src/context/Toasts';
import '../src/styles/app.css';
import {ShowcaseApp} from './App';
import {guardBackend} from './guard';
import {SUPPORTED, pickLanguage} from './language';

/**
 * The GitHub Pages version: the landing page of SimpleLingo, running without any server. It speaks the visitor's language (the
 * texts are plain files next to the page), and nothing it does can reach a backend.
 */
const base = import.meta.env.BASE_URL;

async function start() {
    guardBackend();
    const locale = pickLanguage(location.search, navigator.languages ?? [navigator.language]);
    const bundle = await fetch(`${base}i18n/${locale}.json`).then((response) => response.json() as Promise<Record<string, string>>).catch(() => ({}));
    document.documentElement.lang = locale;
    const boot = {context: {locale, base: locale, scope: null, onboarded: false, supported: SUPPORTED, flag: '', languages: []}, bundle, initialBatch: null};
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
