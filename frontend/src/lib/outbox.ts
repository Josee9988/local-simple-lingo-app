/**
 * Saves answers the instant they are given and never loses one.
 *
 * `submit` writes the answer in storage first and then sends it, so closing the page at any moment loses nothing. Answers
 * leave one at a time and in the order they were given: a card's second answer must never arrive before its first. If the
 * network is down or the server fails (a retryable error) they stay in storage and `flush` sends them later (page load,
 * `online` event, a timer). Every payload carries a client-generated `clientRef`, which the server uses to count a
 * retried answer only once, so retrying is always safe. Answers the server rejects (4xx) are dropped: retrying would
 * never succeed.
 *
 * Dependencies are injected so the logic runs unchanged under `vitest`.
 */
export interface OutboxState {
    /** Answers that could not be sent and wait for a better moment. */
    pending: number;
    /** Answers on their way right now. */
    inFlight: number;
}

export interface Storage_ {
    getItem(key: string): string | null;
    setItem(key: string, value: string): void;
}

export interface Payload {
    clientRef: string;
    [key: string]: unknown;
}

export interface OutboxOptions<R> {
    storage: Storage_;
    send: (payload: Payload) => Promise<R>;
    isRetryable?: (error: unknown) => boolean;
    key?: string;
}

/** A network failure (no HTTP status), a 5xx or "slow down" is worth retrying; any other 4xx is not. */
export function defaultRetryable(error: unknown): boolean {
    const status = (error as {status?: number} | null)?.status;
    return !status || status >= 500 || status === 408 || status === 429;
}

const MAX_FAILURES = 3;

export type Outbox<R> = ReturnType<typeof createOutbox<R>>;

export function createOutbox<R>({storage, send, isRetryable = defaultRetryable, key = 'simplelingo.outbox'}: OutboxOptions<R>) {
    /** Given in this page and not answered for yet; the rest of what is in storage was parked. */
    const fresh = new Map<string, {resolve: (reply: R | null) => void; reject: (error: unknown) => void}>();
    /** What storage could not hold (full or blocked): it lasts as long as the page does. */
    let memory: Payload[] | null = null;
    let draining: Promise<void> | null = null;
    /** How many times the server has failed with each answer. */
    const refused = new Map<string, number>();
    const listeners = new Set<(state: OutboxState) => void>();

    const load = (): Payload[] => {
        if (memory) return memory;
        try {
            const items = JSON.parse(storage.getItem(key) ?? '[]');
            return Array.isArray(items) ? items.filter((item) => item && typeof item.clientRef === 'string') : [];
        } catch {
            return [];
        }
    };
    const store = (items: Payload[]) => {
        try {
            storage.setItem(key, JSON.stringify(items));
            memory = null;
        } catch {
            memory = items;
        }
    };
    const snapshot = (): OutboxState => ({pending: load().filter((item) => !fresh.has(item.clientRef)).length, inFlight: fresh.size});
    const notify = () => {
        const state = snapshot();
        listeners.forEach((listener) => listener(state));
    };
    // read again every time: another tab may have added or sent some meanwhile
    const remove = (payload: Payload) => store(load().filter((item) => item.clientRef !== payload.clientRef));

    /** Sends everything there is, oldest first, until it is empty or the network says no. */
    const drain = async () => {
        const done = new Set<string>();
        try {
            for (;;) {
                const payload = load().find((item) => !done.has(item.clientRef));
                if (!payload) return;
                done.add(payload.clientRef);
                const waiting = fresh.get(payload.clientRef);
                try {
                    const reply = await send(payload);
                    remove(payload);
                    fresh.delete(payload.clientRef);
                    waiting?.resolve(reply);
                } catch (error) {
                    if (isRetryable(error)) {
                        const status = (error as {status?: number} | null)?.status;
                        const failures = (refused.get(payload.clientRef) ?? 0) + 1;
                        refused.set(payload.clientRef, failures);
                        // the server is there but keeps failing with this one: it stays, without holding back the ones behind it
                        if (status && failures >= MAX_FAILURES) continue;
                        return;
                    }
                    remove(payload);
                    fresh.delete(payload.clientRef);
                    waiting?.reject(error);
                }
                notify();
            }
        } finally {
            // whatever is still here is parked: nobody waits for it any more
            const left = [...fresh.values()];
            fresh.clear();
            draining = null;
            notify();
            left.forEach(({resolve}) => resolve(null));
        }
    };

    /** One at a time: whoever asks while it runs shares the same run. */
    const flush = (): Promise<void> => {
        if (!draining) {
            if (load().length === 0) return Promise.resolve();
            draining = drain();
        }
        return draining;
    };

    return {
        /** Sends now, after whatever was waiting. Resolves with the server's reply, or `null` when it was parked for later. */
        submit(payload: Payload): Promise<R | null> {
            const reply = new Promise<R | null>((resolve, reject) => fresh.set(payload.clientRef, {resolve, reject}));
            store([...load(), payload]);
            notify();
            void flush();
            return reply;
        },

        flush,

        pending: () => snapshot().pending,

        /** The answers waiting for a better moment. */
        parked: (): Payload[] => load().filter((item) => !fresh.has(item.clientRef)),

        /** Calls `listener({pending, inFlight})` whenever either changes; returns an unsubscribe function. */
        subscribe(listener: (state: OutboxState) => void): () => void {
            listeners.add(listener);
            listener(snapshot());
            return () => {
                listeners.delete(listener);
            };
        },
    };
}
