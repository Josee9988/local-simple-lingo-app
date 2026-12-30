import {act, fireEvent, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';
import {restartTour, tourDone} from '../lib/tour';
import {renderApp} from '../test-utils';
import {Tour} from './Tour';

describe('the guided tour', () => {
    beforeEach(() => localStorage.clear());

    it('opens on the first visit to Today with the first of four stops', () => {
        const {container} = renderApp(<Tour />);
        expect(container.querySelector('#tour h2')?.textContent).toBe('Hoy');
        expect(screen.getByText('Paso 1 de 4')).toBeTruthy();
    });

    it('goes through the four stops and is done at the last one', () => {
        const {container} = renderApp(<Tour />);
        for (const title of ['Hoy', 'Entradas', 'Repasar']) {
            expect(container.querySelector('#tour h2')?.textContent).toBe(title);
            fireEvent.click(container.querySelector('#tour-next')!);
        }
        expect(container.querySelector('#tour h2')?.textContent).toBe('Estadísticas');
        expect(container.querySelector('#tour-next')!.textContent).toContain('Entendido');
        fireEvent.click(container.querySelector('#tour-next')!);
        expect(container.querySelector('#tour')).toBeNull();
        expect(tourDone()).toBe(true);
    });

    it('can be skipped, and Escape skips it too', () => {
        const first = renderApp(<Tour />);
        fireEvent.click(first.container.querySelector('#tour-skip')!);
        expect(first.container.querySelector('#tour')).toBeNull();
        first.unmount();

        localStorage.clear();
        const second = renderApp(<Tour />);
        fireEvent.keyDown(document, {key: 'Escape'});
        expect(second.container.querySelector('#tour')).toBeNull();
    });

    it('stays away from other pages and once it has been seen, until it is asked for again', () => {
        const elsewhere = renderApp(<Tour />, {route: '/entries'});
        expect(elsewhere.container.querySelector('#tour')).toBeNull();
        elsewhere.unmount();

        localStorage.setItem('simplelingo.tour', 'done');
        const seen = renderApp(<Tour />);
        expect(seen.container.querySelector('#tour')).toBeNull();
        act(() => restartTour());
        expect(seen.container.querySelector('#tour')).not.toBeNull();
    });
});
