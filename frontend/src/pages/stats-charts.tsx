import {useEffect, useRef, useState, type CSSProperties, type KeyboardEvent} from 'react';
import {niceMax} from '../lib/format';

/**
 * The charts of the statistics page. They are hand-built SVG: a quiet grid, per-column tooltips (hover and keyboard
 * focus) and, next to each one, a table view, so nothing is conveyed by colour alone. One SVG unit is one CSS pixel,
 * so the text keeps its size in narrow cards.
 */
const H = 220;
const M = {left: 34, right: 6, top: 10, bottom: 26};

export interface Series {
    key: string;
    label: string;
    color: string;
}
export interface Column {
    label: string;
    title: string;
    values: Record<string, number>;
}

function useWidth<T extends HTMLElement>() {
    const ref = useRef<T>(null);
    const [width, setWidth] = useState(0);
    useEffect(() => {
        const element = ref.current;
        if (!element) return;
        setWidth(element.clientWidth);
        const observer = new ResizeObserver(() => requestAnimationFrame(() => setWidth(element.clientWidth)));
        observer.observe(element);
        return () => observer.disconnect();
    }, []);
    return [ref, width] as const;
}

/** A chart is one tab stop: the arrows walk along its points, so a year of days is not hundreds of presses of Tab. */
function keyboard(count: number, label: string, setActive: (update: (at: number | null) => number | null) => void) {
    const last = count - 1;
    return {
        tabIndex: 0,
        role: 'group',
        'aria-label': label,
        onFocus: () => setActive((at) => at ?? last),
        onBlur: () => setActive(() => null),
        onKeyDown: (event: KeyboardEvent) => {
            const to: Record<string, (at: number) => number> = {ArrowLeft: (at) => at - 1, ArrowRight: (at) => at + 1, Home: () => 0, End: () => last};
            const move = to[event.key];
            if (!move) return;
            event.preventDefault();
            setActive((at) => Math.min(last, Math.max(0, move(at ?? last))));
        },
    };
}

export function BarChart({id, label, series, columns, labelWidth = 48}: {id: string; label: string; series: Series[]; columns: Column[]; labelWidth?: number}) {
    const [host, measured] = useWidth<HTMLDivElement>();
    const [active, setActive] = useState<number | null>(null);
    const W = Math.max(measured || 640, 260);
    const totals = columns.map((c) => series.reduce((sum, s) => sum + (c.values[s.key] ?? 0), 0));
    const max = niceMax(Math.max(...totals, 1));
    const plotW = W - M.left - M.right;
    const plotH = H - M.top - M.bottom;
    const slot = plotW / columns.length;
    const barW = Math.min(slot * 0.66, 26);
    const labelEvery = Math.max(1, Math.ceil(labelWidth / slot));
    const y = (v: number) => M.top + plotH - (v / max) * plotH;
    const cx = (i: number) => M.left + slot * i + slot / 2;

    return (
        <div className="chart" id={id} ref={host} {...keyboard(columns.length, label, setActive)}>
            <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={label}>
                <g className="grid">
                    {[0, 1, 2, 3, 4].map((i) => {
                        const value = (max / 4) * i;
                        return (
                            <g key={i}>
                                <line x1={M.left} x2={W - M.right} y1={y(value)} y2={y(value)} />
                                <text x={M.left - 8} y={y(value) + 4} textAnchor="end">{Math.round(value)}</text>
                            </g>
                        );
                    })}
                </g>
                {columns.map((column, i) => {
                    let top = y(0);
                    return (
                        <g key={i}>
                            {series.map((s) => {
                                const value = column.values[s.key] ?? 0;
                                if (value <= 0) return null;
                                const height = Math.max((value / max) * plotH - 2, 2); // 2px surface gap between fills
                                top -= height + 2;
                                return <rect key={s.key} className={`bar${active === i ? ' on' : ''}`} data-col={i} x={cx(i) - barW / 2} y={top + 2} width={barW} height={height} rx={3} fill={s.color} style={{'--i': i} as CSSProperties} />;
                            })}
                            {i % labelEvery === 0 && i + labelEvery <= columns.length + 1 && <text x={cx(i)} y={H - 8} textAnchor="middle">{column.label}</text>}
                            <rect className="hit" x={M.left + slot * i} y={M.top} width={slot} height={plotH + 4} onPointerEnter={() => setActive(i)} onPointerLeave={() => setActive(null)} />
                        </g>
                    );
                })}
            </svg>
            <div className={`tooltip${active !== null ? ' on' : ''}`} role="status"
                 style={active !== null ? {left: `${(cx(active) / W) * 100}%`, top: `${(y(totals[active]) / H) * 100}%`} : undefined}>
                {active !== null && (
                    <>
                        <strong>{columns[active].title}</strong>
                        {series.map((s) => (
                            <div key={s.key} style={{'--c': s.color} as CSSProperties}><span><i />{s.label}</span><b>{columns[active].values[s.key] ?? 0}</b></div>
                        ))}
                    </>
                )}
            </div>
        </div>
    );
}

