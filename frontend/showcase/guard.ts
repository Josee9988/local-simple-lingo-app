import {notifyBlocked} from '../src/lib/showcase';

/**
 * The showcase has no server and no database, so nothing may be asked of one. Every request to the app's API is answered here, in the
 * browser, with "service unavailable": a read simply comes back empty-handed, and anything that would change data (a write) also
 * tells the learner, with a pop-up, that this is a demo and how to install the real app. Nothing ever leaves the page.
 */
export function guardBackend(target: Window = window): () => void {
    const original = target.fetch.bind(target);
    target.fetch = (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = new URL(request ? request.url : String(input), target.location.href);
        if (!url.pathname.includes('/api/')) return original(input, init);
        const method = (init?.method ?? request?.method ?? 'GET').toUpperCase();
        if (method !== 'GET' && method !== 'HEAD') notifyBlocked();
        return Promise.resolve(new Response(JSON.stringify({detail: 'This is a demo: install SimpleLingo to use it.'}), {
            status: 503, headers: {'Content-Type': 'application/problem+json'},
        }));
    };
    return () => { target.fetch = original; };
}
