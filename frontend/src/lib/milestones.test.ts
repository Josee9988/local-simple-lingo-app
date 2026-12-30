import assert from 'node:assert/strict';
import {beforeEach, describe, it} from 'vitest';
import {checkMilestones, crossed, loadSeen, saveSeen} from './milestones';

describe('crossed', () => {
    it('celebrates nothing the first time: old progress is not a surprise', () => {
        assert.deepEqual(crossed(null, {streak: 50, reviews: 5000}), []);
    });

    it('names the highest milestone passed of each kind since last time', () => {
        assert.deepEqual(crossed({streak: 5, reviews: 90}, {streak: 7, reviews: 120}), [{kind: 'streak', value: 7}, {kind: 'reviews', value: 100}]);
        assert.deepEqual(crossed({streak: 2, reviews: 900}, {streak: 31, reviews: 900}), [{kind: 'streak', value: 30}]);
        assert.deepEqual(crossed({streak: 0, reviews: 10}, {streak: 5000, reviews: 10}), [{kind: 'streak', value: 365}]);
    });

    it('stays quiet when no round number was passed', () => {
        assert.deepEqual(crossed({streak: 7, reviews: 100}, {streak: 9, reviews: 180}), []);
        assert.deepEqual(crossed({streak: 7, reviews: 100}, {streak: 7, reviews: 100}), []);
    });
});

describe('checkMilestones', () => {
    beforeEach(() => localStorage.clear());

    it('remembers where it was, so each one is celebrated once', () => {
        assert.deepEqual(checkMilestones({streak: 2, reviews: 90}), []);
        assert.deepEqual(loadSeen(), {streak: 2, reviews: 90});
        assert.deepEqual(checkMilestones({streak: 3, reviews: 90}), [{kind: 'streak', value: 3}]);
        assert.deepEqual(checkMilestones({streak: 3, reviews: 90}), []);
    });

    it('does not celebrate the same streak again after losing it', () => {
        saveSeen({streak: 30, reviews: 10});
        assert.deepEqual(checkMilestones({streak: 1, reviews: 10}), []);
        assert.deepEqual(loadSeen(), {streak: 30, reviews: 10});
        assert.deepEqual(checkMilestones({streak: 3, reviews: 10}), []);
    });

    it('ignores a damaged record', () => {
        localStorage.setItem('simplelingo.milestones', '{nope');
        assert.equal(loadSeen(), null);
        localStorage.setItem('simplelingo.milestones', '{"streak":"a"}');
        assert.equal(loadSeen(), null);
    });
});
