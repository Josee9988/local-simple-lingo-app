import {describe, expect, it} from 'vitest';
import {pickLanguage} from './language';

describe('which language the demo speaks', () => {
    it('uses the first of the browser’s languages that it has texts for', () => {
        expect(pickLanguage('', ['ja-JP', 'de-AT', 'es'])).toBe('de');
        expect(pickLanguage('', ['pt-BR'])).toBe('pt');
    });
    it('falls back to English, the most common language', () => {
        expect(pickLanguage('', ['ja', 'ko'])).toBe('en');
        expect(pickLanguage('', [])).toBe('en');
    });
    it('lets the address decide: ?lang=fr', () => {
        expect(pickLanguage('?lang=fr', ['es'])).toBe('fr');
        expect(pickLanguage('?lang=FR', ['es'])).toBe('fr');
        expect(pickLanguage('?lang=xx', ['es'])).toBe('es');
    });
});
