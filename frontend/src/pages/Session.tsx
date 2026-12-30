import {useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore, type PointerEvent as ReactPointerEvent} from 'react';
import {Link, useLocation, useNavigate, useSearchParams} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {Ring, useCountUp, usePageMeta} from '../components/ui';
import {useApp} from '../context/AppContext';
import {useToast} from '../context/Toasts';
import {takeInitialBatch} from '../lib/boot';
import {animate, burstFrom, confetti} from '../lib/fx';
import {api} from '../lib/api';
import {checkMilestones, type Milestone} from '../lib/milestones';
import {HOLE, speak, spokenText, stopSpeaking, useAutoSpeak, useVoice} from '../lib/speech';
import {Sprout} from '../fun/Sprout';
import {Pet, type PetReaction} from '../fun/Pet';
import {dueLabel, formatNext} from '../lib/format';
import {SessionEngine, threeLevels, type Kind} from '../lib/session-engine';
import {HOME} from '../lib/showcase';
import {dialogOpen} from '../lib/text';
import type {Result, SessionMode, Stats, StudyCard} from '../lib/types';
import {Lightbox} from './entries/Dialogs';

const SWIPE = 110; // px to commit a swipe
const clamp = (value: number) => Math.max(0, Math.min(1, value));

const FLIGHT: Record<Kind, string> = {
    good: 'translate(125%, -8%) rotate(16deg)',
    bad: 'translate(-125%, -8%) rotate(-16deg)',
    hard: 'translate(0, 125%) scale(.92)',
    easy: 'translate(0, -135%) scale(.88)',
};
const INTERVAL = {STRUGGLED: 'struggled', HARD: 'hard', REMEMBERED: 'remembered', EASY: 'easy'} as const;

function modeOf(value: string | null): SessionMode {
    const upper = value?.toUpperCase();
    return upper === 'FAILED' || upper === 'PRACTICE' ? upper : 'SMART';
}

/** 95 seconds as "1:35", 40 as "0:40". */
function formatDuration(seconds: number): string {
    return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
}

function DonePercent({value}: {value: number}) {
    return <>{useCountUp(value, {suffix: ' %'})}</>;
}

