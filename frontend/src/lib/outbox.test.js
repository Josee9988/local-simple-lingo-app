import assert from 'node:assert/strict';
import {beforeEach, describe, it} from 'vitest';
import {createOutbox, defaultRetryable} from './outbox';

function memoryStorage() {
    const data = new Map();
    return {
        getItem: (key) => data.get(key) ?? null,
        setItem: (key, value) => data.set(key, value),
        raw: data,
    };
}

const networkDown = () => Object.assign(new Error('Failed to fetch'), {});
const serverError = () => Object.assign(new Error('boom'), {status: 503});
const rejected = () => Object.assign(new Error('no such entry'), {status: 404});

describe('outbox', () => {
    let storage;
    let sent;

    beforeEach(() => {
        storage = memoryStorage();
        sent = [];
    });

    it('sends straight away and keeps nothing when the server accepts', async () => {
        const outbox = createOutbox({storage, send: async (p) => (sent.push(p), {ok: true})});
        const reply = await outbox.submit({clientRef: 'a', entryId: 1});
        assert.deepEqual(reply, {ok: true});
        assert.equal(sent.length, 1);
        assert.equal(outbox.pending(), 0);
    });

    it('parks an answer when the network is down and resolves with null', async () => {
        const outbox = createOutbox({storage, send: async () => { throw networkDown(); }});
        assert.equal(await outbox.submit({clientRef: 'a', entryId: 1}), null);
        assert.equal(outbox.pending(), 1);
        assert.match(storage.getItem('simplelingo.outbox'), /"clientRef":"a"/);
    });

    it('also parks on a 5xx', async () => {
        const outbox = createOutbox({storage, send: async () => { throw serverError(); }});
        await outbox.submit({clientRef: 'a'});
        assert.equal(outbox.pending(), 1);
    });

    it('does not park an answer the server rejects: retrying could never work', async () => {
        const outbox = createOutbox({storage, send: async () => { throw rejected(); }});
        await assert.rejects(outbox.submit({clientRef: 'a'}), /no such entry/);
        assert.equal(outbox.pending(), 0);
    });

    it('flush sends parked answers oldest first and empties the outbox', async () => {
        let online = false;
        const outbox = createOutbox({storage, send: async (p) => { if (!online) throw networkDown(); sent.push(p.clientRef); }});
        await outbox.submit({clientRef: 'a'});
        await outbox.submit({clientRef: 'b'});
        await outbox.submit({clientRef: 'c'});
        assert.equal(outbox.pending(), 3);

        online = true;
        await outbox.flush();
        assert.deepEqual(sent, ['a', 'b', 'c']);
        assert.equal(outbox.pending(), 0);
    });

    it('flush stops at the first retryable failure and keeps the rest', async () => {
        let down = true;
        const outbox = createOutbox({storage, send: async (p) => {
            if (down || p.clientRef === 'b') throw networkDown();
        }});
        for (const ref of ['a', 'b', 'c']) await outbox.submit({clientRef: ref}); // parking three...
        down = false; // ...then "a" works and "b" fails again
        await outbox.flush();
        assert.equal(outbox.pending(), 2);
        assert.deepEqual(JSON.parse(storage.getItem('simplelingo.outbox')).map((p) => p.clientRef), ['b', 'c']);
    });

    it('flush drops answers the server now rejects and carries on', async () => {
        let phase = 'down';
        const outbox = createOutbox({storage, send: async (p) => {
            if (phase === 'down') throw networkDown();
            if (p.clientRef === 'bad') throw rejected();
            sent.push(p.clientRef);
        }});
        await outbox.submit({clientRef: 'bad'});
        await outbox.submit({clientRef: 'good'});
        phase = 'up';
        await outbox.flush();
        assert.deepEqual(sent, ['good']);
        assert.equal(outbox.pending(), 0);
    });

    it('survives restarts: a new outbox sees what the old one parked', async () => {
        const first = createOutbox({storage, send: async () => { throw networkDown(); }});
        await first.submit({clientRef: 'a'});
        const second = createOutbox({storage, send: async (p) => sent.push(p.clientRef)});
        assert.equal(second.pending(), 1);
        await second.flush();
        assert.deepEqual(sent, ['a']);
    });

    it('ignores corrupt storage instead of crashing', async () => {
        storage.setItem('simplelingo.outbox', '{not json');
        const outbox = createOutbox({storage, send: async () => ({})});
        assert.equal(outbox.pending(), 0);
        await outbox.flush();
    });

    it('does not run two flushes at once', async () => {
        let inside = 0;
        let maxInside = 0;
        const outbox = createOutbox({storage, send: async () => { inside++; maxInside = Math.max(maxInside, inside); await new Promise((r) => setTimeout(r, 5)); inside--; }});
        storage.setItem('simplelingo.outbox', JSON.stringify([{clientRef: 'a'}, {clientRef: 'b'}]));
        await Promise.all([outbox.flush(), outbox.flush()]);
        assert.equal(maxInside, 1);
    });

    it('tells subscribers when answers are in flight and when they are parked', async () => {
        let release;
        const gate = new Promise((resolve) => { release = resolve; });
        const outbox = createOutbox({storage, send: async () => { await gate; throw networkDown(); }});
        const states = [];
        outbox.subscribe((state) => states.push({...state}));

        const pending = outbox.submit({clientRef: 'a'});
        assert.equal(states.at(-1).inFlight, 1);
        release();
        await pending;
        assert.deepEqual(states.at(-1), {pending: 1, inFlight: 0});
    });

    it('unsubscribe stops notifications', async () => {
        const outbox = createOutbox({storage, send: async () => ({})});
        let calls = 0;
        const off = outbox.subscribe(() => calls++);
        off();
        const before = calls;
        await outbox.submit({clientRef: 'a'});
        assert.equal(calls, before);
    });

    it('writes the answer down before sending it, so closing the page meanwhile loses nothing', async () => {
        const outbox = createOutbox({storage, send: () => new Promise(() => undefined)}); // never answers
        void outbox.submit({clientRef: 'a', entryId: 1});
        assert.match(storage.getItem('simplelingo.outbox'), /"clientRef":"a"/);
        const next = createOutbox({storage, send: async (p) => sent.push(p.clientRef)}); // the page, opened again
        await next.flush();
        assert.deepEqual(sent, ['a']);
    });

    it('sends answers one at a time and in order, the waiting ones first', async () => {
        let online = false;
        let inside = 0;
        const outbox = createOutbox({storage, send: async (p) => {
            if (!online) throw networkDown();
            assert.equal(++inside, 1);
            await new Promise((resolve) => setTimeout(resolve, p.clientRef === 'a' ? 8 : 1));
            inside--;
            sent.push(p.clientRef);
            return p.clientRef;
        }});
        await outbox.submit({clientRef: 'a'});
        online = true;
        assert.deepEqual(await Promise.all([outbox.submit({clientRef: 'b'}), outbox.submit({clientRef: 'c'})]), ['b', 'c']);
        assert.deepEqual(sent, ['a', 'b', 'c']);
        assert.equal(outbox.pending(), 0);
    });

    it('gives every answer that could not leave back as parked, not only the one that failed', async () => {
        const outbox = createOutbox({storage, send: async () => { throw networkDown(); }});
        assert.deepEqual(await Promise.all([outbox.submit({clientRef: 'a'}), outbox.submit({clientRef: 'b'})]), [null, null]);
        assert.deepEqual(outbox.parked().map((p) => p.clientRef), ['a', 'b']);
    });

    it('does not let one answer the server cannot digest hold back the rest for ever', async () => {
        const outbox = createOutbox({storage, send: async (p) => { if (p.clientRef === 'bad') throw serverError(); sent.push(p.clientRef); }});
        await outbox.submit({clientRef: 'bad'});
        await outbox.submit({clientRef: 'good'}); // second failure: it might still be a server that is starting
        assert.deepEqual(sent, []);
        await outbox.flush();
        assert.deepEqual(sent, ['good']);
        assert.deepEqual(outbox.parked().map((p) => p.clientRef), ['bad']); // kept, in case it can be sent one day
    });

    it('keeps answers in memory when the browser does not let it store anything', async () => {
        let online = false;
        const blocked = {getItem: () => { throw new Error('denied'); }, setItem: () => { throw new Error('denied'); }};
        const outbox = createOutbox({storage: blocked, send: async (p) => { if (!online) throw networkDown(); sent.push(p.clientRef); }});
        assert.equal(await outbox.submit({clientRef: 'a'}), null);
        assert.equal(outbox.pending(), 1);
        online = true;
        await outbox.flush();
        assert.deepEqual(sent, ['a']);
        assert.equal(outbox.pending(), 0);
    });
});

describe('defaultRetryable', () => {
    it('retries network failures and server errors, not client errors', () => {
        assert.equal(defaultRetryable(new TypeError('Failed to fetch')), true);
        assert.equal(defaultRetryable({status: 500}), true);
        assert.equal(defaultRetryable({status: 503}), true);
        assert.equal(defaultRetryable({status: 400}), false);
        assert.equal(defaultRetryable({status: 404}), false);
        assert.equal(defaultRetryable({status: 409}), false);
    });
});
