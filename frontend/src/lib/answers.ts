import {api} from './api';
import {createOutbox, type Outbox, type Payload, type Storage_} from './outbox';
import type {Outcome} from './types';

/**
 * The one queue of answers of this page. It belongs to the application and not to the review screen, so what could not be
 * sent goes out as soon as the network is back, whatever page you are on.
 */
const TIMEOUT_MS = 20_000; // a request that hangs must not hold back the ones behind it

/** Asked for each time: a browser with storage blocked fails on the very name. */
const storage: Storage_ = {
    getItem: (key) => localStorage.getItem(key),
    setItem: (key, value) => localStorage.setItem(key, value),
};

/** Sends one answer, saying how long ago it was given when it is not just now (the clocks of the two ends need not agree). */
export async function sendAnswer(payload: Payload): Promise<Outcome> {
    const {at, ...body} = payload;
    const ago = typeof at === 'number' ? Date.now() - at : 0;
    const abort = new AbortController();
    const timer = setTimeout(() => abort.abort(), TIMEOUT_MS);
    try {
        return await api.post<Outcome>('/api/reviews', ago >= 1000 ? {...body, agoMs: ago} : body, {keepalive: true, signal: abort.signal});
    } finally {
        clearTimeout(timer);
    }
}

export const createAnswers = (): Outbox<Outcome> => createOutbox<Outcome>({storage, send: sendAnswer});

export const answers = createAnswers();

/** From now on, whatever is waiting is sent when it can be: at once, when the network comes back and every few seconds. */
export function keepSending(outbox: Outbox<Outcome> = answers): () => void {
    const flush = () => void outbox.flush();
    addEventListener('online', flush);
    const timer = setInterval(flush, 15_000);
    flush();
    return () => {
        removeEventListener('online', flush);
        clearInterval(timer);
    };
}
