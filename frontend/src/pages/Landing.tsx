import {useEffect, useRef, useState} from 'react';
import {Link} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {rise, usePageMeta} from '../components/ui';
import {useApp} from '../context/AppContext';
import {useInstall} from '../context/Install';
import {Pet, type PetKind} from '../fun/Pet';
import {useTilt} from '../fun/effects';
import {burstFrom} from '../lib/fx';
import {formatNext} from '../lib/format';
import demo from './landing-demo.json';
import {ISSUES, PAYPAL, RELEASES, REPO, SPONSORS} from '../lib/links';
import {HOME, SHOWCASE, assetUrl} from '../lib/showcase';

const download = (file: string) => `${RELEASES}/download/${file}`;
/** The installers of every release (see .github/workflows/release.yml), by system. */
const INSTALLERS = [
    {key: 'windows', file: 'SimpleLingo-windows-x64.msi'},
    {key: 'macApple', file: 'SimpleLingo-macos-arm64.dmg'},
    {key: 'macIntel', file: 'SimpleLingo-macos-x64.dmg'},
    {key: 'linux', file: 'SimpleLingo-linux-x64.deb'},
] as const;
const COMMANDS = {
    requirements: 'sudo apt install -y git make docker.io docker-compose-v2',
    download: `git clone ${REPO}.git\ncd local-simple-lingo-app`,
    start: 'sudo systemctl enable --now docker containerd\nmake up\nmake autostart-install',
    installer: `curl -fsSL https://raw.githubusercontent.com/josee9988/local-simple-lingo-app/master/scripts/install.sh | sh`,
};

/** Writes to the clipboard; falls back to a hidden text box where the clipboard API is not available (plain http, old browsers). */
export async function copyText(text: string): Promise<boolean> {
    try {
        await navigator.clipboard.writeText(text);
        return true;
    } catch {
        try {
            const box = document.createElement('textarea');
            box.value = text;
            box.setAttribute('readonly', '');
            box.style.position = 'fixed';
            box.style.opacity = '0';
            document.body.append(box);
            box.select();
            const ok = document.execCommand('copy');
            box.remove();
            return ok;
        } catch {
            return false;
        }
    }
}

/** A command to copy and paste, with its button. */
function Command({id, text}: {id: string; text: string}) {
    const {t} = useApp();
    const [copied, setCopied] = useState(false);
    useEffect(() => {
        if (!copied) return;
        const timer = window.setTimeout(() => setCopied(false), 1800);
        return () => clearTimeout(timer);
    }, [copied]);
    return (
        <div className="lp-command">
            <pre id={id} tabIndex={0}><code>{text}</code></pre>
            <button type="button" className="btn lp-copybtn" data-copy={id} onClick={() => void copyText(text).then((ok) => setCopied(ok))}>
                <Icon name={copied ? 'check' : 'list'} /> <span role="status">{copied ? t('landing.install.copied') : t('landing.install.copy')}</span>
            </button>
        </div>
    );
}

const PETS: PetKind[] = ['sun', 'owl', 'book', 'mailbox', 'bars', 'gear', 'globe'];
const LEVELS = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'];

/**
 * The cards of the little demo (a word, a phrase and a picture, like the real ones) and the pictures shown below it, in the
 * language being learned: English, the most common one, unless the interface is already in English: then Spanish. The
 * content is data, not interface text, so it lives in its own file. Nothing here is saved.
 */
type Demo = keyof typeof content;
interface DemoCard {kind: 'word' | 'phrase' | 'picture'; front: string; back: string; width?: number; height?: number}
interface Shot {src: string; caption: string; width: number; height: number}
const content = demo as {en: {cards: DemoCard[]; shots: Shot[]}; es: {cards: DemoCard[]; shots: Shot[]}};
const AFTER = {
    struggled: {seconds: 600, days: 0},
    remembered: {seconds: 3 * 86_400, days: 3},
    easy: {seconds: 9 * 86_400, days: 9},
} as const;
type Grade = keyof typeof AFTER;

