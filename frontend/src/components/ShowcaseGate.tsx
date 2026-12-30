import {useEffect} from 'react';
import {Link, useNavigate} from 'react-router-dom';
import {useApp} from '../context/AppContext';
import {useToast} from '../context/Toasts';
import {REPO} from '../lib/links';
import {BLOCKED_EVENT} from '../lib/showcase';

/** The strip at the very top of the demo: this is not the real app, and where to get it. */
export function ShowcaseBanner() {
    const {t} = useApp();
    return (
        <aside className="showcase-banner" aria-label={t('showcase.badge')}>
            <strong>{t('showcase.badge')}</strong> <span className="showcase-note">{t('showcase.banner')}</span>{' '}
            <a href={REPO} target="_blank" rel="noopener noreferrer">{t('showcase.repo')}</a>{' '}
            <Link to={{pathname: '/', hash: '#install'}}>{t('showcase.install')}</Link>
        </aside>
    );
}

const SHOWN_MS = 6000;

/** Whenever the demo is asked for something that only the installed app can do (saving, deleting, downloading), a short message says so. */
export function ShowcaseGate() {
    const {t} = useApp();
    const toast = useToast();
    const navigate = useNavigate();
    useEffect(() => {
        let until = 0;
        const show = () => {
            if (Date.now() < until) return; // it is still on screen
            until = Date.now() + SHOWN_MS;
            toast(t('showcase.blocked'), {kind: 'info', timeout: SHOWN_MS, action: {label: t('showcase.install'), run: () => navigate({pathname: '/', hash: '#install'})}});
        };
        addEventListener(BLOCKED_EVENT, show);
        return () => removeEventListener(BLOCKED_EVENT, show);
    }, [navigate, t, toast]);
    return null;
}
