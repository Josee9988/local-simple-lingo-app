import {useMemo} from 'react';
import {useApp} from '../context/AppContext';
import {Icon} from './Icon';
import {LEVELS} from '../lib/tips';
import type {Level} from '../lib/types';

/** The most commonly studied languages: offered first, so nobody scrolls through 180 names to find Italian. */
const COMMON = ['en', 'es', 'fr', 'de', 'it', 'pt', 'nl', 'ja', 'zh', 'ko', 'ru', 'ar', 'pl', 'sv', 'tr'];

/**
 * Options for a language <select>, named in the interface language. The common ones come first, the rest follow
 * alphabetically. Codes the browser has no name for (it just echoes the code back) are left out, unless one of them
 * is already selected, and so are repeated names.
 */
export function LanguageOptions({codes, selected}: {codes: string[]; selected?: string | null}) {
    const {languageName, locale, t} = useApp();
    const {common, rest, named} = useMemo(() => {
        const seen = new Set<string>();
        const named = codes
            .map((code) => ({code, name: languageName(code)}))
            .filter(({code, name}) => code === selected || (name.toLowerCase() !== code && !seen.has(name) && seen.add(name) !== undefined))
            .sort((a, b) => a.name.localeCompare(b.name, locale));
        return {
            named,
            common: named.filter(({code}) => COMMON.includes(code)),
            rest: named.filter(({code}) => !COMMON.includes(code)),
        };
    }, [codes, selected, languageName, locale]);

    const option = ({code, name}: {code: string; name: string}) => <option key={code} value={code}>{name}</option>;
    if (common.length < 3 || common.length === named.length) return <>{named.map(option)}</>;
    return (
        <>
            <optgroup label={t('lang.common')}>{common.map(option)}</optgroup>
            <optgroup label={t('lang.all')}>{rest.map(option)}</optgroup>
        </>
    );
}

export function LevelSelect({value, label, onChange}: {value: Level | null; label: string; onChange: (level: Level | null) => void}) {
    const {t} = useApp();
    return (
        <select aria-label={label} className="level-select" value={value ?? ''} onChange={(event) => onChange((event.target.value || null) as Level | null)}>
            <option value="">{t('welcome.levelUnknown')}</option>
            {LEVELS.map((level) => <option key={level} value={level}>{t(`level.${level}`)}</option>)}
        </select>
    );
}

export interface LanguageRow {
    code: string;
    level: Level | null;
    entries?: number;
    /** Entries that block changing or removing the language; defaults to all of them. */
    fixed?: number;
}

/**
 * Editable list of the languages being studied, used by the welcome steps and by Settings.
 * The caller decides what each change does (keep it in memory, or call the API): this only draws the rows.
 */
export function LanguageRows({rows, catalog, onLevel, onRemove, onChangeLanguage}: {
    rows: LanguageRow[];
    catalog: string[];
    onLevel: (code: string, level: Level | null) => void;
    onRemove: (code: string) => void;
    onChangeLanguage?: (from: string, to: string) => void;
}) {
    const {t, tn, languageName} = useApp();
    return (
        <>
            {rows.map((row) => {
                const blocked = (row.fixed ?? row.entries ?? 0) > 0;
                const available = catalog.filter((code) => code === row.code || !rows.some((r) => r.code === code));
                return (
                    <div className="lang-row" key={row.code}>
                        <select aria-label={t('welcome.languageLabel')} className="lang-select-row" value={row.code}
                                disabled={!onChangeLanguage || blocked} onChange={(event) => onChangeLanguage?.(row.code, event.target.value)}>
                            <LanguageOptions codes={available} selected={row.code} />
                        </select>
                        <LevelSelect value={row.level} label={t('welcome.levelLabel')} onChange={(level) => onLevel(row.code, level)} />
                        {row.entries != null ? <span className="muted small">{tn('settings.entriesIn', row.entries)}</span> : null}
                        <button type="button" className="icon-btn" disabled={blocked || rows.length < 1}
                                title={blocked ? t('settings.removeBlocked') : t('common.remove')} aria-label={`${t('common.remove')}: ${languageName(row.code)}`}
                                onClick={() => onRemove(row.code)}>
                            <Icon name="trash" />
                        </button>
                    </div>
                );
            })}
        </>
    );
}
