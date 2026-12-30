import assert from 'node:assert/strict';
import {beforeEach, describe, it} from 'vitest';
import {applyAppearance, currentAccent, currentFont, setAccent, setFont} from './theme';

describe('appearance', () => {
    beforeEach(() => {
        localStorage.clear();
        delete document.documentElement.dataset.accent;
        delete document.documentElement.dataset.font;
    });

    it('starts plain: blue and the system font set nothing on the page', () => {
        applyAppearance();
        assert.equal(currentAccent(), 'blue');
        assert.equal(currentFont(), 'system');
        assert.equal(document.documentElement.dataset.accent, undefined);
        assert.equal(document.documentElement.dataset.font, undefined);
    });

    it('puts the chosen accent and font on the page and remembers them', () => {
        setAccent('violet');
        setFont('readable');
        assert.equal(document.documentElement.dataset.accent, 'violet');
        assert.equal(document.documentElement.dataset.font, 'readable');
        assert.equal(currentAccent(), 'violet');
        assert.equal(currentFont(), 'readable');
    });

    it('goes back to plain when blue and the system font are chosen again', () => {
        setAccent('rose');
        setFont('readable');
        setAccent('blue');
        setFont('system');
        assert.equal(document.documentElement.dataset.accent, undefined);
        assert.equal(document.documentElement.dataset.font, undefined);
    });

    it('ignores a value that is not one of the choices', () => {
        localStorage.setItem('simplelingo.accent', 'plaid');
        localStorage.setItem('simplelingo.font', 'comic');
        assert.equal(currentAccent(), 'blue');
        assert.equal(currentFont(), 'system');
    });
});
