import {describe, expect, it, vi} from 'vitest';
import {createDictionary, forgetDictionaries, loadDictionary} from './dictionary';

const words = {casa: 'casa', formaggio: 'queso', 'perché': 'porque', acqua: 'agua', 'ano': 'año', 'anno': 'año'};

describe('the dictionary in memory', () => {
    const dictionary = createDictionary(words);

    it('knows how many words it holds', () => {
        expect(dictionary.size).toBe(6);
    });

    it('finds a word whatever its case, ignoring spaces around it', () => {
        expect(dictionary.lookup('formaggio')).toBe('queso');
        expect(dictionary.lookup('  Formaggio ')).toBe('queso');
        expect(dictionary.lookup('CASA')).toBe('casa');
    });

    it('finds a word typed without its accents', () => {
        expect(dictionary.lookup('perche')).toBe('porque');
        expect(dictionary.lookup('perché')).toBe('porque');
    });

    it('prefers the exact word to an accent-free match', () => {
        expect(createDictionary({'ano': 'ano', 'año': 'año'}).lookup('ano')).toBe('ano');
    });

    it('says nothing for what is not a single known word', () => {
        expect(dictionary.lookup('')).toBeNull();
        expect(dictionary.lookup('a')).toBeNull();
        expect(dictionary.lookup('il formaggio')).toBeNull();
        expect(dictionary.lookup('sbrigarsi')).toBeNull();
    });

    it('looks words up without scanning: the same cost for a huge dictionary', () => {
        const big = createDictionary(Object.fromEntries(Array.from({length: 200_000}, (_, i) => [`palabra${String.fromCharCode(97 + (i % 26))}${i}x`, `t${i}`])));
        // compared with a tiny dictionary on the same machine: a scan would be thousands of times slower, noise is not
        const small = createDictionary({'palabraa0x': 't0'});
        const time = (dictionary: typeof big) => {
            const start = performance.now();
            for (let i = 0; i < 2000; i++) dictionary.lookup(`palabra${String.fromCharCode(97 + (i % 26))}${i}x`);
            return performance.now() - start;
        };
        const best = (dictionary: typeof big) => Math.min(...Array.from({length: 5}, () => time(dictionary)));
        expect(best(big)).toBeLessThan(best(small) * 50 + 20);
        expect(big.lookup('palabraa0x')).toBe('t0');
    });
});

describe('loading a dictionary', () => {
    const answer = (status: number, body: unknown = {}) => vi.fn(async () => new Response(JSON.stringify(body), {status}));

    it('asks the server once per pair and keeps the answer', async () => {
        forgetDictionaries();
        const fetcher = answer(200, words);
        const first = await loadDictionary('it', 'es', fetcher);
        const second = await loadDictionary('it', 'es', fetcher);
        expect(fetcher).toHaveBeenCalledTimes(1);
        expect(fetcher).toHaveBeenCalledWith('/api/dictionary/it/es');
        expect(first?.lookup('casa')).toBe('casa');
        expect(second).toBe(first);
    });

    it('keeps each direction apart', async () => {
        forgetDictionaries();
        const fetcher = answer(200, words);
        await loadDictionary('it', 'es', fetcher);
        await loadDictionary('es', 'it', fetcher);
        expect(fetcher).toHaveBeenCalledTimes(2);
    });

    it('resolves to null (never throws) when there is no dictionary or the network fails', async () => {
        forgetDictionaries();
        expect(await loadDictionary('it', 'ja', answer(404))).toBeNull();
        forgetDictionaries();
        expect(await loadDictionary('it', 'ja', vi.fn(async () => { throw new TypeError('Failed to fetch'); }))).toBeNull();
    });

    it('tries again later after a miss', async () => {
        vi.useFakeTimers();
        forgetDictionaries();
        const fetcher = answer(404);
        await loadDictionary('it', 'ja', fetcher);
        await loadDictionary('it', 'ja', fetcher);
        expect(fetcher).toHaveBeenCalledTimes(1); // not hammering the server
        await vi.advanceTimersByTimeAsync(61_000);
        await loadDictionary('it', 'ja', fetcher);
        expect(fetcher).toHaveBeenCalledTimes(2);
        vi.useRealTimers();
    });
});
