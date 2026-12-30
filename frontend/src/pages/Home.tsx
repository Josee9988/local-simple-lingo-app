import {useEffect, useMemo, useRef, useState, type MouseEvent} from 'react';
import {Pet} from '../fun/Pet';
import {Link, useNavigate} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {PairForm} from '../components/PairForm';
import {Ring, rise, useCountUp, usePageMeta} from '../components/ui';
import {useTilt} from '../fun/effects';
import {burst, burstFrom} from '../lib/fx';
import {useToast} from '../context/Toasts';
import {useApp} from '../context/AppContext';
import {useInstall} from '../context/Install';
import {api, queryString} from '../lib/api';
import {dueLabel} from '../lib/format';
import {dialogOpen, isTyping} from '../lib/text';
import {highest, pickTip} from '../lib/tips';
import type {Entry, Overview} from '../lib/types';

function Stat({value, label, index}: {value: number; label: string; index: number}) {
    const [replay, setReplay] = useState(0);
    const last = useRef(0);
    const text = useCountUp(value, {replay});
    const tilt = useTilt<HTMLDivElement>(8);
    // hovering a tile counts its number up again (not more than once every couple of seconds)
    const again = () => {
        if (Date.now() - last.current > 2200) {
            last.current = Date.now();
            setReplay((n) => n + 1);
        }
    };
    return <div ref={tilt} onPointerEnter={again} className="card glow stat tilt rise" style={rise(index)}><strong data-count>{text}</strong><span>{label}</span></div>;
}

