import {usePageMeta} from '../components/ui';
import {Sprout} from '../fun/Sprout';
import {useApp} from '../context/AppContext';

/** Shown by the service worker when a page cannot be reached: needs no data, so it is always available. */
export function Offline() {
    usePageMeta('offline');
    const {t} = useApp();
    return (
        <main className="page" id="main" tabIndex={-1}>
            <section className="end-card" aria-labelledby="offline-title">
                <div className="empty-art mascot" aria-hidden="true"><Sprout mood="sad" /></div>
                <h1 id="offline-title" className="h1">{t('offline.title')}</h1>
                <p className="muted">{t('offline.text')}</p>
                <div className="end-actions">{/* a full load, not a client route: only the network can say whether the app is back */}
                    <a className="btn btn-primary" href="/session">{t('offline.retry')}</a></div>
            </section>
        </main>
    );
}