/** One point of a line chart; {@code value} is null on a day without data (the line breaks there). */
export interface Spot {
    label: string;
    title: string;
    value: number | null;
    /** What the tooltip lists besides the value. */
    rows?: {label: string; value: string}[];
}

/** A line over time with a soft area under it. {@code max} is the top of the axis; {@code format} writes an axis or tooltip value. */
export function LineChart({id, label, name, spots, max, format, color, area = true}: {
    id: string; label: string; name: string; spots: Spot[]; max: number; format: (value: number) => string; color: string; area?: boolean;
}) {
    const [host, measured] = useWidth<HTMLDivElement>();
    const [active, setActive] = useState<number | null>(null);
    const W = Math.max(measured || 640, 260);
    const plotW = W - M.left - M.right;
    const plotH = H - M.top - M.bottom;
    const slot = plotW / spots.length;
    const labelEvery = Math.max(1, Math.ceil(48 / slot));
    const y = (v: number) => M.top + plotH - (Math.min(v, max) / max) * plotH;
    const cx = (i: number) => M.left + slot * i + slot / 2;

    // runs of consecutive points: a missing day breaks the line instead of drawing a false slope
    const runs: number[][] = [];
    spots.forEach((spot, i) => {
        if (spot.value == null) return;
        if (i > 0 && spots[i - 1].value != null) runs[runs.length - 1].push(i);
        else runs.push([i]);
    });
    const line = (run: number[]) => run.map((i, n) => `${n ? 'L' : 'M'}${cx(i).toFixed(1)} ${y(spots[i].value as number).toFixed(1)}`).join(' ');
    const fill = (run: number[]) => `${line(run)} L${cx(run[run.length - 1]).toFixed(1)} ${y(0)} L${cx(run[0]).toFixed(1)} ${y(0)} Z`;
    const tip = active === null ? null : spots[active];

    return (
        <div className="chart" id={id} ref={host} {...keyboard(spots.length, label, setActive)}>
            <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={label} style={{'--c': color} as CSSProperties}>
                <g className="grid">
                    {[0, 1, 2, 3, 4].map((i) => {
                        const value = (max / 4) * i;
                        return (
                            <g key={i}>
                                <line x1={M.left} x2={W - M.right} y1={y(value)} y2={y(value)} />
                                <text x={M.left - 8} y={y(value) + 4} textAnchor="end">{format(value)}</text>
                            </g>
                        );
                    })}
                </g>
                {area && runs.filter((run) => run.length > 1).map((run) => <path key={`a${run[0]}`} className="area" d={fill(run)} />)}
                {runs.filter((run) => run.length > 1).map((run) => <path key={`l${run[0]}`} className="line" d={line(run)} pathLength={1} />)}
                {spots.map((spot, i) => (
                    <g key={i}>
                        {active === i && <line className="guide" x1={cx(i)} x2={cx(i)} y1={M.top} y2={M.top + plotH} />}
                        {spot.value != null && (spots.length <= 40 || active === i) && <circle className={`dot${active === i ? ' on' : ''}`} cx={cx(i)} cy={y(spot.value)} r={active === i ? 5 : 3.5} />}
                        {i % labelEvery === 0 && i + labelEvery <= spots.length + 1 && <text x={cx(i)} y={H - 8} textAnchor="middle">{spot.label}</text>}
                        <rect className="hit" x={M.left + slot * i} y={M.top} width={slot} height={plotH + 4} onPointerEnter={() => setActive(i)} onPointerLeave={() => setActive(null)} />
                    </g>
                ))}
            </svg>
            <div className={`tooltip${tip ? ' on' : ''}`} role="status"
                 style={active !== null && tip ? {left: `${(cx(active) / W) * 100}%`, top: `${(y(tip.value ?? 0) / H) * 100}%`} : undefined}>
                {tip && (
                    <>
                        <strong>{tip.title}</strong>
                        <div style={{'--c': color} as CSSProperties}><span><i />{name}</span><b>{tip.value == null ? '–' : format(tip.value)}</b></div>
                        {tip.rows?.map((row) => <div key={row.label}><span>{row.label}</span><b>{row.value}</b></div>)}
                    </>
                )}
            </div>
        </div>
    );
}

