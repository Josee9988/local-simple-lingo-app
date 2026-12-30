import assert from 'node:assert/strict';
import {describe, it} from 'vitest';
import {capitalise, createLanguageNamer, createTranslator} from './translator';
import {translatorFor} from './test-helpers.js';

describe('createTranslator', () => {
    const bundle = {
        greeting: 'Hola, {0}', pair: '{0} → {1}', plain: 'sin parámetros',
        item_one: '{0} elemento', item_other: '{0} elementos',
        ru_one: '{0} файл', ru_few: '{0} файла', ru_many: '{0} файлов', ru_other: '{0} файла',
        only_other: '{0} cosas',
    };

    it('fills positional placeholders', () => {
        const {t} = createTranslator(bundle, 'es');
        assert.equal(t('greeting', 'Ana'), 'Hola, Ana');
        assert.equal(t('pair', 'it', 'es'), 'it → es');
        assert.equal(t('plain'), 'sin parámetros');
    });

    it('leaves a visible marker instead of crashing when a key is missing', () => {
        const {t, has} = createTranslator(bundle, 'es');
        assert.equal(t('does.not.exist'), 'does.not.exist');
        assert.equal(has('greeting'), true);
        assert.equal(has('nope'), false);
    });

    it('turns a missing argument into nothing rather than "undefined"', () => {
        const {t} = createTranslator(bundle, 'es');
        assert.equal(t('pair', 'a'), 'a → ');
    });

    it('chooses the plural form of the language', () => {
        const {tn} = createTranslator(bundle, 'es');
        assert.equal(tn('item', 1), '1 elemento');
        assert.equal(tn('item', 0), '0 elementos');
        assert.equal(tn('item', 7), '7 elementos');
    });

    it('supports languages with more plural forms', () => {
        const {tn} = createTranslator(bundle, 'ru');
        assert.equal(tn('ru', 1), '1 файл');
        assert.equal(tn('ru', 3), '3 файла');
        assert.equal(tn('ru', 5), '5 файлов');
    });

    it('falls back to the "other" form when a language lacks a form', () => {
        const {tn} = createTranslator(bundle, 'es');
        assert.equal(tn('only', 1), '1 cosas');
    });

    it('passes extra arguments after the count', () => {
        const {tn} = createTranslator({x_one: '{0} de {1}', x_other: '{1} de {0}'}, 'en');
        assert.equal(tn('x', 1, 'a'), '1 de a');
        assert.equal(tn('x', 2, 'a'), 'a de 2');
    });
});

describe('language names', () => {
    it('are written in the interface language and capitalised', () => {
        assert.equal(createLanguageNamer('es')('it'), 'Italiano');
        assert.equal(createLanguageNamer('en')('it'), 'Italian');
        assert.equal(createLanguageNamer('en')('es'), 'Spanish');
        assert.equal(createLanguageNamer('es')('en'), 'Inglés');
    });

    it('never fail: an unknown code is shown as it is, nothing as nothing', () => {
        const name = createLanguageNamer('es');
        assert.equal(name(''), '');
        assert.equal(name(null), '');
        assert.equal(name('x'), 'x');
        assert.equal(name('zz'), 'zz');
    });

    it('survives an environment without Intl.DisplayNames', () => {
        const name = createLanguageNamer('es', class { constructor() { throw new Error('unsupported'); } });
        assert.equal(name('it'), 'it');
    });

    it('capitalises with the locale rules', () => {
        assert.equal(capitalise('italiano', 'es'), 'Italiano');
        assert.equal(capitalise('', 'es'), '');
        assert.equal(capitalise('ıstanbul', 'tr'), 'Istanbul');
    });
});

describe('the shipped bundles', () => {
    for (const locale of ['es', 'en']) {
        it(`${locale}: plurals read naturally`, () => {
            const {tn} = translatorFor(locale);
            const one = tn('session.counter', 1);
            const many = tn('session.counter', 5);
            assert.match(one, /^1 /);
            assert.match(many, /^5 /);
            if (locale === 'es') assert.notEqual(one, many.replace('5', '1')); // "repasada" vs "repasadas"; "reviewed" is invariant in English
        });
    }

    it('es and en differ where they should', () => {
        assert.equal(translatorFor('es').t('nav.home'), 'Hoy');
        assert.equal(translatorFor('en').t('nav.home'), 'Today');
    });

    it('speaks six languages, each with its own plural rules', () => {
        const texts = {
            es: ['1 día seguido', '2 días seguidos'], en: ['1 day in a row', '2 days in a row'], it: ['1 giorno di fila', '2 giorni di fila'],
            de: ['1 Tag in Folge', '2 Tage in Folge'], pt: ['1 dia seguido', '2 dias seguidos'], fr: ['1 jour d\'affilée', '2 jours d\'affilée'],
        };
        for (const [locale, [one, other]] of Object.entries(texts)) {
            const {tn} = translatorFor(locale);
            assert.equal(tn('home.streak', 1), one, locale);
            assert.equal(tn('home.streak', 2), other, locale);
        }
    });

    it('French and Portuguese count zero as singular, Italian and German do not', () => {
        assert.equal(translatorFor('fr').tn('session.reviewedSoFar', 0), 'Tu as révisé 0 carte. Reviens plus tard.');
        assert.equal(translatorFor('pt').tn('session.reviewedSoFar', 0), 'Reviste 0 cartão. Volta mais tarde.');
        assert.equal(translatorFor('it').tn('session.reviewedSoFar', 0), 'Hai ripassato 0 schede. Torna più tardi.');
        assert.equal(translatorFor('de').tn('session.reviewedSoFar', 0), 'Du hast 0 Karten wiederholt. Komm später wieder.');
    });

    it('every language fills in its placeholders', () => {
        for (const locale of ['es', 'en', 'it', 'de', 'pt', 'fr']) {
            const {t} = translatorFor(locale);
            assert.match(t('session.summary', 3, 5), /3.*5/, locale);
            assert.match(t('error.duplicate', 'a', 'b'), /a.*b/, locale);
            assert.doesNotMatch(t('home.sub', 2, 4), /\{\d\}/, locale);
        }
    });

    it('messages with apostrophes keep them intact', () => {
        assert.equal(translatorFor('en').t('home.headlineDone'), 'You\'ve done your part today');
    });
});
