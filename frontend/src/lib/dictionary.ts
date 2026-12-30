import {fold} from './format';

/**
 * A dictionary in memory: one word in, its translation out. Two hash maps, so a lookup costs the same whether it holds
 * ten words or a hundred thousand: the exact word first (lower case), then the word without accents ("perche" finds "perché").
 */
export interface Dictionary {
    /** The translation of a single word, or null when it is not known (or what was typed is not a single word). */
    lookup(text: string): string | null;
    readonly size: number;
}

export function createDictionary(words: Record<string, string>): Dictionary {
    const exact = new Map(Object.entries(words));
    // built once, up front: a word whose accent-free form is not already a key (the exact map wins)
    const plain = new Map<string, string>();
    for (const [word, translation] of exact) {
        const key = fold(word);
        if (key !== word && !exact.has(key) && !plain.has(key)) plain.set(key, translation);
    }
    return {
        size: exact.size,
        lookup(text) {
            const word = text.trim().toLowerCase();
            if (word.length < 2 || /\s/.test(word)) return null;
            return exact.get(word) ?? plain.get(fold(word)) ?? null;
        },
    };
}

const loaded = new Map<string, Promise<Dictionary | null>>();

/**
 * The dictionary from one language to another, fetched once and kept for as long as the page lives (the browser also
 * keeps the download). Resolves to null when there is none: the app then simply suggests nothing.
 */
export function loadDictionary(from: string, to: string, fetcher: typeof fetch = fetch): Promise<Dictionary | null> {
    const key = `${from}-${to}`;
    let promise = loaded.get(key);
    if (!promise) {
        promise = fetcher(`/api/dictionary/${from}/${to}`)
            .then(async (response) => (response.status === 200 ? createDictionary((await response.json()) as Record<string, string>) : null)) // 204: there is none
            .catch(() => null);
        loaded.set(key, promise);
        // a miss is not remembered for long: the connection may come back, or the dictionary may have been built meanwhile
        void promise.then((dictionary) => dictionary === null && setTimeout(() => loaded.delete(key), 60_000));
    }
    return promise;
}

/** Forgets what was loaded (for tests). */
export function forgetDictionaries(): void {
    loaded.clear();
}