export interface Day {
    date: string;
    reviews: number;
}

/** The study calendar: one square per day, a column per week, darker the more reviews. */
export function Heatmap({id, label, days, locale, tip}: {id: string; label: string; days: Day[]; locale: string; tip: (day: Day) => string}) {
    const [host, measured] = useWidth<HTMLDivElement>();
    const [active, setActive] = useState<number | null>(null);
    const LEFT = 34;
    const TOP = 20;
    const [year, month, date] = days[0].date.split('-').map(Number);
    const offset = (new Date(year, month - 1, date).getDay() + 6) % 7; // Monday on top
    const columns = Math.ceil((offset + days.length) / 7);
    const W = Math.max(measured || 640, 260);
    const roomy = Math.floor((W - LEFT - 3 * (columns - 1)) / columns);
    const GAP = roomy >= 10 ? 3 : 2; // on a phone every pixel counts
    const cell = Math.max(6, Math.min(18, Math.floor((W - LEFT - GAP * (columns - 1)) / columns)));
    const width = LEFT + columns * (cell + GAP);
    const height = TOP + 7 * (cell + GAP);
    const peak = Math.max(...days.map((d) => d.reviews), 1);
    const level = (reviews: number) => (reviews === 0 ? 0 : Math.ceil((4 * reviews) / peak));
    const spot = (i: number) => ({x: LEFT + Math.floor((offset + i) / 7) * (cell + GAP), y: TOP + ((offset + i) % 7) * (cell + GAP)});

    // a month's name above the first week it starts in, unless the previous name is too close
    const months: {x: number; name: string}[] = [];
    let last = -1;
    let lastColumn = -9;
    days.forEach((d, i) => {
        const [y, m, dd] = d.date.split('-').map(Number);
        const column = Math.floor((offset + i) / 7);
        if (m !== last && (dd <= 7 || i === 0)) {
            last = m;
            if (column - lastColumn >= 3) {
                months.push({x: LEFT + column * (cell + GAP), name: new Date(y, m - 1, 1).toLocaleDateString(locale, {month: 'short'}).replace('.', '')});
                lastColumn = column;
            }
        }
    });
    const current = active === null ? null : spot(active);

    return (
        <div className="chart heat" id={id} ref={host} style={{minHeight: 0}} {...keyboard(days.length, label, setActive)}>
            <svg width={width} height={height} viewBox={`0 0 ${width} ${height}`} role="img" aria-label={label} style={{maxWidth: '100%', height: 'auto'}}>
                {[0, 2, 4].map((row) => (
                    <text key={row} x={LEFT - 8} y={TOP + row * (cell + GAP) + cell / 2 + 4} textAnchor="end">
                        {new Date(2024, 0, 1 + row).toLocaleDateString(locale, {weekday: 'short'}).replace('.', '')}
                    </text>
                ))}
                {months.map((m) => <text key={m.x} x={m.x} y={TOP - 7}>{m.name}</text>)}
                {days.map((d, i) => {
                    const {x, y} = spot(i);
                    return <rect key={d.date} className={`cell lv${level(d.reviews)}${i === days.length - 1 ? ' today' : ''}${active === i ? ' on' : ''}`} x={x} y={y} width={cell} height={cell} rx={Math.min(4, cell / 3)}
                                 onPointerEnter={() => setActive(i)} onPointerLeave={() => setActive(null)} />;
                })}
            </svg>
            <div className={`tooltip${active !== null ? ' on' : ''}`} role="status"
                 style={current ? {left: `${((current.x + cell / 2) / width) * 100}%`, top: `${(current.y / height) * 100}%`} : undefined}>
                {active !== null && <><strong>{shortDay(days[active].date, locale)}</strong><span>{tip(days[active])}</span></>}
            </div>
        </div>
    );
}

