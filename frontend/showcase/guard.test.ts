import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {BLOCKED_EVENT} from '../src/lib/showcase';
import {guardBackend, type Answer} from './guard';

const blocked = vi.fn();
addEventListener(BLOCKED_EVENT, blocked);
afterEach(() => blocked.mockClear());

function fake(reply: unknown) {
    const original = vi.fn(async () => new Response('page', {status: 200}));
    const answer = vi.fn<Answer>(async () => reply);
    const target = {fetch: original, location: {href: 'https://simplelingo.test/stats'}, document} as unknown as Window;
    const restore = guardBackend(answer, () => 'Esto es una demo', target);
    return {original, answer, target, restore};
}

describe('the demo has no backend', () => {
    let restore = () => {};
    beforeEach(() => { document.body.innerHTML = ''; });
    afterEach(() => restore());

    it('answers a read of the API itself, without going out', async () => {
        const demo = fake([{id: 1}]);
        restore = demo.restore;
        const response = await demo.target.fetch('/api/entries?q=a');
        expect(response.status).toBe(200);
        expect(await response.json()).toEqual([{id: 1}]);
        const [method, path, query] = demo.answer.mock.calls[0];
        expect([method, path, query.get('q')]).toEqual(['GET', '/api/entries', 'a']);
        expect(demo.original).not.toHaveBeenCalled();
        expect(blocked).not.toHaveBeenCalled();
    });

    it('passes on what is sent, also from a Request and from a sub-folder', async () => {
        const demo = fake({ok: true});
        restore = demo.restore;
        await demo.target.fetch('/api/reviews', {method: 'POST', body: '{"entryId":3}'});
        await demo.target.fetch(new Request('https://simplelingo.test/demo/api/reviews', {method: 'POST', body: '{"entryId":4}'}));
        await demo.target.fetch(new URL('https://simplelingo.test/api/entries/image'), {method: 'POST', body: new FormData()});
        expect(demo.answer.mock.calls.map(([method, path, , body]) => [method, path, body])).toEqual([
            ['POST', '/api/reviews', {entryId: 3}], ['POST', '/api/reviews', {entryId: 4}], ['POST', '/api/entries/image', undefined],
        ]);
        expect(demo.original).not.toHaveBeenCalled();
    });

    it('tells the visitor when the demo does not do something, with an error that nobody will try again', async () => {
        const demo = fake(null);
        restore = demo.restore;
        const response = await demo.target.fetch('/api/entries/1', {method: 'DELETE'});
        expect(response.status).toBe(403);
        expect(await response.json()).toEqual({detail: 'Esto es una demo'});
        expect(blocked).toHaveBeenCalledTimes(1);
    });

    it('says "not found" to what does not exist', async () => {
        const demo = fake(undefined);
        restore = demo.restore;
        expect((await demo.target.fetch('/api/nothing')).status).toBe(404);
        expect(blocked).not.toHaveBeenCalled();
    });

    it('lets everything else through: the demo’s own texts and pictures', async () => {
        const demo = fake(null);
        restore = demo.restore;
        await demo.target.fetch('/i18n/en.json');
        await demo.target.fetch('/pics/landing-en-fruit.webp');
        expect(demo.original).toHaveBeenCalledTimes(2);
        expect(demo.answer).not.toHaveBeenCalled();
    });

    it('stops the links that download from the server, and no others', () => {
        const demo = fake(null);
        restore = demo.restore;
        document.body.innerHTML = '<a id="csv" href="/api/export.csv" download><b>CSV</b></a><a id="api" href="/swagger-ui.html">API</a><a id="own" href="#install">Install</a>';
        const click = (selector: string) => document.querySelector(selector)!.dispatchEvent(new MouseEvent('click', {bubbles: true, cancelable: true}));
        expect(click('#csv b')).toBe(false);
        expect(click('#api')).toBe(false);
        expect(blocked).toHaveBeenCalledTimes(2);
        expect(click('#own')).toBe(true);
        expect(blocked).toHaveBeenCalledTimes(2);
    });

    it('can be switched off', async () => {
        const demo = fake(null);
        demo.restore();
        await demo.target.fetch('/api/entries');
        expect(demo.original).toHaveBeenCalledTimes(1);
    });
});