/** A real card to play with: tap it, see the answer, say how it went, and see when it would come back. */
function Try({language}: {language: Demo}) {
    const {t} = useApp();
    const card = useRef<HTMLButtonElement>(null);
    const tilt = useTilt<HTMLDivElement>(6);
    const [index, setIndex] = useState(0);
    const [revealed, setRevealed] = useState(false);
    const [said, setSaid] = useState<Grade | null>(null);
    const cards = content[language].cards;
    const current = cards[index % cards.length];
    const finished = index >= cards.length;

    const grade = (result: Grade) => {
        if (said) return;
        setSaid(result);
        if (card.current) burstFrom(card.current, {kind: result === 'struggled' ? 'poof' : result === 'easy' ? 'spark' : 'leaf', count: result === 'struggled' ? 8 : 12});
        window.setTimeout(() => {
            setSaid(null);
            setRevealed(false);
            setIndex((i) => i + 1);
        }, 1100);
    };

    return (
        <div ref={tilt} className="lp-try tilt" id="try">
            {finished ? (
                <div className="lp-done">
                    <Icon name="check" />
                    <p><strong>{t('landing.try.done')}</strong></p>
                    <button type="button" className="btn" id="try-again" onClick={() => setIndex(0)}>{t('landing.try.again')}</button>
                </div>
            ) : (
                <>
                    <button ref={card} type="button" id="try-card" className={`lp-card lp-${current.kind}${revealed ? ' revealed' : ''}`} aria-live="polite"
                            onClick={() => setRevealed(true)}>
                        {current.kind === 'picture'
                            ? <img src={assetUrl(current.front)} alt="" width={current.width} height={current.height} decoding="async" fetchPriority="low" />
                            : <span className="lp-front" lang={language}>{current.front}</span>}
                        {revealed ? <span className="lp-back">{t(current.back)}</span> : <span className="lp-tap">{t('landing.try.tap')}</span>}
                    </button>
                    <div className="lp-grades" hidden={!revealed}>
                        {(['struggled', 'remembered', 'easy'] as const).map((g) => (
                            <button key={g} type="button" className={`btn grade-${g === 'struggled' ? 'bad' : g === 'remembered' ? 'good' : 'easy'}`} data-result={g} disabled={said !== null} onClick={() => grade(g)}>
                                <span>{t(`session.${g}`)}</span>
                            </button>
                        ))}
                    </div>
                    <p className="lp-next chip" role="status" hidden={!said}>{said ? t('landing.try.back', formatNext(AFTER[said], t)) : ''}</p>
                    <ol className="lp-dots" aria-hidden="true">{cards.map((_, i) => <li key={i} className={i < index ? 'done' : i === index ? 'now' : ''} />)}</ol>
                </>
            )}
        </div>
    );
}

/**
 * The front door. It is what "/" shows to someone who has not done anything yet (no languages), and it is always available at
 * /landing, from Settings. Its job is to let the learner feel the app before committing: a card to play with, the kinds of cards,
 * the companions, and one clear way in.
 */