/** The review: one card at a time, keyboard, swipe or buttons, and every answer saved the moment it is given. */
export function Session() {
    usePageMeta('session');
    const {t, tn, languageName, base, scope} = useApp();
    const toast = useToast();
    const navigate = useNavigate();
    const [params] = useSearchParams();
    const mode = modeOf(params.get('mode'));
    const size = params.get('size') ? Number(params.get('size')) : null;
    const tag = params.get('tag');

    const stage = useRef<HTMLDivElement>(null);
    const card = useRef<HTMLElement>(null);
    const typedInput = useRef<HTMLInputElement>(null);
    const moreButton = useRef<HTMLButtonElement>(null);
    const [typed, setTyped] = useState('');
    const [zoom, setZoom] = useState(false);
    const [reaction, setReaction] = useState<PetReaction>(null);
    const flight = useRef<(kind: Kind) => void>(() => undefined);
    const toastRef = useRef(toast);
    toastRef.current = toast;
    const tRef = useRef(t);
    tRef.current = t;

    // coming back to the same address ("practise what I fail" twice, for example) is another visit: another review
    const {key: visit} = useLocation();
    const engine = useMemo(() => {
        const batch = takeInitialBatch(mode, size); // taken in any case: it is only good for the first thing on screen
        return new SessionEngine({
        mode, size, language: scope, tag, initial: tag ? null : batch,
        onFly: (kind) => flight.current(kind),
        onError: (kind, message) => toastRef.current(tRef.current(kind === 'save' ? 'session.saveError' : 'session.checkError', message), {kind: 'error', timeout: kind === 'save' ? 6000 : 3200}),
        });
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [mode, size, scope, tag, visit]);
    useEffect(() => engine.run(), [engine]);
    const snap = useSyncExternalStore(engine.subscribe, engine.getSnapshot);

    const {phase} = snap;
    const current = snap.card;
    const onCard = ['prompt', 'revealed', 'typing', 'busy', 'feedback'].includes(phase);
    const three = current ? threeLevels(current) : false;
    const image = current?.type === 'IMAGE';
    const typing = current?.exercise === 'TYPING';
    /** A short card to reveal can also be answered by typing it (a long note or a photo cannot sensibly be). */
    const canType = !typing && Boolean(current?.answer) && (current?.type === 'CARD' || Boolean(current?.prompt.includes(HOLE)));
    const typingShown = typing || (canType && (phase === 'prompt' || snap.typedAttempt));

    // ---- pronunciation: the studied side, read with the computer's own voice ----
    const voice = useVoice(current?.language);
    const autoRead = useAutoSpeak();
    const spoken = current && onCard ? spokenText(current, snap.revealed) : null;
    useEffect(() => {
        if (autoRead && voice && spoken && current) speak(spoken, current.language);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [snap.cardKey, spoken, autoRead, voice]);

    useEffect(() => stopSpeaking, []); // leaving the review leaves the sentence too

    // ---- the end of a round: what you studied for, and any round number you just passed ----
    const [milestones, setMilestones] = useState<Milestone[]>([]);
    useEffect(() => {
        if (phase !== 'done') return;
        let live = true;
        void engine.settled().then(() => api.get<Stats>('/api/stats')).then( // with the last answer counted
            (stats) => {
            if (!live) return;
            const found = checkMilestones({streak: stats.streakDays, reviews: stats.totalReviews});
            setMilestones(found);
            if (found.length) setTimeout(() => confetti({count: 140}), 350);
        }).catch(() => undefined);
        return () => {
            live = false;
        };
    }, [phase, engine]);

    // ---- the card enters ----
    useLayoutEffect(() => {
        if (!snap.cardKey || !card.current) return;
        card.current.style.transform = '';
        card.current.querySelectorAll<HTMLElement>('.swipe-hint').forEach((hint) => { hint.style.opacity = '0'; });
        animate(card.current, [
            {opacity: 0, transform: 'translateY(30px) scale(.93) rotateX(10deg)'},
            {opacity: 1, transform: 'none'},
        ], {duration: 420, easing: 'cubic-bezier(.2,.9,.25,1.1)'});
        setTyped('');
    }, [snap.cardKey]);

    useEffect(() => {
        if (phase === 'typing') typedInput.current?.focus({preventScroll: true});
        if (phase === 'done') moreButton.current?.focus();
    }, [phase, snap.cardKey]);

    // ---- the old card flies off as a clone, so the next one can be answered immediately ----
    flight.current = (kind) => {
        setReaction((last) => ({kind, n: (last?.n ?? 0) + 1})); // the owl reacts to every answer
        const element = card.current;
        const host = stage.current;
        if (!element || !host) return;
        const ghost = element.cloneNode(true) as HTMLElement;
        ghost.removeAttribute('id');
        ghost.querySelectorAll('[id]').forEach((node) => node.removeAttribute('id'));
        ghost.classList.add('study-card--ghost');
        const box = element.getBoundingClientRect();
        const origin = host.getBoundingClientRect();
        Object.assign(ghost.style, {left: `${box.left - origin.left}px`, top: `${box.top - origin.top}px`, width: `${box.width}px`, height: `${box.height}px`});
        const from = element.style.transform || 'none';
        host.append(ghost);
        // each grade leaves its own little mark: leaves for remembered, stars for easy, a puff for a miss
        burstFrom(element, kind === 'good' ? {kind: 'leaf', count: 10} : kind === 'easy' ? {kind: 'spark', count: 16} : kind === 'hard' ? {kind: 'spark', count: 8} : {kind: 'poof', count: 8});
        animate(ghost, [{transform: from, opacity: 1}, {transform: FLIGHT[kind], opacity: 0}], {duration: 340, easing: 'cubic-bezier(.5,0,.9,.4)', fill: 'forwards'}).finished
            .catch(() => undefined)
            .finally(() => ghost.remove());
    };

    // ---- keyboard ----
    useEffect(() => {
        const onKey = (event: KeyboardEvent) => {
            if (event.ctrlKey || event.metaKey || event.altKey || event.isComposing || dialogOpen()) return;
            const key = event.key;
            if (key === 'Escape') { // Esc always leaves the review: every answer is already saved
                event.preventDefault();
                navigate(HOME, {viewTransition: true});
                return;
            }
            const target = event.target as HTMLElement | null;
            if (target?.id === 'typed') return; // the answer box handles its own keys
            if (event.repeat) return; // a key held down must not answer card after card
            // a control reached with Tab keeps its own keys: Enter on "No" is a no, never an "easy"
            if ((key === 'Enter' || key === ' ') && target?.closest?.('a, button, select, input, textarea, summary')) return;
            if (target?.closest?.('select, input, textarea')) return;
            const act = (fn: () => void) => { event.preventDefault(); fn(); };
            switch (engine.phase) {
                case 'prompt':
                    if (key === ' ' || key === 'Enter') act(() => engine.reveal());
                    else if (key.length === 1 && engine.currentCard && (engine.currentCard.type === 'CARD' || engine.currentCard.prompt.includes(HOLE)) && engine.currentCard.exercise !== 'TYPING' && engine.currentCard.answer) typedInput.current?.focus(); // just start typing: the letter lands in the box
                    break;
                case 'typing': // the box lost the focus (a click elsewhere): typing goes on where it was
                    if (key.length === 1 || key === 'Enter' || key === 'Backspace') typedInput.current?.focus();
                    break;
                case 'revealed': {
                    const levels = engine.isThreeLevels;
                    // Enter keeps the flow going: with the answer showing it passes the card as easy (notes and photos have no
                    // "easy", so for them it is the best grade). ↑ stays as an extra way to say easy.
                    if (key === 'Enter') act(() => engine.grade(levels ? 'REMEMBERED' : 'EASY'));
                    else if (key === 'ArrowRight' || key === (levels ? '3' : '2')) act(() => engine.grade('REMEMBERED'));
                    else if (key === 'ArrowLeft' || key === '1') act(() => engine.grade('STRUGGLED'));
                    else if (levels && (key === 'ArrowDown' || key === '2')) act(() => engine.grade('HARD'));
                    else if (!levels && (key === 'ArrowUp' || key === '3')) act(() => engine.grade('EASY'));
                    break;
                }
                case 'feedback':
                    if (key === 'Enter' || key === ' ') act(() => engine.continueAfterFeedback());
                    break;
                case 'done':
                    if (key === 'Enter') act(() => void engine.keepPracticing());
                    break;
                case 'empty':
                    if (key === 'Enter' && engine.getSnapshot().empty && !['PRACTICE', 'FAILED'].includes(engine.getSnapshot().empty!.mode)) act(() => void engine.practiceAnyway());
                    break;
                default:
            }
        };
        // a button used with the mouse does not keep the keyboard: Enter goes on with the review
        const onClick = (event: MouseEvent) => {
            if (event.detail > 0 && !dialogOpen()) (event.target as HTMLElement | null)?.closest?.<HTMLElement>('button')?.blur();
        };
        document.addEventListener('keydown', onKey);
        document.addEventListener('click', onClick);
        return () => {
            document.removeEventListener('keydown', onKey);
            document.removeEventListener('click', onClick);
        };
    }, [engine, navigate]);

    // ---- swipe ----
    const drag = useRef<{x: number; y: number; dx: number; dy: number; moved: boolean} | null>(null);
    const hint = (name: string) => card.current?.querySelector<HTMLElement>(`.swipe-hint.${name}`);
    const resetHints = () => card.current?.querySelectorAll<HTMLElement>('.swipe-hint').forEach((h) => { h.style.opacity = '0'; });

    const onPointerDown = (event: ReactPointerEvent<HTMLElement>) => {
        if (event.button !== 0 || !event.isPrimary) return; // the right button opens a menu, and a second finger is not a swipe
        if (!['prompt', 'revealed'].includes(engine.phase) || (event.target as HTMLElement).closest('input, button')) return;
        drag.current = {x: event.clientX, y: event.clientY, dx: 0, dy: 0, moved: false};
        event.currentTarget.setPointerCapture(event.pointerId);
    };
    const onPointerMove = (event: ReactPointerEvent<HTMLElement>) => {
        const d = drag.current;
        if (!d || !card.current) return;
        d.dx = event.clientX - d.x;
        d.dy = event.clientY - d.y;
        d.moved ||= Math.hypot(d.dx, d.dy) > 8;
        if (!d.moved || engine.phase !== 'revealed') return;
        const levels = engine.isThreeLevels;
        card.current.style.transform = `translate(${d.dx}px, ${d.dy * 0.45}px) rotate(${d.dx / 24}deg)`;
        hint('right')!.style.opacity = String(clamp(d.dx / SWIPE));
        hint('left')!.style.opacity = String(clamp(-d.dx / SWIPE));
        hint('up')!.style.opacity = levels ? '0' : String(clamp(-d.dy / SWIPE - Math.abs(d.dx) / 300));
        hint('down')!.style.opacity = levels ? String(clamp(d.dy / SWIPE - Math.abs(d.dx) / 300)) : '0';
    };
    /** The system took the gesture for itself (a scroll, a call): nothing was answered. */
    const onPointerCancel = () => {
        drag.current = null;
        if (card.current) card.current.style.transform = '';
        resetHints();
    };
    const onPointerEnd = () => {
        const d = drag.current;
        if (!d) return;
        drag.current = null;
        if (!d.moved) {
            if (engine.phase === 'prompt') engine.reveal();
            return;
        }
        if (engine.phase !== 'revealed' || !card.current) return;
        const levels = engine.isThreeLevels;
        const vertical = Math.abs(d.dy) > Math.abs(d.dx);
        if (vertical && d.dy < -SWIPE && !levels) engine.grade('EASY');
        else if (vertical && d.dy > SWIPE && levels) engine.grade('HARD');
        else if (d.dx > SWIPE) engine.grade('REMEMBERED');
        else if (d.dx < -SWIPE) engine.grade('STRUGGLED');
        else {
            animate(card.current, [{transform: card.current.style.transform}, {transform: 'none'}], {duration: 380, easing: 'cubic-bezier(.2,.9,.25,1.3)'});
            card.current.style.transform = '';
            resetHints();
        }
    };

    // ---- text ----
    const studied = languageName(current?.language);
    const own = languageName(base);
    const forward = current?.direction === 'FORWARD';
    const badges = (c: StudyCard) => {
        const list: [string, string][] = [];
        if (c.type === 'NOTE') list.push([t('type.note'), '']);
        if (c.type === 'IMAGE') list.push([t('type.image'), '']);
        if (c.state === 'NEW') list.push([t('state.NEW'), 'new']);
        if (c.state === 'LEARNING' || c.state === 'RELEARNING') list.push([t('session.badge.again'), 'again']);
        if (c.exercise === 'TYPING') list.push([t('session.badge.type'), 'good']);
        if (c.failures > 1) list.push([t('session.badge.fails', c.failures), 'bad']);
        return list;
    };
    const hintText = phase === 'prompt' ? (canType ? t('session.revealOrTypeHint') : t('session.revealHint')) : phase === 'typing' ? t('session.typeHint')
        : phase === 'revealed' ? (three ? t('session.hintThree') : t('session.hintTwo')) : phase === 'feedback' ? t('session.continueHint') : '';
    const lastHint = useRef('');
    if (hintText) lastHint.current = hintText;

    const worst = three ? t('session.no') : t('session.struggled');
    const best = three ? t('session.yes') : t('session.remembered');
    const answer = snap.revealed ? current?.answer ?? '' : '';
    const nextDue = snap.nextDueAt ? t('home.nextDue', dueLabel(snap.nextDueAt, 'REVIEW', t)) : null;
    const sync = snap.sync;
    const syncClass = sync.pending ? 'warn' : sync.inFlight > 0 ? 'saving' : 'good';
    const grade = (result: Result, label: string, icon: string | null, key: string, extra = '') => {
        if (!current) return null;
        const hidden = (result === 'HARD' && !three) || (result === 'EASY' && three);
        return (
            <button type="button" className={`btn ${extra}`} data-result={result} hidden={hidden} onClick={() => engine.grade(result)}>
                {icon && <Icon name={icon} />}<span className="grade-label">{label}</span>
                <span className="grade-meta"><kbd>{key}</kbd><span className="t">{formatNext(current.intervals[INTERVAL[result]], t)}</span></span>
            </button>
        );
    };

    return (
        <main id="main" tabIndex={-1} className="session" data-phase={phase}>
            <h1 className="sr-only">{t('page.session.title')}</h1>

            <section id="screen-loading" className="stage" aria-busy="true" hidden={phase !== 'loading'}>
                <div className="skeleton" style={{height: 'min(52dvh,380px)', borderRadius: '28px'}} />
            </section>

            <div className="session-top" id="top" hidden={!onCard}>
                <Link className="icon-btn" to={HOME} viewTransition aria-label={t('session.exit')} title={t('session.exit')}><Icon name="x" /></Link>
                <div id="segments" className="segments" role="progressbar" aria-label={t('session.progress')} aria-valuemin={0} hidden={snap.quizDone}
                     aria-valuemax={snap.segments.length} aria-valuenow={snap.segments.filter((s) => s === 'good' || s === 'bad').length}>
                    {snap.segments.map((status, i) => <i key={i} className={status === 'pending' ? '' : status} />)}
                </div>
                <span id="counter" className="chip" hidden={!snap.quizDone}>{tn('session.counter', snap.answered)}</span>
                <span id="sync" className={`chip sync ${syncClass}`} role="status" title={sync.pending ? t('session.syncOffline') : t('session.syncOk')}>
                    <Icon name="check" /><span>{sync.pending ? tn('session.unsaved', sync.pending) : sync.inFlight > 0 ? t('session.saving') : t('session.saved')}</span>
                </span>
            </div>

            <div className="stage" id="stage" ref={stage} hidden={!onCard}>
                <article id="card" ref={card} tabIndex={-1} onPointerDown={onPointerDown} onPointerMove={onPointerMove} onPointerUp={onPointerEnd} onPointerCancel={onPointerCancel}
                         className={`study-card glow${typing ? ' is-typing' : ''}${snap.flash ? ` flash-${snap.flash}` : ''}`} {...(snap.revealed && current?.answer ? {'data-revealed': ''} : {})}>
                    <span className="swipe-hint right" aria-hidden="true">{best}</span>
                    <span className="swipe-hint left" aria-hidden="true">{worst}</span>
                    <span className="swipe-hint down" aria-hidden="true">{t('session.half')}</span>
                    <span className="swipe-hint up" aria-hidden="true">{t('session.easy')}</span>
                    <div className="card-meta">
                        <span id="direction" className="chip" hidden={image}>{current ? (forward ? t('session.direction', studied, own) : t('session.direction', own, studied)) : ''}</span>
                        <span id="badges" className="card-meta">{current && badges(current).map(([text, kind]) => <span key={text} className={`chip ${kind}`}>{text}</span>)}</span>
                        {voice && current && (
                            <button id="speak" type="button" className="icon-btn speak" disabled={!spoken} aria-label={t('session.speak')} title={t('session.speak')}
                                    onClick={(event) => { event.stopPropagation(); if (spoken) speak(spoken, current.language); }}><Icon name="volume" /></button>
                        )}
                    </div>
                    <figure id="picture" className="picture" hidden={!image}>
                        {image && current?.imageUrl && <img id="image" src={current.imageUrl} alt={current.prompt} decoding="async" />}
                        <button id="zoom" type="button" className="icon-btn zoom" aria-label={t('session.zoom')} title={t('session.zoom')}
                                onClick={(event) => { event.stopPropagation(); setZoom(true); }}><Icon name="search" /></button>
                    </figure>
                    <p id="prompt" className={`prompt${(current?.prompt.length ?? 0) > 42 || image ? ' long' : ''}${image && current?.prompt === 'Imagen' ? ' quiet' : ''}`}>{current?.prompt}</p>
                    <div className="answer-wrap"><div className="answer-inner"><p id="answer" className={`answer${answer.length > 42 ? ' long' : ''}`} aria-live="polite">{answer}</p></div></div>
                    <form id="typing" className={`typing${canType ? ' optional' : ''}`} autoComplete="off" hidden={!typingShown} onSubmit={(event) => event.preventDefault()}>
                        <input id="typed" ref={typedInput} aria-label={t('session.answerLabel')} autoCapitalize="off" autoCorrect="off" spellCheck={false} enterKeyHint="done"
                               value={typed} disabled={!(phase === 'typing' || (canType && phase === 'prompt'))} placeholder={canType ? t('session.typeOptional') : undefined}
                               onChange={(event) => setTyped(event.target.value)}
                               onKeyDown={(event) => {
                                   if (event.key === 'Enter' && !event.nativeEvent.isComposing) {
                                       event.preventDefault();
                                       event.stopPropagation();
                                       if (event.repeat) return; // held down since the previous card
                                       if (phase === 'typing') void engine.check(typed);
                                       else if (phase === 'prompt') {
                                           // Enter on an empty box just reveals, like everywhere else on the card
                                           if (typed.trim()) void engine.check(typed);
                                           else engine.reveal();
                                       }
                                   }
                               }} />
                    </form>
                    <p id="feedback" className={`feedback ${snap.feedback ? (snap.feedback.success ? 'good' : 'bad') : ''}`} role="status" hidden={!snap.feedback}>
                        {snap.feedback ? (snap.feedback.exact ? t('session.correct') : snap.feedback.success ? t('session.almost', snap.feedback.expected) : t('session.was', snap.feedback.expected)) : ''}
                    </p>
                </article>
            </div>

            {onCard && <Pet kind="owl" className="session-pet" reaction={reaction} />}

            <div className="dock" id="dock" hidden={!onCard}>
                <button id="reveal-btn" type="button" className="btn btn-primary btn-xl" hidden={typing || snap.revealed} onClick={() => engine.reveal()}>
                    <span>{t('session.reveal')}</span> <kbd>{t('shortcuts.spaceKey')}</kbd>
                </button>
                {/* not every on-screen keyboard has an obvious Enter */}
                <button id="check-btn" type="button" className="btn btn-primary btn-xl" hidden={phase !== 'typing'} onClick={() => void engine.check(typed)}>
                    <span>{t('session.check')}</span> <kbd>Enter</kbd>
                </button>
                <button id="continue-btn" type="button" className="btn btn-primary btn-xl" hidden={phase !== 'feedback'} onClick={() => engine.continueAfterFeedback()}>
                    <span>{t('session.continue')}</span> <kbd>Enter</kbd>
                </button>
                <div id="grade" className={`grade${three ? ' three' : ''}`} hidden={!snap.revealed}>
                    {grade('STRUGGLED', worst, null, '←', 'grade-bad')}
                    {grade('HARD', t('session.half'), null, '↓', 'grade-hard')}
                    {grade('REMEMBERED', best, null, '→', 'grade-good')}
                    {grade('EASY', t('session.easy'), 'zap', '↑', 'grade-easy')}
                </div>
                <p id="hint" className="dock-hint" aria-live="polite">{lastHint.current}</p>
            </div>

            <section id="screen-done" className="end-card" hidden={phase !== 'done'} aria-labelledby="done-title">
                <Ring id="done-ring" fraction={snap.done?.ratio ?? 0} good={(snap.done?.ratio ?? 0) >= 0.6}>
                    <div className="ring-label"><strong id="done-pct"><DonePercent value={(snap.done?.ratio ?? 0) * 100} /></strong><span>{t('session.recalled')}</span></div>
                </Ring>
                <h2 id="done-title" className="h1">{(snap.done?.ratio ?? 0) === 1 ? t('session.quizPerfect') : (snap.done?.ratio ?? 0) >= 0.6 ? t('session.quizDone') : t('session.quizTry')}</h2>
                <p id="done-summary" className="muted">{snap.done ? t('session.summary', snap.done.good, snap.done.total) : ''}</p>
                {snap.done && snap.done.seconds >= 10 && <p id="done-time" className="chip"><Icon name="clock" /><span>{t('session.timeSpent', formatDuration(snap.done.seconds))}</span></p>}
                {milestones.length > 0 && (
                    <ul id="milestones" className="milestones" aria-label={t('session.milestones')}>
                        {milestones.map((m) => (
                            <li key={m.kind} className="chip good"><Icon name={m.kind === 'streak' ? 'flame' : 'sparkle'} /><span>{m.kind === 'streak' ? t('milestone.streak', m.value) : t('milestone.reviews', m.value)}</span></li>
                        ))}
                    </ul>
                )}
                <p className="chip" id="done-next" hidden={!nextDue}>{nextDue}</p>
                <div className="end-actions">
                    <button id="more" ref={moreButton} data-magnetic type="button" className="btn btn-primary btn-xl" onClick={() => void engine.keepPracticing()}>
                        <Icon name="play" /> <span>{t('session.keepGoing')}</span> <kbd>Enter</kbd>
                    </button>
                    <Link className="btn btn-xl" id="more-packs-done" to="/settings#starter" viewTransition><Icon name="sparkle" /> <span>{t('session.morePacks')}</span></Link>
                    <Link className="btn btn-ghost btn-xl" to={HOME} viewTransition><span>{t('session.finish')}</span> <kbd>Esc</kbd></Link>
                </div>
                <p className="muted small">{t('session.allSaved')}</p>
            </section>

            <section id="screen-empty" className="end-card" hidden={phase !== 'empty'} aria-labelledby="empty-title">
                <div className="empty-art mascot" aria-hidden="true"><Sprout mood={snap.empty?.finished ? 'happy' : 'sleepy'} /></div>
                <h2 id="empty-title" className="h1">{snap.empty?.finished ? t('session.allDone') : t('session.nothing')}</h2>
                <p className="muted" id="empty-text">
                    {snap.empty?.mode === 'FAILED' ? t('session.failedNone') : snap.empty?.finished ? tn('session.reviewedSoFar', snap.empty.answered) : t('session.nothingText')}
                </p>
                <p className="chip" id="empty-next" hidden={!nextDue}>{nextDue}</p>
                <div className="end-actions">
                    <button id="practice-anyway" type="button" className="btn btn-primary" hidden={snap.empty?.mode === 'PRACTICE' || snap.empty?.mode === 'FAILED'} onClick={() => void engine.practiceAnyway()}>
                        <span>{t('session.practiceAnyway')}</span> <kbd>Enter</kbd>
                    </button>
                    <Link className="btn btn-primary" id="more-packs" to="/settings#starter" viewTransition><Icon name="sparkle" /> <span>{t('session.morePacks')}</span></Link>
                    <Link className="btn" to="/entries" viewTransition>{t('session.toEntries')}</Link>
                    <Link className="btn" id="failed-link" to="/session?mode=failed" viewTransition hidden={snap.empty?.mode === 'FAILED'}>{t('home.practiceFailed')}</Link>
                </div>
            </section>

            <section id="screen-error" className="end-card" hidden={phase !== 'error'} aria-labelledby="error-title">
                <h2 id="error-title" className="h1">{t('session.loadError')}</h2>
                <p className="error" id="error-text" role="alert">{snap.error}</p>
                <button id="retry" type="button" className="btn btn-primary" onClick={() => void engine.retry()}>{t('session.retry')}</button>
            </section>

            {zoom && current?.imageUrl && <Lightbox src={current.imageUrl} alt={current.prompt} onClose={() => setZoom(false)} />}
        </main>
    );
}