/** Today: what is waiting, one click to start, and a place to jot something down. */
export function Home() {
    usePageMeta('home');
    const {t, tn, scope, languages, levelOf} = useApp();
    const toast = useToast();
    const tiltRing = useTilt<HTMLDivElement>(10);
    const taps = useRef({count: 0, first: 0});
    const {canInstall, install} = useInstall();
    const navigate = useNavigate();
    const [overview, setOverview] = useState<Overview | null>(null);
    const [message, setMessage] = useState<{text: string; error: boolean}>({text: '', error: false});

    const load = () => api.get<Overview>(`/api/overview${queryString({language: scope})}`).then(setOverview).catch(() => undefined);
    useEffect(() => {
        void load();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [scope, languages.length]);

    // Enter starts the session from anywhere on the page (unless you are typing in the quick-add form).
    const canStart = overview !== null && overview.total > 0;
    useEffect(() => {
        const onKey = (event: KeyboardEvent) => {
            const target = event.target as HTMLElement;
            const control = ['BUTTON', 'A'].includes(target.tagName);
            if (event.defaultPrevented) return; // someone else used this key, e.g. Enter in the command palette
            if (event.key === 'Enter' && !event.repeat && canStart && !isTyping() && !control && !dialogOpen() && !event.ctrlKey && !event.metaKey) navigate('/session', {viewTransition: true});
        };
        document.addEventListener('keydown', onKey);
        return () => document.removeEventListener('keydown', onKey);
    }, [canStart, navigate]);

    const tip = useMemo(() => {
        if (languages.length === 0) return null;
        const levels = scope ? [levelOf(scope)] : languages.map((l) => l.level);
        return t(pickTip(highest(levels)).key);
    }, [languages, scope, levelOf, t]);

    if (!overview) {
        return <main className="page" id="main" tabIndex={-1} aria-busy="true"><div className="skeleton" style={{height: '22rem', marginTop: '2rem'}} /></main>;
    }

    const empty = overview.total === 0;
    const done = overview.pending === 0 && overview.reviewedToday > 0;
    const nextDue = overview.pending === 0 && overview.nextDueAt ? t('home.nextDue', dueLabel(overview.nextDueAt, 'REVIEW', t)) : null;

    /** Tap the ring: it celebrates. Five quick taps and it really does. */
    const celebrate = (event: MouseEvent<HTMLDivElement>) => {
        const box = event.currentTarget.getBoundingClientRect();
        const x = box.left + box.width / 2;
        const y = box.top + box.height / 2;
        event.currentTarget.animate({scale: [1, 1.14, 0.96, 1]}, {duration: 620, easing: 'cubic-bezier(.3, .7, .4, 1)'});
        burst(x, y, overview && overview.pending === 0 ? {kind: 'confetti', count: 56} : {kind: 'spark', count: 16});
        const now = performance.now();
        if (now - taps.current.first > 5000) taps.current = {count: 0, first: now};
        if (++taps.current.count === 5) {
            toast(t('egg.ring'));
            for (let i = 0; i < 4; i++) setTimeout(() => burst(x + (Math.random() - 0.5) * 360, y - 40 - Math.random() * 120, {kind: 'spark', count: 22}), i * 180);
        }
    };

    const quickAdd = async (front: string, back: string, language: string | null) => {
        try {
            const entry = await api.post<Entry>('/api/entries', {front, back, language});
            setMessage({text: t('form.savedAs', t(entry.type === 'CARD' ? 'type.card' : 'type.note'), entry.front), error: false});
            void load();
            return true;
        } catch (error) {
            setMessage({text: (error as Error).message, error: true});
            return false;
        }
    };

    return (
        <main className="page" id="main" tabIndex={-1}>
            {empty ? (
                <section className="hero" aria-labelledby="empty-title">
                    <Pet kind="sun" className="hero-pet" />
                    <p className="eyebrow rise">{t('home.eyebrow')}</p>
                    <h1 id="empty-title" className="rise" style={rise(1)}>{t('home.empty.title')}</h1>
                    <p className="muted rise" style={{...rise(2), maxWidth: '34rem'}}>{t('home.empty.text')}</p>
                    <div className="hero-actions rise" style={rise(3)}>
                        <Link className="btn btn-primary btn-xl" to="/entries" viewTransition><Icon name="list" /> <span>{t('home.empty.write')}</span></Link>
                        <Link className="btn btn-xl" to="/import" viewTransition><Icon name="upload" /> <span>{t('home.empty.import')}</span></Link>
                        <Link className="btn btn-xl" to="/entries" viewTransition><Icon name="sparkle" /> <span>{t('home.empty.photo')}</span></Link>
                    </div>
                    <p className="muted small rise" style={rise(4)}><span>{t('home.empty.or')}</span> <Link to="/settings#starter" viewTransition>{t('packs.title')}</Link></p>
                </section>
            ) : (
                <section className="hero" aria-labelledby="home-title">
                    <Pet kind="sun" className="hero-pet" />
                    <p className="eyebrow rise">{t('home.eyebrow')}</p>
                    <div ref={tiltRing} className={`ring-stage tilt rise${done ? ' is-done' : ''}`} style={rise(1)} onClick={celebrate}>
                        <Ring id="ring" fraction={overview.progress} good={done} label={t('home.ringLabel', overview.reviewedToday, overview.pending)}>
                            <div className="ring-label" aria-hidden="true">
                                {overview.pending > 0
                                    ? <><strong className="num"><RingNumber value={overview.pending} /></strong><span>{tn('home.pending', overview.pending)}</span></>
                                    : overview.reviewedToday > 0
                                        ? <strong className="done-word">{Array.from(t('home.upToDate')).map((letter, k) => <span key={k} style={{'--k': k} as React.CSSProperties}>{letter}</span>)}</strong>
                                        : <strong>0</strong>}
                            </div>
                        </Ring>
                        <span className="ring-comet" aria-hidden="true" />
                    </div>
                    <h1 id="home-title" className="rise" style={rise(2)}>
                        {overview.pending > 0 ? t('home.headline') : overview.reviewedToday > 0 ? t('home.headlineDone') : t('home.headlineNone')}
                    </h1>
                    <p className="muted rise" style={rise(3)}>{overview.pending > 0 ? t('home.sub', overview.due, overview.newAvailable) : t('home.subNone')}</p>
                    {nextDue && <p className="chip rise" id="next-due" style={rise(3)}>{nextDue}</p>}
                    <div className="hero-actions rise" style={rise(4)}>
                        <Link className="btn btn-primary btn-xl" id="start" data-magnetic to="/session" viewTransition>
                            <Icon name="play" /> <span>{t('home.start')}</span> <kbd>Enter</kbd>
                        </Link>
                        {overview.failed > 0 && (
                            <Link className="btn btn-xl" to="/session?mode=failed" viewTransition>
                                <Icon name="target" /> <span>{t('home.practiceFailed')}</span> <span className="chip bad">{overview.failed}</span>
                            </Link>
                        )}
                    </div>
                    {overview.pending === 0 && (
                        <Link className="btn btn-ghost rise" id="home-more-packs" style={rise(5)} to="/settings#starter" viewTransition><Icon name="sparkle" /> <span>{t('session.morePacks')}</span></Link>
                    )}
                    {canInstall && (
                        <button type="button" className="btn btn-ghost rise" style={rise(5)} data-install onClick={() => void install()}>
                            <Icon name="download" /> <span>{t('install.button')}</span>
                        </button>
                    )}
                    {overview.streak > 0 && (
                        <p className="chip streak rise" style={rise(5)} onClick={(event) => burstFrom(event.currentTarget, {kind: 'spark', count: 14})}><Icon name="flame" /><span>{tn('home.streak', overview.streak)}</span></p>
                    )}
                    <GoalStrip overview={overview} />
                </section>
            )}

            {!empty && (
                <section className="stats-grid" aria-label={t('stats.summary')}>
                    <Stat value={overview.total} label={t('home.stat.entries')} index={4} />
                    <Stat value={overview.newCards} label={t('home.stat.new')} index={5} />
                    <Stat value={overview.learning} label={t('home.stat.learning')} index={6} />
                    <Stat value={overview.graduated} label={t('home.stat.graduated')} index={7} />
                </section>
            )}

            <section className="card glow rise" style={rise(8)} aria-labelledby="quick-title">
                <h2 id="quick-title">{t('home.quickAdd')}</h2>
                <PairForm formId="quick-add" frontId="quick-front" backId="quick-back" draftKey="quick-add" required onAdd={quickAdd} />
                <p id="quick-msg" className={`hint${message.error ? ' error' : ''}`} role="status">{message.text || t('form.hint')}</p>
            </section>

            {tip && <p id="tip" className="center small muted rise" style={{...rise(9), marginTop: '1.4rem'}}>{`${t('home.tip')}: ${tip}`}</p>}
        </main>
    );
}

/** Seconds a card takes when nothing was timed yet. */
const DEFAULT_SECONDS = 8;
/** The daily quiz never has more cards than this (see simplelingo.session.max-cards). */
const QUIZ_CARDS = 12;

/** Today's goal as a bar, how long what is waiting should take, and the streak freezes in hand. */
function GoalStrip({overview}: {overview: Overview}) {
    const {t, tn} = useApp();
    const reached = overview.reviewedToday >= overview.goal;
    const minutes = Math.max(1, Math.round((Math.min(overview.pending, QUIZ_CARDS) * (overview.avgSeconds ?? DEFAULT_SECONDS)) / 60));
    return (
        <div id="goal" className={`goal rise${reached ? ' reached' : ''}`} style={rise(5)}>
            <div className="goal-line">
                <span>{reached ? t('home.goal.done') : t('home.goal')}</span>
                <strong className="num">{overview.reviewedToday} / {overview.goal}</strong>
            </div>
            <div className="goal-bar" role="progressbar" aria-label={t('home.goal')} aria-valuemin={0} aria-valuemax={overview.goal} aria-valuenow={Math.min(overview.reviewedToday, overview.goal)}>
                <i style={{width: `${Math.min(100, (overview.reviewedToday / overview.goal) * 100)}%`}} />
            </div>
            <p className="goal-notes muted small">
                {overview.pending > 0 && <span id="estimate"><Icon name="clock" /> {t('home.estimate', minutes)}</span>}
                {overview.streakFreezes > 0 && <span id="freezes" title={t('home.freezes.hint')}><Icon name="shield" /> {tn('home.freezes', overview.streakFreezes)}</span>}
            </p>
        </div>
    );
}

function RingNumber({value}: {value: number}) {
    return <>{useCountUp(value)}</>;
}
