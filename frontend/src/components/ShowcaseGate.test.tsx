import {act} from '@testing-library/react';
import {useLocation} from 'react-router-dom';
import {afterEach, beforeAll, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {notifyBlocked} from '../lib/showcase';
import {ShowcaseBanner, ShowcaseBlocked, ShowcaseGate} from './ShowcaseGate';

beforeAll(() => {
    // jsdom does not draw dialogs
    HTMLDialogElement.prototype.showModal ??= function showModal(this: HTMLDialogElement) { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close ??= function close(this: HTMLDialogElement) { this.removeAttribute('open'); this.dispatchEvent(new Event('close')); };
});
afterEach(() => vi.unstubAllEnvs());

function Where() {
    const {pathname, hash} = useLocation();
    return <output id="where">{pathname}{hash}</output>;
}

describe('the demo asks you to install the app', () => {
    it('says this is a demo when something only the installed app can do is asked, and accepting leads to the installation steps', async () => {
        const {container} = renderApp(<><ShowcaseGate /><Where /></>, {route: '/landing'});
        expect(container.querySelector('dialog')).toBeNull();
        act(() => { notifyBlocked(); });
        const dialog = container.ownerDocument.querySelector('dialog')!;
        expect(dialog.textContent).toContain('Esto es una demo');
        expect(dialog.textContent).toContain('instálala en tu equipo');
        expect([...dialog.querySelectorAll('button')].map((b) => b.textContent)).toEqual(['Cancelar', 'Ver cómo instalarla']);
        dialog.returnValue = 'ok'; // what pressing the second button does
        await act(async () => { dialog.dispatchEvent(new Event('close')); });
        expect(container.querySelector('#where')!.textContent).toBe('/#install');
    });

    it('stays where it is when you decline', async () => {
        const {container} = renderApp(<><ShowcaseGate /><Where /></>, {route: '/landing'});
        act(() => { notifyBlocked(); });
        const dialog = container.ownerDocument.querySelector('dialog')!;
        dialog.returnValue = 'cancel';
        await act(async () => { dialog.dispatchEvent(new Event('close')); });
        expect(container.querySelector('#where')!.textContent).toBe('/landing');
    });

    it('shows one pop-up however many times it is asked', () => {
        const {container} = renderApp(<ShowcaseGate />);
        act(() => { notifyBlocked(); notifyBlocked(); notifyBlocked(); });
        expect(container.ownerDocument.querySelectorAll('dialog')).toHaveLength(1);
    });

    it('sends a section that only exists in the installed app back to the landing, with the explanation', () => {
        const {container} = renderApp(<><ShowcaseGate /><ShowcaseBlocked /><Where /></>, {route: '/entries'});
        expect(container.querySelector('#where')!.textContent).toBe('/');
        expect(container.ownerDocument.querySelector('dialog')!.textContent).toContain('Esto es una demo');
    });

    it('has a banner with a relative link to the installation steps', () => {
        const {container} = renderApp(<ShowcaseBanner />);
        expect(container.querySelector('.showcase-banner')!.textContent).toContain('Esta aplicación es una demo');
        expect(container.querySelector('a')!.getAttribute('href')).toBe('/#install');
    });
});
