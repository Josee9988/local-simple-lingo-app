import assert from 'node:assert/strict';
import {describe, it} from 'node:test';
import {highest, LEVELS, pickTip, TIPS, tipsFor} from '../../main/resources/static/js/tips.js';
import {translatorFor} from './helpers.js';

describe('tipsFor', () => {
    it('gives a beginner beginner advice and an advanced learner none of it', () => {
        const beginner = tipsFor('A1').map((tip) => tip.key);
        const advanced = tipsFor('C1').map((tip) => tip.key);
        assert.ok(beginner.includes('tip.words'));
        assert.ok(!advanced.includes('tip.words'), 'a C1 learner must not be told how many words to start with');
        assert.ok(!advanced.includes('tip.sentences'));
        assert.ok(advanced.includes('tip.nuance'));
        assert.ok(!beginner.includes('tip.nuance'));
    });

    it('never leaves a level without tips', () => {
        for (const level of LEVELS) assert.ok(tipsFor(level).length >= 3, `${level} has too few tips`);
    });

    it('with no level known, offers only what suits everyone', () => {
        const universal = tipsFor(null).map((tip) => tip.key);
        assert.ok(universal.length >= 3);
        assert.ok(!universal.includes('tip.words'));
        assert.ok(!universal.includes('tip.nuance'));
        assert.deepEqual(tipsFor('??'), tipsFor(null));
    });
});

describe('highest', () => {
    it('picks the best level and ignores gaps', () => {
        assert.equal(highest(['A2', 'C1', 'B1']), 'C1');
        assert.equal(highest([null, 'A1']), 'A1');
        assert.equal(highest([null, undefined]), null);
        assert.equal(highest([]), null);
    });
});

describe('pickTip', () => {
    it('is stable within a day and changes between days', () => {
        const morning = pickTip('B1', new Date(2026, 2, 10, 8));
        const evening = pickTip('B1', new Date(2026, 2, 10, 22));
        assert.equal(morning.key, evening.key);
        const days = new Set(Array.from({length: 14}, (_, i) => pickTip('B1', new Date(2026, 2, 1 + i)).key));
        assert.ok(days.size > 2, 'tips rotate');
    });

    it('only ever returns a tip that suits the level', () => {
        for (const level of [...LEVELS, null]) {
            const allowed = new Set(tipsFor(level).map((tip) => tip.key));
            for (let day = 1; day <= 30; day++) assert.ok(allowed.has(pickTip(level, new Date(2026, 5, day)).key));
        }
    });
});

describe('the tips are translated', () => {
    for (const locale of ['es', 'en']) {
        it(`${locale} has a text for every tip`, () => {
            const {has, t} = translatorFor(locale);
            for (const tip of TIPS) {
                assert.ok(has(tip.key), `${tip.key} missing in ${locale}`);
                assert.ok(t(tip.key).length > 20);
            }
        });
    }
});
