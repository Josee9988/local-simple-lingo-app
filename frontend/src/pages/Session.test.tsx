import {fireEvent, screen, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {setInitialBatch} from '../lib/boot';
import type {StudyCard} from '../lib/types';
import {renderApp} from '../test-utils';
import {Session} from './Session';

const next = {seconds: 600, days: 0};
const card = (id: number, extra: Partial<StudyCard> = {}): StudyCard => ({
    entryId: id, language: 'it', direction: 'FORWARD', exercise: 'CHECKBOX', type: 'CARD', state: 'NEW', prompt: `prompt ${id}`, answer: `answer ${id}`,
    failures: 0, imageUrl: null, intervals: {struggled: next, hard: next, remembered: next, easy: next}, ...extra,
});

let sent: Record<string, unknown>[];
beforeEach(() => {
    localStorage.clear();
    sent = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        if (url === '/api/reviews') {
            const body = JSON.parse(init!.body as string);
            sent.push(body);
            const wrong = body.answer !== undefined && body.answer !== 'giusto';
            return new Response(JSON.stringify({entryId: body.entryId, result: body.result ?? (wrong ? 'STRUGGLED' : 'REMEMBERED'), verdict: body.answer === undefined ? null : wrong ? 'WRONG' : 'EXACT', expected: 'giusto', nextCard: null}));
        }
        return new Response(url.startsWith('/api/session?') ? '[]' : '{}');
    }));
});

function study(cards: StudyCard[]) {
    setInitialBatch({mode: 'SMART', size: null, cards});
    renderApp(<Session />, {route: '/session'});
}
const phase = () => screen.getByRole('main').dataset.phase;
const press = (key: string, extra: KeyboardEventInit = {}, target: Element | Document = document) => fireEvent.keyDown(target, {key, ...extra});

describe('the keyboard', () => {
    it('reveals and passes the card with Enter, once per press', async () => {
        study([card(1), card(2)]);
        press('Enter');
        expect(phase()).toBe('revealed');
        press('Enter', {repeat: true}); // still held down
        expect(phase()).toBe('revealed');
        press('Enter');
        await waitFor(() => expect(sent).toHaveLength(1));
        expect(sent[0]).toMatchObject({entryId: 1, result: 'EASY'});
    });

    it('leaves Enter to the button it is on', () => {
        study([card(1), card(2)]);
        press('Enter');
        const no = document.querySelector<HTMLElement>('[data-result=STRUGGLED]')!;
        no.focus();
        press('Enter', {}, no);
        expect(phase()).toBe('revealed'); // the browser clicks the button; the page must not grade it as easy as well
        expect(sent).toHaveLength(0);
    });

    it('takes you back to the box when it lost the focus', () => {
        study([card(1, {exercise: 'TYPING', answer: null})]);
        const box = document.querySelector<HTMLInputElement>('#typed')!;
        box.blur();
        press('g');
        expect(document.activeElement).toBe(box);
    });
});

describe('without a keyboard', () => {
    it('has buttons to check what was typed and to go on', async () => {
        study([card(1, {exercise: 'TYPING', answer: null}), card(2)]);
        fireEvent.change(document.querySelector('#typed')!, {target: {value: 'sbagliato'}});
        fireEvent.click(document.querySelector('#check-btn')!);
        await waitFor(() => expect(phase()).toBe('feedback'));
        expect(sent[0]).toMatchObject({answer: 'sbagliato', exercise: 'TYPING'});
        fireEvent.click(document.querySelector('#continue-btn')!);
        await waitFor(() => expect(document.querySelector('#prompt')!.textContent).toBe('prompt 2'));
    });
});

describe('swiping', () => {
    const swipe = (end: 'pointerUp' | 'pointerCancel', button = 0) => {
        const element = document.querySelector<HTMLElement>('#card')!;
        element.setPointerCapture = () => undefined;
        const at = (clientX: number) => ({clientX, clientY: 0, pointerId: 1, isPrimary: true, button});
        fireEvent.pointerDown(element, at(0));
        fireEvent.pointerMove(element, at(200));
        fireEvent[end](element, at(200));
    };

    it('does not answer when the system takes the gesture, nor with the right button', async () => {
        study([card(1), card(2)]);
        press(' ');
        swipe('pointerCancel');
        swipe('pointerUp', 2);
        expect(phase()).toBe('revealed');
        expect(sent).toHaveLength(0);
    });
});
