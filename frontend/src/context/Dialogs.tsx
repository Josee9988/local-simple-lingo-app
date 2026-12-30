import {createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode} from 'react';
import {useApp} from './AppContext';

interface ConfirmOptions {
    title: string;
    message: string;
    confirm?: string;
    danger?: boolean;
}
type Confirm = (options: ConfirmOptions) => Promise<boolean>;

const Context = createContext<Confirm | null>(null);

/** Styled replacement for `window.confirm`: resolves true when the learner confirms. */
export function DialogProvider({children}: {children: ReactNode}) {
    const [request, setRequest] = useState<(ConfirmOptions & {resolve: (ok: boolean) => void}) | null>(null);
    const confirm = useCallback<Confirm>((options) => new Promise((resolve) => setRequest({...options, resolve})), []);
    const value = useMemo(() => confirm, [confirm]);
    return (
        <Context.Provider value={value}>
            {children}
            {request && <ConfirmDialog request={request} onClose={() => setRequest(null)} />}
        </Context.Provider>
    );
}

function ConfirmDialog({request, onClose}: {request: ConfirmOptions & {resolve: (ok: boolean) => void}; onClose: () => void}) {
    const {t} = useApp();
    const dialog = useRef<HTMLDialogElement>(null);
    const cancel = useRef<HTMLButtonElement>(null);
    const ok = useRef<HTMLButtonElement>(null);

    useEffect(() => {
        dialog.current?.showModal();
        (request.danger ? cancel : ok).current?.focus();
    }, [request.danger]);

    return (
        <dialog ref={dialog} aria-label={request.title} onClose={() => {
            request.resolve(dialog.current?.returnValue === 'ok');
            onClose();
        }}>
            <form method="dialog" className="dialog-body">
                <h2>{request.title}</h2>
                <p className="muted">{request.message}</p>
                <div className="dialog-actions">
                    <button ref={cancel} className="btn btn-ghost" type="submit" value="cancel">{t('common.cancel')}</button>
                    <button ref={ok} className={`btn ${request.danger ? 'btn-danger' : 'btn-primary'}`} type="submit" value="ok">
                        {request.confirm ?? t('common.continue')}
                    </button>
                </div>
            </form>
        </dialog>
    );
}

export function useConfirm(): Confirm {
    const confirm = useContext(Context);
    if (!confirm) throw new Error('useConfirm needs a <DialogProvider>');
    return confirm;
}
