import {describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {LanguageRows} from './languages';

const rows = (list: {code: string; level: null; entries?: number; fixed?: number}[]) => renderApp(
    <LanguageRows rows={list} catalog={['it', 'fr', 'de']} onLevel={vi.fn()} onRemove={vi.fn()} onChangeLanguage={vi.fn()} />);

describe('the languages you study', () => {
    it('lets you change or remove a language that only holds starter material you have not studied', () => {
        const {container} = rows([{code: 'de', level: null, entries: 187, fixed: 0}]);
        expect(container.querySelector<HTMLSelectElement>('.lang-select-row')?.disabled).toBe(false);
        expect(container.querySelector<HTMLButtonElement>('.icon-btn')?.disabled).toBe(false);
    });

    it('locks a language that holds your own entries, or starter entries you have reviewed', () => {
        const {container} = rows([{code: 'de', level: null, entries: 187, fixed: 3}]);
        expect(container.querySelector<HTMLSelectElement>('.lang-select-row')?.disabled).toBe(true);
        expect(container.querySelector<HTMLButtonElement>('.icon-btn')?.disabled).toBe(true);
    });

    it('treats every entry as one that locks it when the caller does not say otherwise', () => {
        const {container} = rows([{code: 'de', level: null, entries: 5}]);
        expect(container.querySelector<HTMLSelectElement>('.lang-select-row')?.disabled).toBe(true);
    });

    it('lets you change a language with no entries at all', () => {
        const {container} = rows([{code: 'de', level: null, entries: 0}]);
        expect(container.querySelector<HTMLSelectElement>('.lang-select-row')?.disabled).toBe(false);
    });
});
