import assert from 'node:assert/strict';
import {describe, it} from 'node:test';
import {dueLabel, failureRate, fold, formatInterval, formatNext, niceMax, percent, shortDate} from '../../main/resources/static/js/format.js';
import {translatorFor} from './helpers.js';

const {t} = translatorFor('es');
const english = translatorFor('en').t;

const MIN = 60;
const HOUR = 3600;
const DAY = 86_400;

describe('fold', () => {
    it('lower-cases and strips accents like the server does', () => {
        assert.equal(fold('Perché'), 'perche');
        assert.equal(fold('¿Dónde ESTÁ?'), '¿donde esta?');
        assert.equal(fold('año'), 'ano');
    });
    it('copes with null and undefined', () => {
        assert.equal(fold(null), '');
        assert.equal(fold(undefined), '');
    });
});

describe('formatInterval', () => {
    it('is "ahora" below a minute or for nonsense', () => {
        assert.equal(formatInterval(0, t), 'ahora');
        assert.equal(formatInterval(59, t), 'ahora');
        assert.equal(formatInterval(Number.NaN, t), 'ahora');
        assert.equal(formatInterval(undefined, t), 'ahora');
    });
    it('uses the largest sensible unit', () => {
        assert.equal(formatInterval(10 * MIN, t), '10 min');
        assert.equal(formatInterval(3 * HOUR, t), '3 h');
        assert.equal(formatInterval(3 * DAY, t), '3 d');
        assert.equal(formatInterval(45 * DAY, t), '45 d');
        assert.equal(formatInterval(90 * DAY, t), '3 m');
        assert.equal(formatInterval(400 * DAY, t), '1.1 a');
        assert.equal(formatInterval(365 * DAY, t), '1 a');
    });
});

describe('formatNext', () => {
    it('uses the clock for later today and the calendar for later days', () => {
        assert.equal(formatNext({seconds: 600, days: 0}, t), '10 min');
        assert.equal(formatNext({seconds: 3 * HOUR, days: 1}, t), 'mañana');
        assert.equal(formatNext({seconds: 3 * DAY, days: 3}, t), '3 d');
        assert.equal(formatNext({seconds: 20 * DAY, days: 20}, t), '20 d');
    });
});

describe('dueLabel', () => {
    const now = Date.parse('2026-03-10T09:00:00Z');
    it('says "nueva" for entries never studied, whatever the date', () => {
        assert.equal(dueLabel('2020-01-01T00:00:00Z', 'NEW', t, now), 'nueva');
    });
    it('says "ahora" when already due', () => {
        assert.equal(dueLabel('2026-03-10T08:00:00Z', 'REVIEW', t, now), 'ahora');
    });
    it('counts minutes, then "mañana", then days', () => {
        assert.equal(dueLabel('2026-03-10T09:10:00Z', 'LEARNING', t, now), 'en 10 min');
        assert.equal(dueLabel('2026-03-10T15:00:00Z', 'REVIEW', t, now), 'mañana');
        assert.equal(dueLabel('2026-03-15T09:00:00Z', 'REVIEW', t, now), 'en 5 d');
    });
});

describe('numbers', () => {
    it('percent rounds and tolerates missing data', () => {
        assert.equal(percent(0.873), '87 %');
        assert.equal(percent(1), '100 %');
        assert.equal(percent(null), '–');
        assert.equal(percent(Number.NaN), '–');
    });
    it('failureRate is zero without reviews', () => {
        assert.equal(failureRate(0, 0), 0);
        assert.equal(failureRate(10, 3), 0.3);
    });
    it('niceMax rounds chart limits up to tidy values', () => {
        assert.equal(niceMax(0), 4);
        assert.equal(niceMax(3), 4);
        assert.equal(niceMax(7), 8);
        assert.equal(niceMax(23), 24);
        assert.equal(niceMax(140), 160);
        for (const value of [1, 5, 9, 17, 41, 99, 123, 1000, 12_345]) {
            const max = niceMax(value);
            assert.ok(max >= value, `niceMax(${value}) must not cut the data`);
            assert.ok(max < value * 1.6 + 4, `niceMax(${value}) = ${max} wastes too much room`);
            assert.ok(Number.isInteger(max / 4), `niceMax(${value}) = ${max} must give whole-number ticks`);
        }
    });
});

describe('shortDate', () => {
    it('formats an ISO date without timezone shifts, in the interface language', () => {
        assert.match(shortDate('2026-03-10', 'es'), /^10 mar/);
        assert.match(shortDate('2026-12-01', 'es'), /^1 dic/);
        assert.match(shortDate('2026-03-10', 'en'), /Mar 10|10 Mar/);
    });
});

describe('the same helpers speak every interface language', () => {
    it('intervals', () => {
        assert.equal(formatInterval(600, english), '10 min');
        assert.equal(formatInterval(0, english), 'now');
        assert.equal(formatNext({seconds: 3 * HOUR, days: 1}, english), 'tomorrow');
        assert.equal(formatInterval(90 * DAY, english), '3 mo');
        assert.equal(formatInterval(400 * DAY, english), '1.1 y');
    });
    it('due labels', () => {
        const now = Date.parse('2026-03-10T09:00:00Z');
        assert.equal(dueLabel('2026-03-15T09:00:00Z', 'REVIEW', english, now), 'in 5 d');
        assert.equal(dueLabel('2026-03-10T09:10:00Z', 'LEARNING', english, now), 'in 10 min');
        assert.equal(dueLabel('2026-03-10T08:00:00Z', 'REVIEW', english, now), 'now');
    });
});