export function Landing() {
    usePageMeta('landing');
    const {t, base, onboarded, languages} = useApp();
    const {canInstall, installed, install} = useInstall();
    const language: Demo = base === 'en' ? 'es' : 'en'; // English is the most common language to learn; an English speaker is shown Spanish
    const fresh = !onboarded || languages.length === 0;
    const go = (id?: string) => SHOWCASE ? (
        // in the demo there is nothing to start: walk around with an invented learner, or get the real thing
        <>
            <Link className="btn btn-primary btn-xl" id={id} data-magnetic to={HOME} viewTransition><Icon name="play" /> <span>{t('showcase.explore')}</span></Link>
            <a className="btn btn-xl" href="#install"><Icon name="download" /> <span>{t('showcase.install')}</span></a>
        </>
    ) : (
        <Link className="btn btn-primary btn-xl" id={id} data-magnetic to={fresh ? '/welcome' : '/'} viewTransition>
            <Icon name="play" /> <span>{fresh ? t('landing.start') : t('landing.continue')}</span>
        </Link>
    );
    const features: [string, string][] = [['📚', 'f1'], ['🧠', 'f2'], ['🖼️', 'f3'], ['🎯', 'f4'], ['📴', 'f5'], ['🎈', 'f6'], ['🌍', 'f7'], ['🔒', 'f8']];
    const shots = content[language].shots;

    return (
        <main className="page wide lp" id="main" tabIndex={-1}>
            <section className="lp-hero" aria-labelledby="landing-title">
                <div className="lp-copy">
                    <p className="eyebrow rise">{t('landing.eyebrow')}</p>
                    <h1 id="landing-title" className="rise" style={rise(1)}>{t('landing.title')}</h1>
                    <p className="lp-sub muted rise" style={rise(2)}>{t('landing.sub')}</p>
                    <div className="hero-actions lp-actions rise" style={rise(3)}>
                        {go('landing-start')}
                        {!SHOWCASE && <a className="btn btn-xl" href="#how"><span>{t('landing.how')}</span></a>}
                    </div>
                </div>
                <div className="lp-play rise" style={rise(2)}>
                    <h2 className="lp-play-title">{t('landing.try.title')}</h2>
                    <p className="muted small">{t('landing.try.text')}</p>
                    <Try language={language} />
                </div>
            </section>

            <section id="how" className="lp-section" aria-labelledby="features-title">
                <h2 id="features-title" className="lp-h">{t('landing.f.title')}</h2>
                <div className="lp-features">
                    {features.map(([icon, key], i) => (
                        <article key={key} className="card glow lp-feature rise" style={rise(i)}>
                            <span className="lp-ico" data-g={icon} aria-hidden="true" />
                            <h3>{t(`landing.${key}.title`)}</h3>
                            <p className="muted">{t(`landing.${key}.text`)}</p>
                        </article>
                    ))}
                </div>
            </section>

            <section id="safe" className="lp-section lp-safe" aria-labelledby="safe-title">
                <h2 id="safe-title" className="lp-h">{t('landing.trust.title')}</h2>
                <p className="muted lp-lead">{t('landing.trust.lead')}</p>
                <div className="lp-features">
                    {(['t1', 't2', 't3', 't4'] as const).map((key, i) => (
                        <article key={key} className="card glow lp-trust rise" style={rise(i)}>
                            <span className="lp-trust-ico" aria-hidden="true"><Icon name={['shield', 'check', 'clock', 'gear'][i]} /></span>
                            <h3>{t(`landing.trust.${key}.title`)}</h3>
                            <p className="muted">{t(`landing.trust.${key}.text`)}</p>
                        </article>
                    ))}
                </div>
            </section>

            <section id="install" className="lp-section lp-install" aria-labelledby="install-title">
                <h2 id="install-title" className="lp-h">{t('landing.install.title')}</h2>
                <p className="muted lp-lead">{t('landing.install.text')}</p>
                <div className="card lp-easy" id="easy-install">
                    <h3>{t('landing.easy.title')}</h3>
                    <p className="muted">{t('landing.easy.lead')}</p>
                    <ol className="lp-easy-steps">
                        <li>
                            <h4><span className="lp-n" aria-hidden="true">1</span> {t('landing.easy.s1.title')}</h4>
                            <p className="muted">{t('landing.easy.s1.text')}</p>
                            <a className="btn btn-primary" id="easy-releases" href={RELEASES} target="_blank" rel="noopener noreferrer"><Icon name="download" /> <span>{t('landing.easy.releases')}</span></a>
                        </li>
                        <li>
                            <h4><span className="lp-n" aria-hidden="true">2</span> {t('landing.easy.s2.title')}</h4>
                            <p className="muted">{t('landing.easy.s2.text')}</p>
                            <div className="lp-downloads">
                                {INSTALLERS.map(({key, file}) => (
                                    <a key={key} className="btn" data-installer={key} href={download(file)} rel="noopener noreferrer"><Icon name="download" /> <span>{t(`landing.easy.${key}`)}</span></a>
                                ))}
                            </div>
                            <p className="muted small">{t('landing.easy.macNote')}</p>
                        </li>
                        <li>
                            <h4><span className="lp-n" aria-hidden="true">3</span> {t('landing.easy.s3.title')}</h4>
                            <ul className="lp-os-steps">
                                <li><strong>Windows</strong> · {t('landing.easy.windowsSteps')}</li>
                                <li><strong>Mac</strong> · {t('landing.easy.macSteps')}</li>
                                <li><strong>Linux</strong> · {t('landing.easy.linuxSteps')}</li>
                            </ul>
                        </li>
                        <li>
                            <h4><span className="lp-n" aria-hidden="true">4</span> {t('landing.easy.s4.title')}</h4>
                            <p className="muted">{t('landing.easy.s4.text')}</p>
                        </li>
                    </ol>
                    <p className="muted small">{t('landing.easy.note')}</p>
                </div>
                <h3 className="lp-docker-title">{t('landing.install.techy')}</h3>
                <div className="card lp-nodocker" id="no-docker">
                    <h3>{t('landing.nodocker.title')}</h3>
                    <p className="muted small">{t('landing.nodocker.text')}</p>
                    <Command id="cmd-installer" text={COMMANDS.installer} />
                    <p className="small"><a href={`${REPO}/releases/latest`} target="_blank" rel="noopener noreferrer">{t('landing.nodocker.link')}</a></p>
                </div>
                <h3 className="lp-docker-title">{t('landing.install.docker')}</h3>
                <ol className="lp-install-steps">
                    <li className="card">
                        <h3><span className="lp-n" aria-hidden="true">1</span> {t('landing.install.s1')}</h3>
                        <p className="muted small">{t('landing.install.req')}</p>
                        <Command id="cmd-requirements" text={COMMANDS.requirements} />
                        <Command id="cmd-download" text={COMMANDS.download} />
                        <p className="small"><a href={REPO} target="_blank" rel="noopener noreferrer">{t('landing.install.repo')} · josee9988/local-simple-lingo-app</a></p>
                    </li>
                    <li className="card">
                        <h3><span className="lp-n" aria-hidden="true">2</span> {t('landing.install.s2')}</h3>
                        <Command id="cmd-start" text={COMMANDS.start} />
                        <p className="muted small">{t('landing.install.s2n')}</p>
                    </li>
                    <li className="card">
                        <h3><span className="lp-n" aria-hidden="true">3</span> {t('landing.install.s3')}</h3>
                        <p className="muted">{t('landing.install.s3t')}</p>
                        {installed ? <p className="chip good">{t('install.installed')}</p>
                            : canInstall ? <button type="button" className="btn btn-primary" data-install onClick={() => void install()}><Icon name="download" /> <span>{t('install.button')}</span></button>
                                : <p className="muted small">{t('install.manual')}</p>}
                    </li>
                </ol>
            </section>

            <section className="lp-section" aria-labelledby="shots-title">
                <h2 id="shots-title" className="lp-h">{t('landing.shots.title')}</h2>
                <p className="muted lp-lead">{t('landing.shots.text')}</p>
                <div className="lp-shots">
                    {shots.map(({src, caption, width, height}) => (
                        <figure key={src} className="lp-shot">
                            <img src={assetUrl(src)} alt="" width={width} height={height} loading="lazy" decoding="async" />
                            <figcaption lang={language}>{caption}</figcaption>
                        </figure>
                    ))}
                </div>
            </section>

            <section className="lp-section lp-levels" aria-labelledby="levels-title">
                <h2 id="levels-title" className="lp-h">{t('landing.levels.title')}</h2>
                <p className="muted lp-lead">{t('landing.levels.text')}</p>
                <ol className="lp-steps" aria-hidden="true">{LEVELS.map((level, i) => <li key={level} style={{'--i': i} as React.CSSProperties}>{level}</li>)}</ol>
            </section>

            <section className="lp-section" aria-labelledby="pets-title">
                <h2 id="pets-title" className="lp-h">{t('landing.pets.title')}</h2>
                <p className="muted lp-lead">{t('landing.pets.text')}</p>
                <div className="lp-pets">{PETS.map((kind) => <Pet key={kind} kind={kind} />)}</div>
            </section>

            <section id="support" className="lp-section lp-support" aria-labelledby="support-title">
                <h2 id="support-title" className="lp-h">{t('landing.support.title')}</h2>
                <p className="muted lp-lead">{t('landing.support.lead')}</p>
                <div className="lp-support-grid">
                    <article className="card glow lp-donate">
                        <h3>{t('landing.support.donate.title')}</h3>
                        <p className="muted">{t('landing.support.donate.text')}</p>
                        <div className="lp-downloads">
                            <a className="btn btn-primary" id="support-sponsors" href={SPONSORS} target="_blank" rel="noopener noreferrer"><Icon name="sparkle" /> <span>{t('landing.support.sponsors')}</span></a>
                            <a className="btn" id="support-paypal" href={PAYPAL} target="_blank" rel="noopener noreferrer"><Icon name="sparkle" /> <span>{t('landing.support.paypal')}</span></a>
                        </div>
                    </article>
                    <article className="card glow lp-donate">
                        <h3>{t('landing.support.free.title')}</h3>
                        <ul className="lp-free">
                            <li><a href={REPO} target="_blank" rel="noopener noreferrer">{t('landing.support.star')}</a></li>
                            <li><a href={ISSUES} target="_blank" rel="noopener noreferrer">{t('landing.support.issues')}</a></li>
                            <li><a href={`${REPO}/tree/master/src/main/resources/static/i18n`} target="_blank" rel="noopener noreferrer">{t('landing.support.translate')}</a></li>
                            <li>{t('landing.support.share')}</li>
                        </ul>
                    </article>
                </div>
            </section>

            <section className="lp-section lp-cta card" aria-labelledby="cta-title">
                <h2 id="cta-title" className="lp-h">{t('landing.cta.title')}</h2>
                <p className="muted lp-lead">{t('landing.cta.text')}</p>
                <div className="hero-actions">{go()}</div>
            </section>
        </main>
    );
}
