import {act, fireEvent, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Entries} from './Entries';

describe('searching the list', () => {
    it('keeps the space between two words while typing', async () => {
        const fetch = vi.fn(async (url: string) => Response.json(url.includes('facets') ? {all: 1} : []));
        vi.stubGlobal('fetch', fetch);
        vi.stubGlobal('IntersectionObserver', class { observe() {} disconnect() {} });
        renderApp(<Entries />, {route: '/entries'});
        const box = screen.getByRole('searchbox', {hidden: true});
        fireEvent.change(box, {target: {value: 'buon '}});
        await act(() => new Promise((done) => setTimeout(done, 250)));
        expect(box).toHaveValue('buon ');
    });
});
