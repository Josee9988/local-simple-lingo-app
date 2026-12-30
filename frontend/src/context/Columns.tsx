import {createContext, useCallback, useContext, useMemo, useState, type ReactNode} from 'react';

/**
 * Which language sits on the left. The stored data never changes (front = the language being studied, back =
 * the learner's own); this is only how lists and forms are laid out. Kept in localStorage so every page agrees.
 */
const KEY = 'simplelingo.swapColumns';

interface ColumnsValue {
    swapped: boolean;
    toggle: () => void;
    /** Sides in display order. */
    sides: ['front', 'back'] | ['back', 'front'];
}

const Context = createContext<ColumnsValue | null>(null);

const stored = () => {
    try {
        return localStorage.getItem(KEY) === '1';
    } catch {
        return false;
    }
};

export function ColumnsProvider({children}: {children: ReactNode}) {
    const [swapped, setSwapped] = useState(stored);
    const toggle = useCallback(() => setSwapped((current) => {
        try {
            localStorage.setItem(KEY, current ? '0' : '1');
        } catch {
            // the choice just lasts for this visit
        }
        return !current;
    }), []);
    const value = useMemo<ColumnsValue>(() => ({swapped, toggle, sides: swapped ? ['back', 'front'] : ['front', 'back']}), [swapped, toggle]);
    return <Context.Provider value={value}>{children}</Context.Provider>;
}

export function useColumns(): ColumnsValue {
    const value = useContext(Context);
    if (!value) throw new Error('useColumns needs a <ColumnsProvider>');
    return value;
}
