import {useEffect, useRef, useState, type CSSProperties} from 'react';
import {Pet} from '../fun/Pet';
import {Link} from 'react-router-dom';
import {Icon} from '../components/Icon';
import {rise, useCountUp, usePageMeta} from '../components/ui';
import {useToast} from '../context/Toasts';
import {chartPicture, saveBlob} from '../lib/images-out';
import {useTilt} from '../fun/effects';
import {useApp} from '../context/AppContext';
import {api, queryString} from '../lib/api';
import {niceMax, percent, shortDate} from '../lib/format';
import type {Profile, Stats as StatsData} from '../lib/types';
import {PersonaCard} from './persona-card';
import {BarChart, DataTable, Donut, Heatmap, Legend, LineChart, RateList, type Column, type Series, type Spot} from './stats-charts';

/** Statistics page. Series colours are the validated categorical slots from app.css; the charts live in stats-charts. */
const LEECH_FAILURES = 8; // the server's value, for answers that do not say which entries are leeches
const MIN_FOR_BEST = 5; // reviews an hour needs before it can be called "best"

function Tile({value, label, note, index, suffix = '', className = ''}: {value: number | null; label: string; note?: string; index: number; suffix?: string; className?: string}) {
    const [replay, setReplay] = useState(0);
    const last = useRef(0);
    const text = useCountUp(value, {suffix, replay});
    const tilt = useTilt<HTMLDivElement>(8);
    // hovering a tile counts its number up again (not more than once every couple of seconds)
    const again = () => {
        if (Date.now() - last.current > 2200) {
            last.current = Date.now();
            setReplay((n) => n + 1);
        }
    };
    return (
        <div ref={tilt} onPointerEnter={again} className={`card glow stat tilt rise ${className}`.trim()} style={rise(index)}>
            <strong className="num">{text}</strong><span>{label}</span>
            {note ? <span className="muted small" style={{display: 'block'}}>{note}</span> : null}
        </div>
    );
}

/** The week in the interface language, Monday first: 1 January 2024 was a Monday. */
const weekday = (index: number, locale: string, style: 'short' | 'long') =>
    new Date(2024, 0, 1 + index).toLocaleDateString(locale, {weekday: style}).replace('.', '');

const rateOf = (slot: {reviews: number; remembered: number}) => (slot.reviews ? slot.remembered / slot.reviews : 0);

/** Days grouped in runs of `size` (the last run may be shorter): a year of bars becomes a bar a week. */
function chunks<T>(items: T[], size: number): T[][] {
    const runs: T[][] = [];
    for (let i = 0; i < items.length; i += size) runs.push(items.slice(i, i + size));
    return runs;
}

const RANGES = [30, 90, 365] as const;
const RANGE_KEY = 'simplelingo.statsRange';

function storedRange(): StatsData['range'] {
    try {
        const value = Number(localStorage.getItem(RANGE_KEY));
        return (RANGES as readonly number[]).includes(value) ? (value as StatsData['range']) : 30;
    } catch {
        return 30;
    }
}

const isLeech = (entry: {failures: number; leech?: boolean}) => entry.leech ?? entry.failures >= LEECH_FAILURES;

/** "+12 %" or "-8 %" against the period before; null when there is nothing to compare with. */
export function change(current: number, previous: number, locale?: string): {text: string; tone: 'good' | 'bad' | ''} | null {
    if (previous === 0) return current === 0 ? null : {text: '', tone: 'good'};
    const pct = Math.round(((current - previous) / previous) * 100);
    return {text: percent(pct / 100, locale, true), tone: pct > 0 ? 'good' : pct < 0 ? 'bad' : ''};
}

