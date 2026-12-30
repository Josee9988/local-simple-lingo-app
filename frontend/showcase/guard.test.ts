import {afterEach, describe, expect, it, vi} from 'vitest';
import {BLOCKED_EVENT} from '../src/lib/showcase';
import {guardBackend} from './guard';

function fake() {
    const original = vi.fn(async () => new Response('page', {status: 200}));
    const target = {fetch: original, location: {href: 'https://josee9988.github.io/local-simple-lingo-app/'}} as unknown as Window;
    const restore = guardBackend(target);
    return {original, target, restore};
}
const blocked = vi.fn();
addEventListener(BLOCKED_EVENT, blocked);
afterEach(() => blocked.mockClear());

describe('the demo has no backend', () => {
    it('answers a read of the API itself, without going out, and without bothering the visitor', async () => {
        const {original, target} = fake();
        const response = await target.fetch('/local-simple-lingo-app/api/entries');
        expect(response.status).toBe(503);
        expect((await response.json()).detail).toContain('demo');
        expect(original).not.toHaveBeenCalled();
        expect(blocked).not.toHaveBeenCalled();
    });

    it.each(['POST', 'PUT', 'PATCH', 'DELETE'])('answers a %s and tells the visitor that this is a demo', async (method) => {
        const {original, target} = fake();
        const response = await target.fetch('/api/entries', {method});
        expect(response.status).toBe(503);
        expect(original).not.toHaveBeenCalled();
        expect(blocked).toHaveBeenCalledTimes(1);
    });

    it('also stops requests built as Request objects or URLs', async () => {
        const {original, target} = fake();
        await target.fetch(new Request('https://josee9988.github.io/api/reviews', {method: 'POST', body: '{}'}));
        await target.fetch(new URL('https://josee9988.github.io/api/profile'));
        expect(original).not.toHaveBeenCalled();
        expect(blocked).toHaveBeenCalledTimes(1);
    });

    it('lets everything else through: the demo’s own texts and pictures', async () => {
        const {original, target} = fake();
        await target.fetch('/local-simple-lingo-app/i18n/en.json');
        await target.fetch('/local-simple-lingo-app/pics/landing-en-fruit.webp');
        expect(original).toHaveBeenCalledTimes(2);
        expect(blocked).not.toHaveBeenCalled();
    });

    it('can be switched off', async () => {
        const {original, target, restore} = fake();
        restore();
        await target.fetch('/api/entries');
        expect(original).toHaveBeenCalledTimes(1);
    });
});
