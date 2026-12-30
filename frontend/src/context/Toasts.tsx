import {createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode} from 'react';
import {Icon} from '../components/Icon';
import {isBlockedText} from '../lib/showcase';

type Kind = 'ok' | 'error' | 'info';
/** Something to do about the message, as a button inside it. */
interface Action {
    label: string;
    run: () => void;
}
interface ToastItem {
    id: number;
    message: string;
    kind: Kind;
    action?: Action;
    leaving: boolean;
}
type Show = (message: string, options?: {kind?: Kind; timeout?: number; action?: Action}) => void;

const ICONS: Record<Kind, string> = {ok: 'check', error: 'x', info: 'sparkle'};

const Context = createContext<Show | null>(null);

/** Short messages at the bottom of the screen (announced politely to screen readers). */
export function ToastProvider({children}: {children: ReactNode}) {
    const [items, setItems] = useState<ToastItem[]>([]);
    const next = useRef(1);

    const show = useCallback<Show>((message, {kind = 'ok', timeout = 3200, action} = {}) => {
        if (kind === 'error' && isBlockedText(message)) return; // the demo has already said it
        const id = next.current++;
        setItems((list) => [...list, {id, message, kind, action, leaving: false}]);
        setTimeout(() => setItems((list) => list.map((item) => (item.id === id ? {...item, leaving: true} : item))), timeout);
        setTimeout(() => setItems((list) => list.filter((item) => item.id !== id)), timeout + 320);
    }, []);

    const value = useMemo(() => show, [show]);
    return (
        <Context.Provider value={value}>
            {children}
            <div className="toasts" role="status" aria-live="polite">
                {items.map((item) => (
                    <div key={item.id} className={`toast${item.kind === 'ok' ? '' : ` ${item.kind}`}${item.leaving ? ' out' : ''}`}>
                        <Icon name={ICONS[item.kind]} />
                        <span>{item.message}</span>
                        {item.action && <button type="button" className="btn toast-action" onClick={item.action.run}>{item.action.label}</button>}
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
