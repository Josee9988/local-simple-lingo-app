import {fireEvent, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import type {PackInfo} from '../lib/types';
import {renderApp} from '../test-utils';
import {PackLibrary} from './PackLibrary';

const pack = (id: string, extra: Partial<PackInfo> = {}): PackInfo => ({
    id, language: 'it', level: 'A2', title: `Italiano A2: ${id}`, entries: 30, alreadyAdded: 0, examples: ['ciao', 'grazie'], visible: true, ...extra,
});

describe('PackLibrary', () => {
    const packs = [pack('food'), pack('verbs', {alreadyAdded: 30}), pack('trip', {alreadyAdded: 10})];

    it('lists the packs of the learner\'s level with their words and counts', () => {
        const {container} = renderApp(<PackLibrary packs={packs} onAdd={vi.fn()} onVisible={vi.fn()}/>);
        expect(container.querySelectorAll('[data-pack]')).toHaveLength(3);
        expect(container.querySelector('.pack-language-title')?.textContent).toContain('A2');
        expect(container.querySelector('.pack-language-title')?.textContent).toContain('Paquetes: 3 · Entradas: 90');
        expect(screen.getAllByText('ciao · grazie …').length).toBe(3);
    });

    it('shows what is already in the list: a chip when complete, a count when partial', () => {
        const {container} = renderApp(<PackLibrary packs={packs} onAdd={vi.fn()} onVisible={vi.fn()}/>);
        expect(container.querySelector('[data-pack="verbs"] .pack-done')?.textContent).toBe('Ya en tu lista');
        expect([...container.querySelectorAll('[data-pack="verbs"] button')].map((b) => b.textContent)).toEqual(['Ocultar']); // nothing left to add
        expect(screen.getByText(/ya tienes 10/)).toBeTruthy();
    });

    it('adds a pack on click', () => {
        const onAdd = vi.fn();
        const {container} = renderApp(<PackLibrary packs={packs} onAdd={onAdd} onVisible={vi.fn()}/>);
        fireEvent.click(container.querySelector('[data-pack="food"] button') as HTMLButtonElement);
        expect(onAdd).toHaveBeenCalledWith(packs[0]);
    });

    it('names each language only when there are packs for several', () => {
        const single = renderApp(<PackLibrary packs={packs} onAdd={vi.fn()} onVisible={vi.fn()}/>);
        expect(single.container.querySelectorAll('.pack-language')).toHaveLength(1);
        single.unmount();
        const several = renderApp(<PackLibrary packs={[...packs, pack('fr-a2', {language: 'fr'})]} onAdd={vi.fn()} onVisible={vi.fn()}/>);
        expect(several.container.querySelectorAll('.pack-language')).toHaveLength(2);
    });

    it('hides a visible pack and shows a hidden one with the same button', () => {
        const onVisible = vi.fn();
        const hidden = pack('old', {visible: false});
        const {container} = renderApp(<PackLibrary packs={[pack('food'), hidden]} onAdd={vi.fn()} onVisible={onVisible}/>);
        const hide = container.querySelector('[data-pack="food"] .pack-visibility') as HTMLButtonElement;
        expect(hide.textContent).toBe('Ocultar');
        fireEvent.click(hide);
        expect(onVisible).toHaveBeenCalledWith(expect.objectContaining({id: 'food'}), false);
        const show = container.querySelector('[data-pack="old"] .pack-visibility') as HTMLButtonElement;
        expect(show.textContent).toBe('Mostrar');
        fireEvent.click(show);
        expect(onVisible).toHaveBeenCalledWith(hidden, true);
    });

    it('marks a hidden pack and offers no Add button for it', () => {
        const {container} = renderApp(<PackLibrary packs={[pack('old', {visible: false})]} onAdd={vi.fn()} onVisible={vi.fn()}/>);
        const row = container.querySelector('[data-pack="old"]') as HTMLElement;
        expect(row.classList.contains('hidden-pack')).toBe(true);
        expect(row.textContent).toContain('Oculto (en pausa)');
        expect([...row.querySelectorAll('button')].map((b) => b.textContent)).toEqual(['Mostrar']);
    });
});
