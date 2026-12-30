import {useEffect, useState} from 'react';
import {Link, NavLink, Outlet, useLocation} from 'react-router-dom';
import {ShowcaseBanner, ShowcaseGate} from './ShowcaseGate';
import {SHOWCASE} from '../lib/showcase';
import {useApp} from '../context/AppContext';
import {Icon, Sprite} from './Icon';
import {Palette, openPalette} from './Palette';
import {Shortcuts} from './Shortcuts';
import {Tour} from './Tour';
import {toggleTheme} from '../lib/theme';
import {burst, initSpotlight, rain} from '../lib/fx';
import {rapidClicks} from '../lib/fun';
import {GLYPHS, Scene, sceneFor} from '../fun/Scene';
import {initMagnetic, initRipple, useKonami} from '../fun/effects';
import {FlagBar} from '../fun/FlagBar';
import {useToast} from '../context/Toasts';

/** The frame around every page: skip link, navigation, the flag of the language being studied, and the global dialogs. */
export function Layout() {
    const {t, languages, scope, languageName, setScope, onboarded} = useApp();
    const {pathname, hash} = useLocation();
    const fresh = !onboarded || languages.length === 0;
    const welcome = pathname === '/welcome' || pathname === '/offline' || (fresh && !SHOWCASE && (pathname === '/' || pathname === '/landing'));
    const toast = useToast();
    const [announcement, setAnnouncement] = useState('');

    useEffect(() => {
        initSpotlight();
        const stops = [initMagnetic(), initRipple()];
        return () => stops.forEach((stop) => stop());
    }, []);

    // ↑ ↑ ↓ ↓ ← → ← → B A: a little rain of confetti, and the logo spins
    useKonami(() => {
        const mark = document.querySelector('.brand-mark');
        mark?.classList.add('spin');
        setTimeout(() => mark?.classList.remove('spin'), 1500);
        toast(t('egg.konami'), {timeout: 4200});
        for (let i = 0; i < 16; i++) setTimeout(() => burst(Math.random() * innerWidth, -10, {kind: 'confetti', count: 7}), i * 130);
    });

    // Ten quick clicks on a quiet part of the page: it rains the page's own glyphs
    const scene = sceneFor(pathname);
    useEffect(() => {
        let clicks: number[] = [];
        const onClick = (event: MouseEvent) => {
            const target = event.target as Element | null;
            if (!target || target.closest('a, button, input, select, textarea, label, summary, dialog, svg.pet, [contenteditable], .card, .entry, .study-card, .chart, .topbar')) return;
            const next = rapidClicks(clicks, performance.now(), 10, 6000);
            clicks = next.times;
            if (next.fired) {
                toast(t('egg.rain'), {timeout: 3200});
                rain(GLYPHS[scene], 30);
            }
        };
        document.addEventListener('click', onClick);
        return () => document.removeEventListener('click', onClick);
    }, [scene, t, toast]);

    // A single-page app has no page load to tell a screen reader something new is on screen: say it, and start at the top
    useEffect(() => {
        let id = hash.slice(1);
        try {
            id = decodeURIComponent(id);
        } catch {
            // a hand-typed or cut-off address: look for it as written
        }
        const target = id ? document.getElementById(id) : null;
        if (target) target.scrollIntoView({behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start'}); // a link to a section (#install)
        else window.scrollTo(0, 0);
        const timer = setTimeout(() => setAnnouncement(document.title), 60);
        return () => clearTimeout(timer);
    }, [pathname, hash]);

    const link = (to: string, icon: string, label: string, end = false) => (
        <li key={to}>
            <NavLink to={to} end={end} viewTransition title={label}><Icon name={icon} /><span>{label}</span></NavLink>
        </li>
    );

    return (
        <>
            <Sprite />
            {SHOWCASE && <><ShowcaseBanner /><ShowcaseGate /></>}
            <header className="topbar">
                <a className="skip-link" href="#main" onClick={(event) => {
                    event.preventDefault(); // it is not another page: a review in progress must not start again
                    document.getElementById('main')?.focus();
                }}>{t('nav.skip')}</a>
                <nav className="nav" aria-label={t('nav.main')}>
                    <Link className="brand" to="/" viewTransition aria-label={t('nav.brand')}>
                        <svg className="brand-mark" width="37" height="44" aria-hidden="true" focusable="false"><use href="#brand-mark" /></svg>
                        <span>{t('app.name')}</span>
                    </Link>
                    {!welcome && (
                        <ul className="nav-links">
                            {link('/', 'home', t('nav.home'), true)}
                            {link('/session', 'play', t('nav.session'))}
                            {link('/entries', 'list', t('nav.entries'))}
                            {link('/stats', 'chart', t('nav.stats'))}
                            {link('/import', 'upload', t('nav.import'))}
                        </ul>
                    )}
                    <div className="nav-tools">
                        {!welcome && (
                            <select className="scope-select" data-scope hidden={languages.length < 2} aria-label={t('nav.scope')} value={scope ?? ''}
                                    onChange={(event) => void setScope(event.target.value || null)}>
                                <option value="">{t('nav.scopeAll')}</option>
                                {languages.map((language) => <option key={language.code} value={language.code}>{languageName(language.code)}</option>)}
                            </select>
                        )}
                        {!welcome && (
                            <button type="button" className="palette-trigger" data-open-palette onClick={openPalette}>
                                <Icon name="search" />
                                <span>{t('nav.search')}</span>
                                <kbd>Ctrl K</kbd>
                            </button>
                        )}
                        {!welcome && (
                            <NavLink className="icon-btn" to="/settings" viewTransition aria-label={t('nav.settings')} title={t('nav.settings')}>
                                <Icon name="gear" />
                            </NavLink>
                        )}
                        <button type="button" className="icon-btn" data-toggle-theme aria-label={t('nav.theme')} title={t('nav.theme')} onClick={(event) => {
                            const box = event.currentTarget.getBoundingClientRect();
                            toggleTheme({x: box.left + box.width / 2, y: box.top + box.height / 2});
                        }}>
                            <Icon name="sun" className="theme-sun" />
                            <Icon name="moon" className="theme-moon" />
                        </button>
                    </div>
                </nav>
                <FlagBar />
            </header>
            <Scene key={scene} kind={scene} />
            <Outlet />
            <p className="sr-only" role="status">{announcement}</p>
            <Palette />
            <Shortcuts />
            {!welcome && !SHOWCASE && <Tour />}
        </>
    );
}
