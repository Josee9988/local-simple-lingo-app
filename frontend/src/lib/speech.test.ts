import assert from 'node:assert/strict';
import {afterEach, describe, it, vi} from 'vitest';
import {canSpeak, speak, spokenText} from './speech';
import type {StudyCard} from './types';

const card = (change: Partial<StudyCard>): StudyCard => ({
    entryId: 1, language: 'it', direction: 'FORWARD', exercise: 'CHECKBOX', type: 'CARD', state: 'REVIEW', prompt: 'il gatto', answer: 'el gato',
    failures: 0, imageUrl: null,
    intervals: {struggled: {seconds: 0, days: 0}, hard: {seconds: 0, days: 0}, remembered: {seconds: 0, days: 1}, easy: {seconds: 0, days: 3}},
    ...change,
});

describe('spokenText', () => {
    it('reads the front of a card asked forward, before and after the reveal', () => {
        assert.equal(spokenText(card({}), false), 'il gatto');
        assert.equal(spokenText(card({}), true), 'il gatto');
    });

    it('reads the answer of a card asked backwards, only once it is revealed', () => {
        const backwards = card({direction: 'BACKWARD', prompt: 'el gato', answer: 'il gatto'});
        assert.equal(spokenText(backwards, false), null);
        assert.equal(spokenText(backwards, true), 'il gatto');
        assert.equal(spokenText(card({direction: 'BACKWARD', answer: null}), true), null);
    });

    it('never reads a picture', () => {
        assert.equal(spokenText(card({type: 'IMAGE'}), true), null);
    });

    it('reads a fill-in-the-blank whole, with the hidden word back in its place', () => {
        const cloze = card({prompt: 'Il gatto […] il pesce', answer: 'mangia (El gato come)'});
        assert.equal(spokenText(cloze, false), null);
        assert.equal(spokenText(cloze, true), 'Il gatto mangia il pesce');
    });

    it('fills several holes in order, and falls back to all the words in the first when they do not match', () => {
        assert.equal(spokenText(card({prompt: 'Il […] […] il pesce', answer: 'gatto mangia'}), true), 'Il gatto mangia il pesce');
        assert.equal(spokenText(card({prompt: 'Il […] il pesce', answer: 'gatto mangia'}), true), 'Il gatto mangia il pesce');
        assert.equal(spokenText(card({prompt: 'Il […] il pesce', answer: null}), true), null);
        assert.equal(spokenText(card({prompt: '[…] piove, […] a casa', answer: 'Dato che resto'}), true), 'Dato che resto');
    });
});

describe('voices', () => {
    const voice = (lang: string, localService: boolean) => ({lang, localService, default: false, name: lang}) as SpeechSynthesisVoice;
    afterEach(() => vi.unstubAllGlobals());

    it('only uses the ones that work inside the computer', () => {
        const said: SpeechSynthesisUtterance[] = [];
        vi.stubGlobal('SpeechSynthesisUtterance', class { constructor(readonly text: string) {} });
        vi.stubGlobal('speechSynthesis', {getVoices: () => [voice('it-IT', false), voice('fr-FR', false), voice('fr_CA', true)], cancel: () => undefined, speak: (u: SpeechSynthesisUtterance) => said.push(u)});
        assert.equal(canSpeak('it'), false); // there is one, but it would send the text to somebody
        speak('ciao', 'it');
        assert.equal(said.length, 0);
        assert.equal(canSpeak('fr'), true);
        speak('bonjour', 'fr');
        assert.equal(said[0].voice?.lang, 'fr_CA');
    });
});
