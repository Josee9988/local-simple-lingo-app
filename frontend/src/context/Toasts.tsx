import {createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode} from 'react';
import {Icon} from '../components/Icon';

interface ToastItem {
    id: number;
    message: string;
    kind: 'ok' | 'error';
    leaving: boolean;
}
type Show = (message: string, options?: {kind?: 'ok' | 'error'; timeout?: number}) => void;

const Context = createContext<Show | null>(null);

/** Short messages at the bottom of the screen (announced politely to screen readers). */
export function ToastProvider({children}: {children: ReactNode}) {
    const [items, setItems] = useState<ToastItem[]>([]);
    const next = useRef(1);

    const show = useCallback<Show>((message, {kind = 'ok', timeout = 3200} = {}) => {
        const id = next.current++;
        setItems((list) => [...list, {id, message, kind, leaving: false}]);
        setTimeout(() => setItems((list) => list.map((item) => (item.id === id ? {...item, leaving: true} : item))), timeout);
        setTimeout(() => setItems((list) => list.filter((item) => item.id !== id)), timeout + 320);
    }, []);

    const value = useMemo(() => show, [show]);
    return (
        <Context.Provider value={value}>
            {children}
            <div className="toasts" role="status" aria-live="polite">
                {items.map((item) => (
                    <div key={item.id} className={`toast${item.kind === 'error' ? ' error' : ''}${item.leaving ? ' out' : ''}`}>
                        <Icon name={item.kind === 'error' ? 'x' : 'check'} />
                        <span>{item.message}</span>
                    </div>
                ))}
            </div>
        </Context.Provider>
    );
}

export function useToast(): Show {
    const show = useContext(Context);
    if (!show) throw new Error('useToast needs a <ToastProvider>');
    return show;
}
