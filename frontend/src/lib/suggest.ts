import {useSyncExternalStore} from 'react';

/** Whether translations are suggested while typing. On unless the learner turned it off; kept in this browser. */
const KEY = 'simplelingo.suggest';
const EVENT = 'suggest-changed';

export function suggestionsOn(): boolean {
    try {
        return localStorage.getItem(KEY) !== '0';
    } catch {
        return true;
    }
}

export function setSuggestionsOn(on: boolean): void {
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
    return () => {
        removeEventListener(EVENT, listener);
        removeEventListener('storage', listener);
    };
};

export const useSuggestions = () => useSyncExternalStore(subscribe, suggestionsOn);
