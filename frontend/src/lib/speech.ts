import {useSyncExternalStore} from 'react';
import type {StudyCard} from './types';

/**
 * Pronunciation with the voices the computer already has (the browser's speech synthesis: free and offline). Some browsers
 * add voices of their own that work by sending the text to a server: those are never used. The studied language is the side that gets read: the front of a card asked forward, the answer of one asked backwards.
 */
const KEY = 'simplelingo.speak';
const EVENT = 'speak-changed';

const synthesis = (): SpeechSynthesis | null => (typeof speechSynthesis === 'undefined' ? null : speechSynthesis);

/** Does this computer have a voice for the language? (Voices load a moment after the page does.) */
export function canSpeak(language: string): boolean {
    return voiceFor(language) !== undefined;
}

function voiceFor(language: string): SpeechSynthesisVoice | undefined {
    const voices = (synthesis()?.getVoices() ?? []).filter((voice) => voice.localService !== false && voice.lang.toLowerCase().split(/[-_]/)[0] === language.toLowerCase());
    return voices.find((voice) => voice.default) ?? voices[0];
}

export function stopSpeaking(): void {
    synthesis()?.cancel();
}

export function speak(text: string, language: string): void {
    const synth = synthesis();
    const voice = voiceFor(language);
    if (!synth || !voice || !text.trim()) return;
    synth.cancel();
    const utterance = new SpeechSynthesisUtterance(text);
    utterance.voice = voice;
    utterance.lang = voice.lang;
    utterance.rate = 0.9;
    synth.speak(utterance);
}

/** Reads automatically when a card comes up, if the learner asked for it (kept in this browser). */
export function autoSpeak(): boolean {
    try {
        return localStorage.getItem(KEY) === '1';
    } catch {
        return false;
    }
}

export function setAutoSpeak(on: boolean): void {
    try {
        localStorage.setItem(KEY, on ? '1' : '0');
    } catch {
        // the choice just lasts for this visit
    }
    dispatchEvent(new Event(EVENT));
}

const subscribe = (listener: () => void) => {
    addEventListener(EVENT, listener);
    addEventListener('storage', listener);
    synthesis()?.addEventListener?.('voiceschanged', listener);
    return () => {
        removeEventListener(EVENT, listener);
        removeEventListener('storage', listener);
        synthesis()?.removeEventListener?.('voiceschanged', listener);
    };
};

export const useAutoSpeak = () => useSyncExternalStore(subscribe, autoSpeak);

/** Whether the voices of the language are there, kept up to date while they load. */
export const useVoice = (language: string | undefined) => useSyncExternalStore(subscribe, () => (language ? canSpeak(language) : false));

/** The hole in a fill-in-the-blank, as the server writes it. */
export const HOLE = '[…]';

/**
 * What to read of a card in the studied language, or null when there is nothing to read yet (the answer side before it is
 * revealed). A fill-in-the-blank is read whole: its hole filled with the hidden words.
 */
export function spokenText(card: StudyCard, revealed: boolean): string | null {
    if (card.type === 'IMAGE') return null;
    const cloze = card.prompt.includes(HOLE);
    if (cloze) {
        if (!revealed || !card.answer) return null;
        const words = card.answer.replace(/\s*\([^)]*\)\s*$/, '').split(/\s+/).filter(Boolean);
        const holes = card.prompt.split(HOLE).length - 1;
        if (words.length === holes) {
            let at = 0;
            return card.prompt.replace(/\[…]/g, () => words[at++]);
        }
        // several words in one hole; with several holes there is no telling which go where, so only they are read
        return holes === 1 ? card.prompt.replace(HOLE, () => words.join(' ')) : words.join(' ');
    }
    if (card.direction === 'FORWARD') return card.prompt;
    return revealed ? card.answer : null;
}
