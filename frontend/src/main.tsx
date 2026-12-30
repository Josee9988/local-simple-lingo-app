import {flushSync} from 'react-dom';
import {createRoot} from 'react-dom/client';
import {App} from './App';
import {AppProvider, readBoot} from './context/AppContext';
import {ColumnsProvider} from './context/Columns';
import {DialogProvider} from './context/Dialogs';
import {InstallProvider} from './context/Install';
import {ToastProvider} from './context/Toasts';
import {keepSending} from './lib/answers';
import {setInitialBatch} from './lib/boot';
import '@fontsource/atkinson-hyperlegible/latin-400.css';
import '@fontsource/atkinson-hyperlegible/latin-700.css';
import '@fontsource/atkinson-hyperlegible/latin-ext-400.css';
import '@fontsource/atkinson-hyperlegible/latin-ext-700.css';
import './styles/app.css';
import {applyAppearance} from './lib/theme';

/**
 * SimpleLingo is one page: the server sends this document once, with the learner's context and translations
 * already inside, and from then on every "page" is drawn here, with no reloads.
 */
applyAppearance();
const boot = readBoot();
setInitialBatch(boot.initialBatch);

// The first render is synchronous: the page is interactive (shortcuts, the first card) as soon as it has loaded
flushSync(() => createRoot(document.getElementById('root')!).render(
    <AppProvider boot={boot}>
        <ToastProvider>
            <DialogProvider>
                <ColumnsProvider>
                    <InstallProvider>
                        <App />
                    </InstallProvider>
                </ColumnsProvider>
            </DialogProvider>
        </ToastProvider>
    </AppProvider>,
));

// Answers that could not be sent (no network, the server restarting) go out from any page, as soon as they can
keepSending();

// The service worker makes the app installable and gives it an offline face.
if ('serviceWorker' in navigator) {
    addEventListener('load', () => navigator.serviceWorker.register('/sw.js').catch(() => undefined));
}
