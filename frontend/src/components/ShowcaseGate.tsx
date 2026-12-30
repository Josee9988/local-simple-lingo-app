import {useEffect} from 'react';
import {Link, Navigate, useNavigate} from 'react-router-dom';
import {useApp} from '../context/AppContext';
import {useConfirm} from '../context/Dialogs';
import {BLOCKED_EVENT, notifyBlocked} from '../lib/showcase';

/** The strip at the top of the demo: this is not the real app, and where to find out how to install it. */
export function ShowcaseBanner() {
    const {t} = useApp();
    return (
        <p className="showcase-banner" role="note">
            <span>{t('showcase.banner')}</span> <Link to={{pathname: '/', hash: '#install'}}>{t('showcase.bannerLink')}</Link>
        </p>
    );
}

/**
 * Whenever the demo is asked for something that only the installed app can do (opening a section, saving anything), this pop-up
 * says so; accepting takes the visitor to the installation steps.
 */
export function ShowcaseGate() {
    const {t} = useApp();
    const confirm = useConfirm();
    const navigate = useNavigate();
    useEffect(() => {
        let open = false;
        const show = async () => {
            if (open) return;
            open = true;
            const ok = await confirm({title: t('showcase.title'), message: t('showcase.text'), confirm: t('showcase.accept')});
            open = false;
            if (ok) navigate({pathname: '/', hash: '#install'});
        };
        addEventListener(BLOCKED_EVENT, show);
        return () => removeEventListener(BLOCKED_EVENT, show);
    }, [confirm, navigate, t]);
    return null;
}

/** A section that only exists in the installed app: back to the landing, with the pop-up explaining why. */
export function ShowcaseBlocked() {
    useEffect(() => { notifyBlocked(); }, []);
    return <Navigate to="/" replace />;
}
