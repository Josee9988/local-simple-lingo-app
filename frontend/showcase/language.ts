/** The languages the demo has texts for: whatever files the app ships. Only the names are read, the texts are not bundled. */
export const SUPPORTED = Object.keys(import.meta.glob('../../src/main/resources/static/i18n/*.json'))
    .map((path) => path.slice(path.lastIndexOf('/') + 1, -'.json'.length));

/** `?lang=xx` wins; otherwise the first of the browser's languages we have texts for; otherwise English, the most common. */
export function pickLanguage(search: string, preferred: readonly string[]): string {
    const asked = new URLSearchParams(search).get('lang')?.toLowerCase();
    if (asked && SUPPORTED.includes(asked)) return asked;
    return preferred.map((tag) => tag.slice(0, 2).toLowerCase()).find((code) => SUPPORTED.includes(code)) ?? 'en';
}

/** Where the demo remembers the language chosen in Settings, for as long as the tab is open. */
export const LANGUAGE_KEY = 'simplelingo.demo.language';
