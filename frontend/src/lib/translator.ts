/**
 * Pure translation helpers (no DOM, no globals): the app wires them to the bundle the server embeds in the page.
 *
 * Messages use positional placeholders, `{0}`, `{1}`..., exactly like the server's messages. Plurals follow
 * the CLDR categories of the language: a message `x` may have `x_one`, `x_other` (and `x_zero`, `x_two`,
 * `x_few`, `x_many` where the language needs them); `x_other` is always the fallback.
 */
export type Arg = string | number | null | undefined;
export interface Translator {
    /** The message for `key`, or the key itself when it is missing (visible, never a crash). */
    t: (key: string, ...args: Arg[]) => string;
    /** The plural form of `key` for `count`; `{0}` is the count, the rest of the arguments follow. */
    tn: (key: string, count: number, ...args: Arg[]) => string;
    has: (key: string) => boolean;
}

export function createTranslator(bundle: Record<string, string>, locale: string): Translator {
    const plural = new Intl.PluralRules(locale);
    const format = (template: string, args: Arg[]) => template.replace(/\{(\d+)\}/g, (_, index) => String(args[Number(index)] ?? ''));
    return {
        t: (key, ...args) => format(bundle[key] ?? key, args),
        tn: (key, count, ...args) => format(bundle[`${key}_${plural.select(count)}`] ?? bundle[`${key}_other`] ?? key, [count, ...args]),
        has: (key) => key in bundle,
    };
}

/** "italiano" -> "Italiano": language names are shown capitalised wherever they stand alone. */
export function capitalise(text: string, locale: string): string {
    return text ? text.charAt(0).toLocaleUpperCase(locale) + text.slice(1) : text;
}

/** The name of a language in the interface language, via the browser's own data (so there is nothing to translate). */
export function createLanguageNamer(locale: string, DisplayNames: typeof Intl.DisplayNames = Intl.DisplayNames): (code: string | null | undefined) => string {
    let names: Intl.DisplayNames | null;
    try {
        names = new DisplayNames([locale], {type: 'language'});
    } catch {
        names = null;
    }
    return (code) => {
        if (!code) return '';
        try {
            const name = names?.of(code);
            // an unknown code comes back unchanged: show it as it is rather than dressing it up
            return name && name !== code ? capitalise(name, locale) : code;
        } catch {
            return code;
        }
    };
}
