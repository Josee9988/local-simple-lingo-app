import {notifyBlocked} from '../src/lib/showcase';

/** Answers a request: what it returns, `undefined` when there is no such address, or `null` when the demo does not do that. */
export type Answer = (method: string, path: string, query: URLSearchParams, body: unknown) => Promise<unknown>;

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), {status, headers: {'Content-Type': status < 400 ? 'application/json' : 'application/problem+json'}});

/** The addresses that only the real server has, wherever they appear (a link to download, the API's own page). */
const onlyServer = (path: string) => /^\/(api\/|swagger-ui|v3\/|actuator)/.test(path);

/**
 * The demo has no server and no database, so nothing may be asked of one. Every request to the app's API is answered here, in the
 * browser, by the invented learner; what would change their data is refused, and the visitor is told with a short message that this
 * is a demo. Links that would download something from the server do the same. Nothing ever leaves the page.
 */
export function guardBackend(answer: Answer, blockedText: () => string, target: Window = window): () => void {
    const original = target.fetch.bind(target);
    target.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = new URL(request ? request.url : String(input), target.location.href);
        const at = url.pathname.indexOf('/api/');
        if (at < 0) return original(input, init);
        const method = (init?.method ?? request?.method ?? 'GET').toUpperCase();
        const text = typeof init?.body === 'string' ? init.body : request && method !== 'GET' && method !== 'HEAD' ? await request.text() : '';
        let body: unknown;
        try {
            body = JSON.parse(text);
        } catch {
            body = undefined; // a file, or nothing
        }
        const reply = await answer(method, url.pathname.slice(at), url.searchParams, body);
        if (reply === undefined) return json(404, {detail: 'Not found'});
        if (reply !== null) return json(200, reply);
        notifyBlocked();
        return json(403, {detail: blockedText()}); // not a 5xx: there is no point in trying again
    };
    const onClick = (event: Event) => {
        const link = (event.target as Element | null)?.closest?.('a[href]');
        if (!link || !onlyServer(link.getAttribute('href')!)) return;
        event.preventDefault();
        event.stopPropagation();
        notifyBlocked();
    };
    target.document?.addEventListener('click', onClick, true);
    return () => {
        target.fetch = original;
        target.document?.removeEventListener('click', onClick, true);
    };
}
