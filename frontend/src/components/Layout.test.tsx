import {render, screen} from '@testing-library/react';
import {createMemoryRouter, Route, RouterProvider, Routes} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';
import {AppProvider} from '../context/AppContext';
import {ToastProvider} from '../context/Toasts';
import {boot, renderApp} from '../test-utils';
import {Layout} from './Layout';
import {RouteError} from './ui';

function Broken(): never {
    throw new Error('boom');
}

describe('things going wrong', () => {
    it('a malformed address does not break the page', () => {
        renderApp(<Routes><Route element={<Layout />}><Route path="/" element={<p>the page</p>} /></Route></Routes>, {route: '/#%E0%A4%A'});
        expect(screen.getByText('the page')).toBeInTheDocument();
    });

    it('a page that fails to draw says so in the learner\'s language', () => {
        vi.spyOn(console, 'error').mockImplementation(() => undefined);
        vi.spyOn(console, 'warn').mockImplementation(() => undefined);
        const router = createMemoryRouter([{path: '/', element: <Broken />, errorElement: <RouteError />}]);
        // renderApp brings its own router, so only the texts are set up here
        render(<AppProvider boot={boot()}><ToastProvider><RouterProvider router={router} /></ToastProvider></AppProvider>);
        expect(screen.getByRole('button', {name: 'Recargar'})).toBeInTheDocument();
    });
});
