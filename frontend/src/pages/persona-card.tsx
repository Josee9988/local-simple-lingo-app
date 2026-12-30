import {useEffect, useMemo, useState} from 'react';
import {Icon} from '../components/Icon';
import {rise} from '../components/ui';
import {useApp} from '../context/AppContext';
import {useToast} from '../context/Toasts';
import {api} from '../lib/api';
import {percent} from '../lib/format';
import {profileCard, shareOrSave} from '../lib/images-out';
import {GROUPS, PERSONAS, personaFor, profileOf, signalsOf, type Kind, type Persona} from '../lib/persona';
import type {EarnedProfile, Stats} from '../lib/types';

/** The learner profile at the top of the statistics page: who you are as a student, what gives you away, and every profile there is. */
export function PersonaCard({stats}: {stats: Stats}) {
    const {t, locale} = useApp();
    const toast = useToast();
    const [earned, setEarned] = useState<EarnedProfile[]>([]);
    const {profile, main, also} = useMemo(() => {
        const profile = profileOf(stats);
        return {profile, ...personaFor(profile)};
    }, [stats]);

    const number = (n: number, options?: Intl.NumberFormatOptions) => new Intl.NumberFormat(locale, options).format(n);
    const format = (kind: Kind, n: number): string => {
        switch (kind) {
            case 'percent': return percent(n, locale);
            case 'hour': return `${n}:00`;
            case 'ratio': return `×${number(n, {maximumFractionDigits: 1})}`;
            case 'signed': return percent(n / 100, locale, true);
            case 'weekday': return new Date(2024, 0, 1 + n).toLocaleDateString(locale, {weekday: 'long'});
            default: return number(n);
        }
    };

    const name = (persona: Persona) => t(`persona.${persona.id}.name`);
    const claimed = [main.id, ...also.map((p) => p.id)].join(',');

    // what you are now is kept, with the day you first were it: your collection of profiles grows as you study
    useEffect(() => {
        let live = true;
        void api.post<EarnedProfile[]>('/api/profiles', {ids: claimed.split(',')}).then((list) => live && setEarned(list)).catch(() => undefined);
        return () => {
            live = false;
        };
    }, [claimed]);
    const earnedOn = new Map(earned.map((e) => [e.id, e.earnedOn]));

    const share = async () => {
        try {
            const blob = await profileCard({
                emoji: main.emoji, name: name(main), description: t(`persona.${main.id}.desc`), caption: t('persona.title'), brand: 'SimpleLingo',
                facts: signalsOf(main.group, profile).map((signal) => ({value: format(signal.kind, signal.n), label: t(`persona.signal.${signal.key}`)})),
            });
            const how = await shareOrSave(blob, 'simplelingo-profile.png', `${t('persona.you')} ${name(main)} · SimpleLingo`);
            if (how === 'saved') toast(t('persona.saved'));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };
    const mine = new Set([main.id, ...also.map((p) => p.id)]);

    return (
        <section id="persona" className="card persona rise" style={rise(0)} aria-labelledby="persona-title">
            <div className="persona-badge" aria-hidden="true"><span>{main.emoji}</span></div>
            <div className="persona-body">
                <p className="eyebrow">{t('persona.title')}</p>
                <p className="persona-you muted">{t('persona.you')}</p>
                <h2 id="persona-title" className="persona-name">{name(main)}</h2>
                <p className="persona-desc" id="persona-desc">{t(`persona.${main.id}.desc`)}</p>
                <span className="chip new persona-group">{t(`persona.group.${main.group}`)}</span>
                <button id="persona-share" type="button" className="btn persona-share" onClick={() => void share()}><Icon name="share" /> <span>{t('persona.share')}</span></button>
            </div>

            <div className="persona-more">
                <div>
                    <h3 className="persona-label">{t('persona.because')}</h3>
                    <ul className="signals" id="persona-signals">
                        {signalsOf(main.group, profile).map((signal) => (
                            <li key={signal.key}><strong className="num">{format(signal.kind, signal.n)}</strong><span>{t(`persona.signal.${signal.key}`)}</span></li>
                        ))}
                    </ul>
                </div>
                {also.length > 0 && (
                    <div>
                        <h3 className="persona-label">{t('persona.also')}</h3>
                        <ul className="persona-also" id="persona-also">
                            {also.map((persona) => (
                                <li key={persona.id} title={t(`persona.${persona.id}.desc`)}><span aria-hidden="true">{persona.emoji}</span> {name(persona)}</li>
                            ))}
                        </ul>
                    </div>
                )}
            </div>

            <details className="table-view persona-all">
                <summary>{t('persona.all', PERSONAS.length)}<span className="muted" id="persona-earned"> · {t('persona.earnedCount', earned.length, PERSONAS.length)}</span></summary>
                <p className="muted small">{t('persona.all.hint')}</p>
                <div id="persona-list">
                    {GROUPS.map((group) => (
                        <div key={group}>
                            <h3 className="persona-label">{t(`persona.group.${group}`)}</h3>
                            <ul className="persona-grid">
                                {PERSONAS.filter((persona) => persona.group === group).map((persona) => (
                                    <li key={persona.id} className={persona.id === main.id ? 'is-main' : mine.has(persona.id) ? 'is-also' : earnedOn.has(persona.id) ? 'is-earned' : ''}>
                                        <span className="e" aria-hidden="true">{persona.emoji}</span>
                                        <span className="n">{name(persona)}</span>
                                        {mine.has(persona.id) && <span className="chip new">{persona.id === main.id ? t('persona.mine') : t('persona.alsoBadge')}</span>}
                                        <span className="d muted small">{t(`persona.${persona.id}.desc`)}</span>
                                        {earnedOn.has(persona.id) && !mine.has(persona.id) && (
                                            <span className="since muted small">{t('persona.since', new Date(`${earnedOn.get(persona.id)}T12:00:00`).toLocaleDateString(locale, {day: 'numeric', month: 'short', year: 'numeric'}))}</span>
                                        )}
                                    </li>
                                ))}
                            </ul>
                        </div>
                    ))}
                </div>
            </details>
        </section>
    );
}
