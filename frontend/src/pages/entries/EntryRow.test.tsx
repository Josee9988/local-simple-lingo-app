import {describe, expect, it, vi} from 'vitest';
import type {Entry} from '../../lib/types';
import {renderApp} from '../../test-utils';
import {EntryRow, type RowHandlers} from './EntryRow';

const entry = (extra: Partial<Entry> = {}): Entry => ({
    id: 1, language: 'it', front: 'ciao', back: 'hola', type: 'CARD', typeOverridden: false, state: 'NEW', level: 'CHECKBOX',
    dueAt: '2026-01-01T00:00:00Z', lastReviewedAt: null, lapses: 0, reviews: 0, failures: 0, difficulty: null, stability: null, recall: null,
    leech: false, suspended: false, createdAt: '2026-01-01T00:00:00Z', imageUrl: null, thumbnailUrl: null, starter: false, packId: null, tags: [], ...extra,
});
const handlers: RowHandlers = {onSaved: vi.fn(), onMenu: vi.fn(), onThumb: vi.fn(), onDrag: vi.fn(), onKeyMove: vi.fn()};
const row = (e: Entry) => renderApp(<ul><EntryRow entry={e} index={0} animate={false} reorderable flash={false} handlers={handlers} /></ul>);

describe('an entry row', () => {
    it('marks entries that come from the starter material', () => {
        const {container} = row(entry({starter: true, packId: 'it-a1'}));
        const chip = container.querySelector('.chip.starter');
        expect(chip?.textContent).toContain('Ejemplo');
        expect(chip?.getAttribute('title')).toBe('Viene del material de ejemplo de tu nivel');
        expect(container.querySelector('li.entry.starter')).not.toBeNull();
    });

    it('does not mark your own entries', () => {
        const {container} = row(entry());
        expect(container.querySelector('.chip.starter')).toBeNull();
        expect(container.querySelector('li.entry.starter')).toBeNull();
    });
});
