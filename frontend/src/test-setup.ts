import '@testing-library/jest-dom/vitest';
import {afterEach, beforeEach, vi} from 'vitest';
import {forgetDictionaries} from './lib/dictionary';
import {cleanup} from '@testing-library/react';

// jsdom has no matchMedia: motion is "reduced" so animations and confetti are skipped in tests
if (!window.matchMedia) {
    window.matchMedia = ((query: string) => ({
        matches: query.includes('reduce'), media: query, onchange: null,
        addEventListener: () => undefined, removeEventListener: () => undefined, addListener: () => undefined, removeListener: () => undefined, dispatchEvent: () => false,
    })) as unknown as typeof window.matchMedia;
}

// nor animations: the end is reached at once
Element.prototype.animate ??= (() => ({finished: Promise.resolve(), cancel: () => undefined})) as unknown as typeof Element.prototype.animate;

// no test reaches a server: whatever asks for a dictionary is told there is none, unless the test says otherwise
beforeEach(() => {
    forgetDictionaries();
    vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', {status: 404})));
});
afterEach(() => cleanup());
