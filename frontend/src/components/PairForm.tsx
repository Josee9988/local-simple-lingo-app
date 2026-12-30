import {useEffect, useRef, useState, type FormEvent, type KeyboardEvent} from 'react';
import {loadDictionary, type Dictionary} from '../lib/dictionary';
import {useSuggestions} from '../lib/suggest';
import {useApp} from '../context/AppContext';
import {useColumns} from '../context/Columns';

/**
 * Two-box add form without a submit button: Enter in the left box jumps to the right one, Enter in the right box
 * saves. It follows the column order (the language you study on the left or on the right), names both languages in
 * its placeholders and labels, lets you pick the language when several are studied and none is in focus, and keeps
 * what you type in the browser so a closed tab does not lose it.
 */
export function PairForm({formId, frontId, backId, draftKey, required = false, autoFocus = false, onAdd}: {
    formId: string;
    frontId: string;
    backId: string;
    draftKey: string;
    required?: boolean;
    autoFocus?: boolean;
    /** Saves the pair; resolves true when it worked (the form then clears and focuses the first box). */
    onAdd: (front: string, back: string, language: string | null) => Promise<boolean>;
}) {
    const {t, languages, scope, base, languageName, defaultLanguage} = useApp();
    const {sides} = useColumns();
    const storageKey = `simplelingo.draft.${draftKey}`;
    const [values, setValues] = useState<{front: string; back: string}>(() => {
        try {
            const saved = JSON.parse(localStorage.getItem(storageKey) ?? '{}') as Partial<{front: string; back: string}>;
            return {front: saved.front ?? '', back: saved.back ?? ''};
        } catch {
            return {front: '', back: ''};
        }
    });
    const [chosen, setChosen] = useState<string | null>(null);
    const form = useRef<HTMLFormElement>(null);

    const picker = languages.length > 1 && !scope;
    const language = (picker ? chosen ?? languages[0]?.code : defaultLanguage()) ?? null;

    // ---- translation suggestions ----
    // The box on the left is the one typed first, so the dictionary goes from its language to the other box's.
    const wanted = useSuggestions();
    const [left, right] = sides;
    const leftLanguage = left === 'front' ? language : base;
    const rightLanguage = left === 'front' ? base : language;
    const [dictionary, setDictionary] = useState<Dictionary | null>(null);
    const [suggestion, setSuggestion] = useState<string | null>(null);
    const latest = useRef({values, dictionary, suggestion, left, right});
    latest.current = {values, dictionary, suggestion, left, right};
    const pause = useRef(0);

    useEffect(() => {
        setSuggestion(null);
        setDictionary(null);
        if (!wanted || !leftLanguage || !rightLanguage || leftLanguage === rightLanguage) return;
        let current = true;
        void loadDictionary(leftLanguage, rightLanguage).then((loaded) => current && setDictionary(loaded));
        return () => { current = false; };
    }, [wanted, leftLanguage, rightLanguage]);

    /** Puts the translation of the word in the left box into the right one, unless the learner has written there. */
    const suggest = () => {
        const {values: now, dictionary: words, suggestion: ours, left: from, right: to} = latest.current;
        if (!words) return;
        const found = words.lookup(now[from]);
        const rightIsOurs = ours !== null && now[to] === ours;
        if (found && (now[to] === '' || rightIsOurs)) {
            if (now[to] !== found) setValues({...now, [to]: found});
            setSuggestion(found);
        } else if (!found && rightIsOurs) {
            setValues({...now, [to]: ''});
            setSuggestion(null);
        }
    };

    useEffect(() => {
        // a suggestion is not something you wrote: it is not kept as a draft
        const draft = suggestion !== null && values[right] === suggestion ? {...values, [right]: ''} : values;
        try {
            if (draft.front || draft.back) localStorage.setItem(storageKey, JSON.stringify(draft));
            else localStorage.removeItem(storageKey);
        } catch {
            // storage unavailable: the draft just is not kept
        }
    }, [values, storageKey, suggestion, right]);

    useEffect(() => {
        if (autoFocus && matchMedia('(pointer: fine)').matches) form.current?.querySelector<HTMLInputElement>('input:not([name=language])')?.focus();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    const submit = async (event: FormEvent) => {
        event.preventDefault();
        if (!values.front.trim() || !values.back.trim()) return;
        // Clear and refocus at once, so the next entry can be typed while this one is still being saved;
        // if saving fails, what was typed comes back (unless the boxes already hold something new).
        const sent = values;
        setValues({front: '', back: ''});
        setSuggestion(null);
        form.current?.querySelector<HTMLInputElement>('input:not([name=language])')?.focus();
        if (!(await onAdd(sent.front, sent.back, language))) {
            setValues((current) => (current.front || current.back ? current : sent));
        }
    };

    const onKey = (event: KeyboardEvent<HTMLFormElement>) => {
        const target = event.target as HTMLElement;
        // Enter while composing (Japanese, Chinese...) only confirms the word
        if (event.key !== 'Enter' || target.tagName !== 'INPUT' || event.nativeEvent.isComposing) return;
        event.preventDefault();
        const inputs = [...(form.current?.querySelectorAll<HTMLInputElement>('input:not([name=language])') ?? [])];
        const empty = inputs.filter((box) => !box.value.trim());
        if (empty.length === 1) empty[0].focus();
        else if (target === inputs[0]) inputs[1]?.focus();
        else form.current?.requestSubmit(); // a form with two text fields and no submit button does not do this by itself
    };

    const input = (side: 'front' | 'back') => {
        const studied = side === 'front';
        const own = languageName(studied ? language : base);
        const suggested = side === right && suggestion !== null && values[side] === suggestion;
        return (
            <input key={side} id={studied ? frontId : backId} name={side} required={required} value={values[side]} className={suggested ? 'suggested' : undefined}
                   placeholder={studied ? t('form.frontPlaceholder', own) : t('form.backPlaceholder', own)}
                   aria-label={t('entry.front', own)} lang={(studied ? language : base) ?? undefined}
                   onChange={(event) => {
                       setValues((current) => ({...current, [side]: event.target.value}));
                       if (side === left) {
                           // look the word up a moment after the last key, so partial words do not flicker in the other box
                           clearTimeout(pause.current);
                           pause.current = window.setTimeout(suggest, 170);
                       }
                   }}
                   onBlur={side === left ? () => { clearTimeout(pause.current); suggest(); } : undefined}
                   onFocus={side === right ? (event) => {
                       // arriving at a suggestion selects it: type to replace it, press Enter to keep it
                       const box = event.currentTarget;
                       setTimeout(() => { if (latest.current.suggestion !== null && box.value === latest.current.suggestion) box.select(); }, 0);
                   } : undefined} />
        );
    };

    return (
        <form ref={form} id={formId} className="add-row" autoComplete="off" style={formId === 'quick-add' ? {marginTop: '.8rem'} : undefined}
              onSubmit={submit} onKeyDown={onKey}>
            {picker && (
                <select name="language" className="lang-select" aria-label={t('form.language')} value={language ?? ''} onChange={(event) => setChosen(event.target.value)}>
                    {languages.map((l) => <option key={l.code} value={l.code}>{languageName(l.code)}</option>)}
                </select>
            )}
            {sides.map(input)}
            <span className="sr-only" role="status">{suggestion !== null && values[right] === suggestion ? t('dict.suggested', suggestion) : ''}</span>
        </form>
    );
}