/** A chart card's button: the chart as a picture, to keep or to share. */
function Download({title, subtitle}: {title: string; subtitle: string}) {
    const {t} = useApp();
    const toast = useToast();
    return (
        <button type="button" className="icon-btn download" aria-label={t('stats.download')} title={t('stats.download')}
                onClick={async (event) => {
                    const card = event.currentTarget.closest('section');
                    if (!card) return;
                    try {
                        saveBlob(await chartPicture(card, title, subtitle, t('stats.noPicture')), `simplelingo-${title.toLowerCase().replace(/[^\p{L}\p{N}]+/gu, '-')}.png`);
                        toast(t('stats.downloaded'));
                    } catch (error) {
                        toast((error as Error).message, {kind: 'error'});
                    }
                }}><Icon name="image" /></button>
    );
}

export function Stats() {
    usePageMeta('stats');
    const {t, tn, locale, scope, languageName} = useApp();
    const [persona, setPersona] = useState<StatsData | null>(null);
    const [shownFor, setShownFor] = useState<string | null>(null); // the language of the figures on screen
    const [stats, setStats] = useState<StatsData | null>(null);
    const [error, setError] = useState('');
    const [range, setRange] = useState<StatsData['range']>(storedRange);
    const [goal, setGoal] = useState(90);
    const [paused, setPaused] = useState<number[]>([]);
    const toast = useToast();
    const pause = async (id: number) => {
        try {
            await api.patch(`/api/entries/${id}`, {suspended: true});
            setPaused((ids) => [...ids, id]);
            toast(t('stats.hard.paused'));
        } catch (error) {
            toast((error as Error).message, {kind: 'error'});
        }
    };

    useEffect(() => {
        const request = new AbortController(); // a slow answer must not replace a newer choice
        api.get<StatsData>(`/api/stats${queryString({range, language: scope})}`, {signal: request.signal})
            .then((data) => {
                if (request.signal.aborted) return;
                setStats(data);
                setShownFor(scope);
                setError('');
            })
            .catch((e: Error) => !request.signal.aborted && setError(e.message));
        return () => request.abort();
    }, [scope, range]);
    // who you are as a student does not depend on what the page is showing: always 30 days, every language
    const ownPersona = range !== 30 || scope != null;
    useEffect(() => {
        if (!ownPersona) return;
        let live = true;
        void api.get<StatsData>('/api/stats?range=30').then((data) => live && setPersona(data)).catch(() => undefined);
        return () => {
            live = false;
        };
    }, [ownPersona]);
    useEffect(() => {
        void api.get<Profile>('/api/profile').then((profile) => setGoal(Math.round(profile.desiredRetention * 100))).catch(() => undefined);
    }, []);
    const chooseRange = (value: StatsData['range']) => {
        setRange(value);
        try {
            localStorage.setItem(RANGE_KEY, String(value));
        } catch {
            // the choice just lasts for this visit
        }
    };

    const s = (n: number) => `var(--series-${n})`;
    let body = null;
    if (stats) {
        const shownRange = stats.range; // labels describe the figures on screen, not the button just pressed
        // while a new answer is on its way the figures on screen may not be the plain 30 days
        const who = shownRange === 30 && shownFor == null ? stats : persona;
        const asPercent = (value: number) => percent(value / 100, locale);
        const fraction = (value: number) => percent(value, locale);
        const retention = stats.retention30;
        // a year of days is a bar a week: bars thinner than a pixel say nothing
        const bucket = stats.daily.length > 120 ? 7 : 1;
        const daily: Column[] = chunks(stats.daily, bucket).map((days) => {
            const first = shortDate(days[0].date, locale);
            const title = bucket > 1 ? `${first} – ${shortDate(days[days.length - 1].date, locale)}` : first;
            return {
                label: first, title,
                values: {remembered: days.reduce((n, d) => n + d.remembered, 0), struggled: days.reduce((n, d) => n + d.reviews - d.remembered, 0)},
            };
        });
        const spent: Column[] = chunks(stats.time, bucket).map((days) => {
            const first = shortDate(days[0].date, locale);
            return {label: first, title: bucket > 1 ? `${first} – ${shortDate(days[days.length - 1].date, locale)}` : first, values: {minutes: Math.round(days.reduce((n, d) => n + d.value, 0) / 60)}};
        });
        const minutesTotal = Math.round(stats.period.seconds / 60);
        const minutesBefore = Math.round(stats.previous.seconds / 60);
        const accuracy = (period: StatsData['period']) => (period.reviews ? Math.round((period.remembered / period.reviews) * 100) : null);
        const dailySeries: Series[] = [
            {key: 'remembered', label: t('stats.daily.remembered'), color: s(1)},
            {key: 'struggled', label: t('stats.daily.struggled'), color: s(2)},
        ];
        const totalReviews = stats.period.reviews;
        const forecast: Column[] = stats.forecast.map((f, i) => ({
            label: i === 0 ? t('stats.forecast.today') : shortDate(f.date, locale),
            title: i === 0 ? t('stats.forecast.todayOverdue') : shortDate(f.date, locale),
            values: {due: f.due},
        }));
        const by = stats.byState;
        const parts = [
            {label: t('stats.states.new'), value: by.NEW, color: s(1)},
            {label: t('stats.states.learning'), value: by.LEARNING + by.RELEARNING, color: s(2)},
            {label: t('stats.states.review'), value: by.REVIEW, color: s(3)},
        ];
        const total = parts.reduce((n, p) => n + p.value, 0);
        const worst = Math.max(...stats.hardest.map((e) => e.failures), 1);

        // study calendar: and its table, a row per month
        const calendarTotal = stats.activity.reduce((n, d) => n + d.reviews, 0);
        const months = new Map<string, {name: string; reviews: number; days: number}>();
        for (const d of stats.activity) {
            const [year, month] = d.date.split('-').map(Number);
            const row = months.get(`${year}-${month}`) ?? {name: new Date(year, month - 1, 1).toLocaleDateString(locale, {month: 'long', year: 'numeric'}), reviews: 0, days: 0};
            row.reviews += d.reviews;
            row.days += d.reviews > 0 ? 1 : 0;
            months.set(`${year}-${month}`, row);
        }

        // accuracy: the share remembered over the seven days up to each day, so a quiet day does not swing the line
        const trend: Spot[] = stats.daily.map((d, i) => {
            const week = stats.daily.slice(Math.max(0, i - 6), i + 1);
            const reviews = week.reduce((n, w) => n + w.reviews, 0);
            const remembered = week.reduce((n, w) => n + w.remembered, 0);
            return {
                label: shortDate(d.date, locale), title: shortDate(d.date, locale),
                value: reviews ? Math.round((remembered / reviews) * 100) : null,
                rows: [{label: t('stats.trend.window'), value: String(reviews)}],
            };
        });
        const trendKnown = trend.filter((point) => point.value != null).length >= 2;

        const answers = [
            {key: 'EASY', label: t('stats.answers.easy'), value: stats.answers.EASY, color: s(3)},
            {key: 'REMEMBERED', label: t('stats.answers.remembered'), value: stats.answers.REMEMBERED, color: s(1)},
            {key: 'HARD', label: t('stats.answers.hard'), value: stats.answers.HARD, color: s(4)},
            {key: 'STRUGGLED', label: t('stats.answers.struggled'), value: stats.answers.STRUGGLED, color: s(2)},
        ];
        const answerTotal = answers.reduce((n, a) => n + a.value, 0);

        const memoryLabels = [t('stats.memory.b0'), t('stats.memory.b1'), t('stats.memory.b2'), t('stats.memory.b3'), t('stats.memory.b4'), t('stats.memory.b5'), t('stats.memory.b6')];
        const memory: Column[] = stats.memory.map((n, i) => ({label: memoryLabels[i], title: memoryLabels[i], values: {entries: n}}));
        const memoryTotal = stats.memory.reduce((n, v) => n + v, 0);

        const first = stats.growth[0]?.value ?? 0;
        const last = stats.growth[stats.growth.length - 1]?.value ?? 0;
        const growth: Spot[] = stats.growth.map((point) => ({
            label: shortDate(point.date, locale), title: shortDate(point.date, locale), value: point.value,
        }));

        const hourSeries: Series[] = [dailySeries[0], dailySeries[1]];
        const hours: Column[] = stats.byHour.map((h, i) => ({
            label: String(i), title: `${i}:00`, values: {remembered: h.remembered, struggled: h.reviews - h.remembered},
        }));
        const weekdays: Column[] = stats.byWeekday.map((d, i) => ({
            label: weekday(i, locale, 'short'), title: weekday(i, locale, 'long'), values: {remembered: d.remembered, struggled: d.reviews - d.remembered},
        }));
        const bestHour = stats.byHour
            .map((h, i) => ({i, rate: rateOf(h), reviews: h.reviews}))
            .filter((h) => h.reviews >= MIN_FOR_BEST)
            .sort((a, b) => b.rate - a.rate || b.reviews - a.reviews)[0];
        const busiest = stats.byWeekday.reduce((best, d, i) => (d.reviews > stats.byWeekday[best].reviews ? i : best), 0);
        const studiedAtAll = stats.byWeekday.some((d) => d.reviews > 0);

        const kindName = {CARD: t('stats.kinds.card'), NOTE: t('stats.kinds.note'), IMAGE: t('stats.kinds.image')};
        const sum = (rows: StatsData['byKind']) => rows.reduce((n, r) => ({reviews: n.reviews + r.reviews, remembered: n.remembered + r.remembered}), {reviews: 0, remembered: 0});
        const group = (name: (row: StatsData['byKind'][number]) => string) => {
            const groups = new Map<string, StatsData['byKind']>();
            for (const row of stats.byKind) groups.set(name(row), [...(groups.get(name(row)) ?? []), row]);
            return [...groups].map(([label, rows]) => ({key: label, label, ...sum(rows)}))
                .map((g) => ({key: g.key, label: g.label, rate: rateOf(g), note: tn('stats.kinds.reviews', g.reviews)}))
                .sort((a, b) => b.rate - a.rate);
        };
        const byKind = group((row) => kindName[row.type]);
        const byLanguage = group((row) => languageName(row.language));

        body = (
            <>
                {who && <PersonaCard stats={who} />}
                <div className="range-bar rise" style={rise(1)}>
                    <span className="muted small" id="range-label">{t('stats.range.label')}</span>
                    <div id="range" className="seg" role="group" aria-labelledby="range-label">
                        {RANGES.map((days) => <button key={days} type="button" aria-pressed={range === days} onClick={() => chooseRange(days)}>{t(`stats.range.${days}`)}</button>)}
                    </div>
                </div>
                <section id="tiles" className="stats-grid" aria-label={t('stats.summary')}>
                    <Tile index={0} value={stats.streakDays} label={tn('stats.streak', stats.streakDays).replace(/^\d+\s*/, '')}
                          note={stats.streakDays ? t('stats.streakNote') : t('stats.streakNone')} className={stats.streakDays ? 'streak' : ''} />
                    <Tile index={1} value={retention == null ? null : retention * 100} suffix={percent(0.01, locale).replace('1', '')} label={t('stats.retention', shownRange)}
                          note={retention == null ? t('stats.retentionNone') : t('stats.retentionGoal', goal)} />
                    <Tile index={2} value={stats.rememberedToday} label={t('stats.today', stats.reviewedToday)} />
                    <Tile index={3} value={stats.entries} label={t('stats.entries')}
                          note={[tn('stats.cards', stats.cards), tn('stats.notes', stats.notes), tn('stats.images', stats.images)].join(' · ')} />
                </section>
                <section id="records" className="stats-grid records" aria-label={t('stats.records')}>
                    <Tile index={4} value={stats.totalReviews} label={t('stats.total')} />
                    <Tile index={5} value={stats.longestStreak} label={t('stats.longest')} note={t('stats.longestNote')} />
                    <Tile index={6} value={stats.bestDay} label={t('stats.bestDay')} note={t('stats.bestDayNote')} />
                    <Tile index={7} value={stats.activeDays} label={t('stats.activeDays')} note={t('stats.activeDaysNote')} />
                </section>

                <section id="compare" className="card chart-card reveal-on-scroll" aria-labelledby="compare-title">
                    <div className="chart-head"><div><h2 id="compare-title">{t('stats.compare.title')}</h2><p className="muted small">{t('stats.compare.sub', shownRange)}</p></div></div>
                    <div className="compare">
                        {([
                            ['reviews', t('stats.compare.reviews'), stats.period.reviews, stats.previous.reviews, String(stats.period.reviews)],
                            ['accuracy', t('stats.compare.accuracy'), accuracy(stats.period), accuracy(stats.previous), percent(stats.period.reviews ? stats.period.remembered / stats.period.reviews : null, locale)],
                            ['days', t('stats.compare.days'), stats.period.activeDays, stats.previous.activeDays, String(stats.period.activeDays)],
                            ['time', t('stats.compare.time'), minutesTotal, minutesBefore, t('stats.compare.minutes', minutesTotal)],
                        ] as [string, string, number | null, number | null, string][]).map(([key, label, now, before, shown]) => {
                            const points = (now ?? 0) - (before ?? 0);
                            const delta = key === 'accuracy'
                                ? (now != null && before != null ? {text: `${points > 0 ? '+' : ''}${points} ${t('stats.compare.points')}`, tone: points > 0 ? 'good' : points < 0 ? 'bad' : ''} : null)
                                : change(now ?? 0, before ?? 0, locale);
                            return (
                                <div key={key} id={`compare-${key}`} className="compare-item">
                                    <span className="muted small">{label}</span>
                                    <strong className="num">{shown}</strong>
                                    {delta && <span className={`chip ${delta.tone}`}>{delta.text || t('stats.compare.new')}</span>}
                                </div>
                            );
                        })}
                    </div>
                </section>

                <section className="card chart-card reveal-on-scroll" aria-labelledby="activity-title">
                    <div className="chart-head">
                        <div><h2 id="activity-title">{t('stats.activity.title')}</h2><p className="muted small" id="activity-sub">{tn('stats.activity.sub', calendarTotal)}</p></div>
                        <div className="heat-legend" aria-hidden="true">{t('stats.activity.less')}{[0, 1, 2, 3, 4].map((n) => <i key={n} className={`lv${n}`} />)}{t('stats.activity.more')}</div>
                    </div>
                    <Heatmap id="activity" label={t('stats.activity.label')} days={stats.activity} locale={locale} tip={(day) => tn('stats.activity.tip', day.reviews)} />
                    <details className="table-view"><summary>{t('stats.table')}</summary>
                        <DataTable id="activity-table" headers={[t('stats.table.month'), t('stats.table.reviews'), t('stats.table.days')]}
                                   rows={[...months.values()].map((m) => [m.name, m.reviews, m.days])} />
                    </details>
                </section>

                <section className="card chart-card reveal-on-scroll" aria-labelledby="daily-title">
                    <div className="chart-head">
                        <div><h2 id="daily-title">{t('stats.daily.title', shownRange)}</h2><p className="muted small" id="daily-sub">{tn('stats.daily.sub', totalReviews, shownRange)}</p></div>
                        <div className="chart-tools"><Legend id="daily-legend" items={dailySeries} /><Download title={t('stats.daily.title', shownRange)} subtitle={tn('stats.daily.sub', totalReviews, shownRange)} /></div>
                    </div>
                    <BarChart id="daily" label={t('stats.daily.label', shownRange)} series={dailySeries} columns={daily} />
                    <details className="table-view"><summary>{t('stats.table')}</summary>
                        <DataTable id="daily-table" headers={[t('stats.table.day'), t('stats.daily.remembered'), t('stats.daily.struggled')]}
                                   rows={daily.map((d) => [d.title, d.values.remembered, d.values.struggled])} />
                    </details>
                </section>

                <section className="card chart-card reveal-on-scroll" aria-labelledby="time-title">
                    <div className="chart-head">
                        <div><h2 id="time-title">{t('stats.time.title')}</h2><p className="muted small" id="time-sub">{t('stats.time.sub', minutesTotal, shownRange)}</p></div>
                        {minutesTotal > 0 && <Download title={t('stats.time.title')} subtitle={t('stats.time.sub', minutesTotal, shownRange)} />}
                    </div>
                    {minutesTotal === 0 && stats.time.every((p) => p.value === 0) ? <p className="muted" id="time">{t('stats.time.none')}</p> : (
                        <>
                            <BarChart id="time" label={t('stats.time.label')} series={[{key: 'minutes', label: t('stats.time.minutes'), color: s(4)}]} columns={spent} />
                            {stats.avgSeconds != null && <p className="insight" id="time-avg">{t('stats.time.avg', Math.round(stats.avgSeconds))}</p>}
                            <details className="table-view"><summary>{t('stats.table')}</summary>
                                <DataTable id="time-table" headers={[t('stats.table.day'), t('stats.time.minutes')]} rows={spent.map((d) => [d.title, d.values.minutes])} />
                            </details>
                        </>
                    )}
                </section>

                <div className="two-col">
                    <section className="card chart-card reveal-on-scroll" aria-labelledby="trend-title">
                        <div className="chart-head"><div><h2 id="trend-title">{t('stats.trend.title')}</h2><p className="muted small">{t('stats.trend.sub')}</p></div>{trendKnown && <Download title={t('stats.trend.title')} subtitle={t('stats.trend.sub')} />}</div>
                        {trendKnown ? (
                            <>
                                <LineChart id="trend" label={t('stats.trend.label', shownRange)} name={t('stats.trend.rate')} spots={trend} max={100} format={asPercent} color={s(1)} />
                                <details className="table-view"><summary>{t('stats.table')}</summary>
                                    <DataTable id="trend-table" headers={[t('stats.table.day'), t('stats.table.accuracy'), t('stats.trend.window')]}
                                               rows={trend.map((p) => [p.title, p.value == null ? '–' : asPercent(p.value), p.rows?.[0]?.value ?? '–'])} />
                                </details>
                            </>
                        ) : <p className="muted" id="trend">{t('stats.trend.none')}</p>}
                    </section>

                    <section className="card chart-card reveal-on-scroll" aria-labelledby="answers-title">
                        <div className="chart-head"><div><h2 id="answers-title">{t('stats.answers.title')}</h2><p className="muted small">{t('stats.answers.sub', shownRange)}</p></div>{answerTotal > 0 && <Download title={t('stats.answers.title')} subtitle={t('stats.answers.sub', shownRange)} />}</div>
                        {answerTotal === 0 ? <p className="muted" id="answers">{t('stats.answers.none', shownRange)}</p> : (
                            <Donut id="answers" label={t('stats.answers.label', shownRange)} slices={answers} center={String(answerTotal)} caption={t('stats.answers.caption')} percent={fraction} />
                        )}
                    </section>
                </div>

                <div className="two-col">
                    <section className="card chart-card reveal-on-scroll" aria-labelledby="forecast-title">
                        <div className="chart-head"><div><h2 id="forecast-title">{t('stats.forecast.title')}</h2><p className="muted small">{t('stats.forecast.sub')}</p></div><Download title={t('stats.forecast.title')} subtitle={t('stats.forecast.sub')} /></div>
                        <BarChart id="forecast" label={t('stats.forecast.label')} series={[{key: 'due', label: t('stats.forecast.due'), color: s(1)}]} columns={forecast} />
                        <details className="table-view"><summary>{t('stats.table')}</summary>
                            <DataTable id="forecast-table" headers={[t('stats.table.day'), t('stats.forecast.due')]} rows={forecast.map((f) => [f.title, f.values.due])} />
                        </details>
                    </section>

                    <section className="card chart-card reveal-on-scroll" aria-labelledby="state-title">
                        <div className="chart-head"><div><h2 id="state-title">{t('stats.states.title')}</h2><p className="muted small">{t('stats.states.sub')}</p></div></div>
                        <div id="states">
                            {total === 0 ? <p className="muted">{t('stats.states.none')}</p> : (
                                <div className="stacked-bar" role="img" aria-label={parts.map((p) => `${p.label}: ${p.value}`).join(', ')}>
                                    {parts.filter((p) => p.value > 0).map((p) => <span key={p.label} style={{flex: p.value, '--c': p.color} as CSSProperties} title={`${p.label}: ${p.value}`} />)}
                                </div>
                            )}
                        </div>
                        <Legend id="states-legend" items={parts.map((p) => ({label: `${p.label} · ${p.value}${total ? ` (${fraction(p.value / total)})` : ''}`, color: p.color}))} />
                    </section>
                </div>

                <div className="two-col">
                    <section className="card chart-card reveal-on-scroll" aria-labelledby="memory-title">
                        <div className="chart-head"><div><h2 id="memory-title">{t('stats.memory.title')}</h2><p className="muted small">{t('stats.memory.sub')}</p></div>{memoryTotal > 0 && <Download title={t('stats.memory.title')} subtitle={t('stats.memory.sub')} />}</div>
                        {memoryTotal === 0 ? <p className="muted" id="memory">{t('stats.memory.none')}</p> : (
                            <>
                                <BarChart id="memory" label={t('stats.memory.label')} series={[{key: 'entries', label: t('stats.memory.entries'), color: s(3)}]} columns={memory} labelWidth={30} />
                                <details className="table-view"><summary>{t('stats.table')}</summary>
                                    <DataTable id="memory-table" headers={[t('stats.memory.span'), t('stats.memory.entries')]} rows={memory.map((m) => [m.title, m.values.entries])} />
                                </details>
                            </>
                        )}
                    </section>

                    <section className="card chart-card reveal-on-scroll" aria-labelledby="growth-title">
                        <div className="chart-head">
                            <div><h2 id="growth-title">{t('stats.growth.title')}</h2><p className="muted small">{t('stats.growth.sub')}</p></div>
                            <div className="chart-tools">{last > 0 && <span className="chip good" id="growth-gain">{t('stats.growth.gain', last - first)}</span>}{last > 0 && <Download title={t('stats.growth.title')} subtitle={t('stats.growth.sub')} />}</div>
                        </div>
                        {last === 0 ? <p className="muted" id="growth">{t('stats.growth.none')}</p> : (
                            <>
                                <LineChart id="growth" label={t('stats.growth.label')} name={t('stats.growth.entries')} spots={growth} max={niceMax(last)} format={(v) => String(Math.round(v))} color={s(3)} />
                                <details className="table-view"><summary>{t('stats.table')}</summary>
                                    <DataTable id="growth-table" headers={[t('stats.table.day'), t('stats.growth.entries')]} rows={growth.map((p) => [p.title, p.value ?? 0])} />
                                </details>
                            </>
                        )}
                    </section>
                </div>

                {studiedAtAll && (
                    <div className="two-col">
                        <section className="card chart-card reveal-on-scroll" aria-labelledby="hours-title">
                            <div className="chart-head">
                                <div><h2 id="hours-title">{t('stats.hours.title')}</h2><p className="muted small">{t('stats.hours.sub')}</p></div>
                                <div className="chart-tools"><Legend id="hours-legend" items={hourSeries} /><Download title={t('stats.hours.title')} subtitle={t('stats.hours.sub')} /></div>
                            </div>
                            <BarChart id="hours" label={t('stats.hours.label')} series={hourSeries} columns={hours} labelWidth={22} />
                            {bestHour && <p className="insight" id="hours-best">{t('stats.hours.best', bestHour.i)}</p>}
                            <details className="table-view"><summary>{t('stats.table')}</summary>
                                <DataTable id="hours-table" headers={[t('stats.hours.hour'), t('stats.daily.remembered'), t('stats.daily.struggled')]}
                                           rows={hours.map((h) => [h.title, h.values.remembered, h.values.struggled])} />
                            </details>
                        </section>

                        <section className="card chart-card reveal-on-scroll" aria-labelledby="weekdays-title">
                            <div className="chart-head">
                                <div><h2 id="weekdays-title">{t('stats.weekdays.title')}</h2><p className="muted small">{t('stats.weekdays.sub')}</p></div>
                                <div className="chart-tools"><Legend id="weekdays-legend" items={hourSeries} /><Download title={t('stats.weekdays.title')} subtitle={t('stats.weekdays.sub')} /></div>
                            </div>
                            <BarChart id="weekdays" label={t('stats.weekdays.label')} series={hourSeries} columns={weekdays} labelWidth={30} />
                            <p className="insight" id="weekdays-best">{t('stats.weekdays.best', weekday(busiest, locale, 'long'))}</p>
                            <details className="table-view"><summary>{t('stats.table')}</summary>
                                <DataTable id="weekdays-table" headers={[t('stats.table.day'), t('stats.daily.remembered'), t('stats.daily.struggled')]}
                                           rows={weekdays.map((d) => [d.title, d.values.remembered, d.values.struggled])} />
                            </details>
                        </section>
                    </div>
                )}

                <section className="card chart-card reveal-on-scroll" aria-labelledby="kinds-title">
                    <div className="chart-head"><div><h2 id="kinds-title">{t('stats.kinds.title')}</h2><p className="muted small">{t('stats.kinds.sub')}</p></div></div>
                    {byKind.length === 0 ? <p className="muted" id="kinds">{t('stats.kinds.none')}</p> : (
                        <div className="two-col rates" id="kinds">
                            <RateList id="kinds-by-type" label={t('stats.kinds.label')} rows={byKind} percent={fraction} />
                            {byLanguage.length > 1 && <RateList id="kinds-by-language" label={t('stats.kinds.label')} rows={byLanguage} percent={fraction} />}
                        </div>
                    )}
                </section>

                <section className="card chart-card reveal-on-scroll" aria-labelledby="hard-title">
                    <div className="chart-head">
                        <div><h2 id="hard-title">{t('stats.hard.title')}</h2><p className="muted small">{t('stats.hard.sub')}</p></div>
                        <Link className="btn" to="/session?mode=failed" viewTransition><Icon name="target" /> <span>{t('stats.hard.practice')}</span></Link>
                    </div>
                    {stats.hardest.some(isLeech) && <p className="insight" id="leech-tip">{t('stats.hard.tip')}</p>}
                    <ol id="hardest" className="hard-list">
                        {stats.hardest.length === 0 ? <li className="muted" style={{gridTemplateColumns: '1fr'}}>{t('stats.hard.none')}</li> : stats.hardest.map((e) => (
                            <li key={e.id}>
                                <Link to={`/entries?q=${encodeURIComponent(e.front)}`} viewTransition style={{color: 'inherit', textDecoration: 'none'}}><strong>{e.front}</strong><span className="muted">{`  →  ${e.back}`}</span></Link>
                                <span className="hard-end">
                                    <span className="chip bad">{`✗ ${e.failures}/${e.reviews}`}</span>
                                    {isLeech(e) && (paused.includes(e.id)
                                        ? <span className="chip">{t('chip.paused')}</span>
                                        : <button type="button" className="btn btn-ghost pause-hard" title={t('stats.hard.pauseHint')} onClick={() => void pause(e.id)}><Icon name="pause" /> <span>{t('menu.pause')}</span></button>)}
                                </span>
                                <div className="bar-mini"><i style={{width: `${(e.failures / worst) * 100}%`}} /></div>
                            </li>
                        ))}
                    </ol>
                </section>
            </>
        );
    }

    return (
        <main className="page wide" id="main" tabIndex={-1}>
            <div className="page-head rise">
                <div className="head-lead">
                    <Pet kind="bars" />
                    <div>
                        <p className="eyebrow">{t('stats.eyebrow')}</p>
                        <h1>{t('stats.title')}</h1>
                    </div>
                </div>
            </div>
            {error && <section id="tiles" className="stats-grid"><p className="error" role="alert">{t('stats.loadError', error)}</p></section>}
            {!stats && !error && (
                <section id="tiles" className="stats-grid" aria-label={t('stats.summary')} aria-busy="true">
                    {[0, 1, 2, 3].map((i) => <div key={i} className="card skeleton" />)}
                </section>
            )}
            {body}
        </main>
    );
}
