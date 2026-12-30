import assert from 'node:assert/strict';
import {describe, it} from 'node:test';
import {fitWithin, isImageFile} from '../../main/resources/static/js/images.js';

describe('fitWithin', () => {
    it('shrinks so the longer side fits, keeping the proportions', () => {
        assert.deepEqual(fitWithin(4000, 3000, 1600), {width: 1600, height: 1200});
        assert.deepEqual(fitWithin(3000, 4000, 1600), {width: 1200, height: 1600});
    });
    it('never enlarges', () => {
        assert.deepEqual(fitWithin(800, 600, 1600), {width: 800, height: 600});
    });
    it('never collapses a thin image to nothing', () => {
        assert.deepEqual(fitWithin(10_000, 1, 240), {width: 240, height: 1});
    });
});

describe('isImageFile', () => {
    it('accepts blobs typed as images only', () => {
        assert.equal(isImageFile(new Blob(['x'], {type: 'image/png'})), true);
        assert.equal(isImageFile(new Blob(['x'], {type: 'text/plain'})), false);
        assert.equal(isImageFile('image/png'), false);
        assert.equal(isImageFile(null), false);
    });
});
