import {act, fireEvent, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {Entry} from '../../lib/types';
import {renderApp} from '../../test-utils';
import {EntryRow, type RowHandlers} from './EntryRow';

const entry: Entry = {
    id: 1, language: 'it', front: 'ciao', back: 'hola', type: 'CARD', typeOverridden: false, state: 'NEW', level: 'CHECKBOX',
    dueAt: '2026-01-01T00:00:00Z', lastReviewedAt: null, lapses: 0, reviews: 0, failures: 0, difficulty: null, stability: null, recall: null,
    leech: false, suspended: false, createdAt: '2026-01-01T00:00:00Z', imageUrl: null, thumbnailUrl: null, starter: false, packId: null, tags: [],
};

const sent: string[] = [];
beforeEach(() => {
    sent.length = 0;
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => {
        if (init?.method !== 'PATCH') return new Response('{}', {status: 404});
        const body = JSON.parse(init.body as string) as {front: string};
        sent.push(body.front);
        return Response.json({...entry, ...body});
    }));
});
afterEach(() => vi.useRealTimers());

const draw = () => {
    const handlers: RowHandlers = {onSaved: vi.fn(), onMenu: vi.fn(), onThumb: vi.fn(), onDrag: vi.fn(), onKeyMove: vi.fn()};
    const view = renderApp(<ul><EntryRow entry={entry} index={0} animate={false} reorderable flash={false} handlers={handlers} /></ul>);
    const input = screen.getByDisplayValue('ciao') as HTMLInputElement;
    act(() => input.focus());
    return {...view, input};
};
const type = (input: HTMLInputElement, value: string) => fireEvent.change(input, {target: {value}});
const pause = () => act(() => vi.advanceTimersByTimeAsync(800));

describe('editing an entry in place', () => {
    it('saves a waiting edit when the row goes away', () => {
        const {input, unmount} = draw();
        type(input, 'salve');
        unmount();
        expect(sent).toEqual(['salve']);
    });

    it('keeps an emptied box empty until it is left', async () => {
        const {input} = draw();
        type(input, '');
        await pause();
        expect(input.value).toBe('');
        act(() => input.blur());
        expect(input.value).toBe('ciao');
        expect(sent).toEqual([]);
    });

    it('Escape goes back to the text before editing, even after an autosave', async () => {
        const {input} = draw();
        type(input, 'salve');
        await pause();
        fireEvent.keyDown(input, {key: 'Escape'});
        await pause();
        expect(sent).toEqual(['salve', 'ciao']);
        expect(input.value).toBe('ciao');
    });
});
