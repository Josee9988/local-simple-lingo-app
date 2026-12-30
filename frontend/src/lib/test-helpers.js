import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {createTranslator} from './translator';

/** A translator built from the real bundle shipped with the app (vitest runs from the frontend folder). */
export function translatorFor(locale) {
    const bundle = JSON.parse(readFileSync(resolve(process.cwd(), `../src/main/resources/static/i18n/${locale}.json`), 'utf8'));
    return createTranslator(bundle, locale);
}
