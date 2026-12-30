import {act, fireEvent, screen} from '@testing-library/react';
import {beforeAll, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {openPalette, Palette} from './Palette';

beforeAll(() => {
    HTMLDialogElement.prototype.showModal ??= function showModal(this: HTMLDialogElement) { this.setAttribute('open', ''); };
});

describe('the command palette', () => {
    it('survives arrows with no results and names the selected option', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => Response.json([])));
        renderApp(<Palette />);
        act(() => openPalette());
        const box = screen.getByRole('combobox', {hidden: true});
        fireEvent.keyDown(box, {key: 'ArrowDown'});
        expect(box).toHaveAttribute('aria-activedescendant', 'palette-option-1');
        fireEvent.change(box, {target: {value: 'zzzz'}});
        fireEvent.keyDown(box, {key: 'ArrowDown'});
        expect(box).not.toHaveAttribute('aria-activedescendant');
        fireEvent.change(box, {target: {value: ''}});
        expect(box).toHaveAttribute('aria-activedescendant', 'palette-option-0');
    });
});
