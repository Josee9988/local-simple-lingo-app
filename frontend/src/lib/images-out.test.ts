import assert from 'node:assert/strict';
import {describe, it, vi} from 'vitest';
import {chartPicture, wrapLines} from './images-out';

const width = (line: string) => line.length * 10;

describe('wrapLines', () => {
    it('keeps a short text on one line', () => {
        assert.deepEqual(wrapLines('hola mundo', 200, width), ['hola mundo']);
    });

    it('breaks between words when a line would be too wide', () => {
        assert.deepEqual(wrapLines('uno dos tres cuatro', 90, width), ['uno dos', 'tres', 'cuatro']);
    });

    it('never splits a word, even one wider than the line', () => {
        assert.deepEqual(wrapLines('supercalifragilistico es largo', 50, width), ['supercalifragilistico', 'es', 'largo']);
    });

    it('ignores extra spaces and gives nothing for nothing', () => {
        assert.deepEqual(wrapLines('  a   b  ', 200, width), ['a b']);
        assert.deepEqual(wrapLines('   ', 200, width), []);
    });
});

describe('chartPicture', () => {
    const section = (html: string) => {
        const element = document.createElement('section');
        element.innerHTML = html;
        return element;
    };

    it('finds the ring of a donut chart, not just the bar and line charts', async () => {
        URL.createObjectURL = vi.fn(() => {
            throw new Error('drawing');
        });
        await assert.rejects(chartPicture(section('<button><svg></svg></button><div class="donut"><svg></svg></div>'), 't', 's', 'no'), /drawing/);
    });

    it('says what it was told to when there is no chart', async () => {
        await assert.rejects(chartPicture(section('<button><svg></svg></button>'), 't', 's', 'Sin imagen'), /Sin imagen/);
    });
});