function shortDay(iso: string, locale: string) {
    const [year, month, day] = iso.split('-').map(Number);
    return new Date(year, month - 1, day).toLocaleDateString(locale, {weekday: 'short', day: 'numeric', month: 'short'});
}

export interface Slice {
    key: string;
    label: string;
    value: number;
    color: string;
}

/** A ring split into parts, with the share of each one listed next to it. */
export function Donut({id, label, slices, center, caption, percent}: {id: string; label: string; slices: Slice[]; center: string; caption: string; percent: (fraction: number) => string}) {
    const [active, setActive] = useState<string | null>(null);
    const total = slices.reduce((n, s) => n + s.value, 0);
    const R = 62;
    const C = 2 * Math.PI * R;
    const shown = slices.filter((s) => s.value > 0);
    const gap = shown.length > 1 ? 3 : 0;
    let start = 0;
    const focus = slices.find((s) => s.key === active);

    return (
        <div className="donut" id={id}>
            <svg viewBox="0 0 170 170" role="img" aria-label={`${label}: ${slices.map((s) => `${s.label} ${s.value}`).join(', ')}`}>
                <circle className="ring" cx="85" cy="85" r={R} />
                <g transform="rotate(-90 85 85)">
                    {shown.map((s, i) => {
                        const length = (s.value / total) * C;
                        const at = start;
                        start += length;
                        return <circle key={s.key} className={`slice${active && active !== s.key ? ' dim' : ''}`} cx="85" cy="85" r={R} stroke={s.color}
                                       strokeDasharray={`${Math.max(length - gap, 1)} ${C}`} strokeDashoffset={-at} style={{'--i': i} as CSSProperties}
                                       onPointerEnter={() => setActive(s.key)} onPointerLeave={() => setActive(null)} />;
                    })}
                </g>
                <text className="big" x="85" y="86" textAnchor="middle">{focus ? percent(focus.value / total) : center}</text>
                <text className="cap" x="85" y="106" textAnchor="middle">{focus ? focus.label : caption}</text>
            </svg>
            <ul className="donut-legend">
                {slices.map((s) => (
                    <li key={s.key} style={{'--c': s.color} as CSSProperties} className={active && active !== s.key ? 'dim' : ''}
                        onPointerEnter={() => setActive(s.key)} onPointerLeave={() => setActive(null)}>
                        <i /><span>{s.label}</span><b>{s.value}</b><span className="muted">{total ? percent(s.value / total) : '–'}</span>
                    </li>
                ))}
            </ul>
        </div>
    );
}

export interface Rate {
    key: string;
    label: string;
    rate: number;
    note: string;
}

/** Horizontal bars of a share (0 to 1), best first, each with its own caption. */
export function RateList({id, label, rows, percent}: {id: string; label: string; rows: Rate[]; percent: (fraction: number) => string}) {
    return (
        <ul className="rate-list" id={id} aria-label={label}>
            {rows.map((row, i) => (
                <li key={row.key} style={{'--i': i, '--c': row.rate >= 0.85 ? 'var(--series-3)' : row.rate >= 0.65 ? 'var(--series-1)' : 'var(--series-2)'} as CSSProperties}>
                    <span className="name">{row.label}</span>
                    <div className="track" aria-hidden="true"><i style={{width: `${Math.max(row.rate * 100, 2)}%`}} /></div>
                    <b>{percent(row.rate)}</b>
                    <span className="muted small note">{row.note}</span>
                </li>
            ))}
        </ul>
    );
}

export function DataTable({id, headers, rows}: {id: string; headers: string[]; rows: (string | number)[][]}) {
    return (
        <div id={id}>
            <table>
                <thead><tr>{headers.map((h) => <th key={h}>{h}</th>)}</tr></thead>
                <tbody>{rows.map((row, i) => <tr key={i}>{row.map((cell, j) => <td key={j}>{String(cell)}</td>)}</tr>)}</tbody>
            </table>
        </div>
    );
}

export function Legend({id, items}: {id: string; items: {label: string; color: string}[]}) {
    return <div className="legend" id={id}>{items.map(({label, color}) => <span key={label} style={{'--c': color} as CSSProperties}><i />{label}</span>)}</div>;
}
