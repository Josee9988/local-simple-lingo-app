import {createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode} from 'react';
import {useApp} from './AppContext';
import {useToast} from './Toasts';

/**
 * Installing SimpleLingo as an app (a PWA). Browsers that support it hand us an install prompt; we keep it until
 * the learner asks, so there are no pop-ups out of the blue.
 */
interface BeforeInstallPromptEvent extends Event {
    prompt: () => Promise<void> | void;
    userChoice: Promise<{outcome: 'accepted' | 'dismissed'}>;
}

interface InstallValue {
    canInstall: boolean;
    installed: boolean;
    install: () => Promise<boolean>;
}

const Context = createContext<InstallValue | null>(null);

const isInstalled = () => matchMedia('(display-mode: standalone)').matches || matchMedia('(display-mode: minimal-ui)').matches
    || (navigator as Navigator & {standalone?: boolean}).standalone === true;

export function InstallProvider({children}: {children: ReactNode}) {
    const {t} = useApp();
    const toast = useToast();
    const [prompt, setPrompt] = useState<BeforeInstallPromptEvent | null>(null);
    const [installed, setInstalled] = useState(isInstalled);
    const promptRef = useRef<BeforeInstallPromptEvent | null>(null);
    promptRef.current = prompt;

    useEffect(() => {
        const onPrompt = (event: Event) => {
            event.preventDefault();
            setPrompt(event as BeforeInstallPromptEvent);
        };
        const onInstalled = () => {
            setPrompt(null);
            setInstalled(true);
            toast(t('install.done'));
        };
        addEventListener('beforeinstallprompt', onPrompt);
        addEventListener('appinstalled', onInstalled);
        return () => {
            removeEventListener('beforeinstallprompt', onPrompt);
            removeEventListener('appinstalled', onInstalled);
        };
    }, [t, toast]);

    const install = useCallback(async () => {
        const current = promptRef.current;
        if (!current) return false;
        setPrompt(null); // a prompt can be used once
        await current.prompt();
        const {outcome} = await current.userChoice;
        return outcome === 'accepted';
    }, []);

    const value = useMemo(() => ({canInstall: prompt !== null, installed, install}), [prompt, installed, install]);
    return <Context.Provider value={value}>{children}</Context.Provider>;
}

export function useInstall(): InstallValue {
    const value = useContext(Context);
    if (!value) throw new Error('useInstall needs an <InstallProvider>');
    return value;
}
