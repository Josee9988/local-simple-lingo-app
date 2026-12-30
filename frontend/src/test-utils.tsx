import {render} from '@testing-library/react';
import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import type {ReactElement} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {AppProvider} from './context/AppContext';
import {ColumnsProvider} from './context/Columns';
import {DialogProvider} from './context/Dialogs';
import {InstallProvider} from './context/Install';
import {ToastProvider} from './context/Toasts';
import type {BootData, StudyLanguage} from './lib/types';

/** The real Spanish texts the app ships with, so tests read like the screen does. */
export const bundle: Record<string, string> = JSON.parse(readFileSync(resolve(process.cwd(), '../src/main/resources/static/i18n/es.json'), 'utf8'));

export function boot(languages: StudyLanguage[] = [{code: 'it', level: 'B1', entries: 0}], onboarded = true, base = 'es'): BootData {
    return {
        context: {locale: base, base, scope: null, onboarded, supported: ['en', 'es'], flag: '', languages},
        bundle: base === 'es' ? bundle : JSON.parse(readFileSync(resolve(process.cwd(), `../src/main/resources/static/i18n/${base}.json`), 'utf8')), initialBatch: null,
    };
}

/** Renders inside everything a screen needs: language, texts, columns, toasts, dialogs and a router. */
export function renderApp(ui: ReactElement, {languages, route = '/', onboarded, base}: {languages?: StudyLanguage[]; route?: string; onboarded?: boolean; base?: string} = {}) {
    return render(
        <AppProvider boot={boot(languages, onboarded, base)}>
            <ToastProvider>
                <DialogProvider>
                    <ColumnsProvider>
                        <InstallProvider>
                            <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
                        </InstallProvider>
                    </ColumnsProvider>
                </DialogProvider>
            </ToastProvider>
        </AppProvider>,
    );
}
