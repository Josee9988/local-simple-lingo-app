import {useSyncExternalStore} from 'react';

/** The short guided tour of the first visit: shown once, replayable from Settings. */
const KEY = 'simplelingo.tour';
const EVENT = 'tour-changed';

export function tourDone(): boolean {
    try {
        return localStorage.getItem(KEY) === 'done';
    } catch {
        return true; // without storage it would come back every time
    }
}

export function finishTour(): void {
    try {
        localStorage.setItem(KEY, 'done');
    } catch {
        // nothing to remember it with
    }
    dispatchEvent(new Event(EVENT));
}

export function restartTour(): void {
    try {
        localStorage.removeItem(KEY);
    } catch {
        // nothing to forget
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

export const useTourDone = () => useSyncExternalStore(subscribe, tourDone);
