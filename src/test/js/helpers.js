import {readFileSync} from 'node:fs';
import {createTranslator} from '../../main/resources/static/js/translator.js';

/** A translator built from the real bundle shipped with the app. */
export function translatorFor(locale) {
    const bundle = JSON.parse(readFileSync(new URL(`../../main/resources/static/i18n/${locale}.json`, import.meta.url), 'utf8'));
    return createTranslator(bundle, locale);
}
