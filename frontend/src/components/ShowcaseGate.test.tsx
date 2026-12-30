import {act, fireEvent} from '@testing-library/react';
import {useLocation} from 'react-router-dom';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {notifyBlocked} from '../lib/showcase';
import {ShowcaseBanner, ShowcaseGate} from './ShowcaseGate';

afterEach(() => vi.useRealTimers());

function Where() {
    const {pathname, hash} = useLocation();
    return <output id="where">{pathname}{hash}</output>;
}
const toasts = () => document.querySelectorAll<HTMLElement>('.toast');

describe('the demo says so when something needs the real app', () => {
    it('shows a short message at the bottom, without taking the visitor anywhere', () => {
        const {container} = renderApp(<><ShowcaseGate /><Where /></>, {route: '/entries'});
        expect(toasts()).toHaveLength(0);
        act(() => notifyBlocked());
        expect(toasts()).toHaveLength(1);
        expect(toasts()[0].textContent).toContain('no se puede hacer en la demo');
        expect(document.querySelector('dialog')).toBeNull();
        expect(container.querySelector('#where')!.textContent).toBe('/entries');
    });

    it('has a button that leads to the installation steps', () => {
        const {container} = renderApp(<><ShowcaseGate /><Where /></>, {route: '/entries'});
        act(() => notifyBlocked());
        const button = toasts()[0].querySelector('button')!;
        expect(button.textContent).toBe('Cómo instalarla');
        fireEvent.click(button);
        expect(container.querySelector('#where')!.textContent).toBe('/#install');
    });

    it('is said once while it is on screen, and again afterwards', () => {
        vi.useFakeTimers();
        renderApp(<ShowcaseGate />);
        act(() => { notifyBlocked(); notifyBlocked(); notifyBlocked(); });
        expect(toasts()).toHaveLength(1);
        act(() => { vi.advanceTimersByTime(7000); });
        expect(toasts()).toHaveLength(0);
        act(() => notifyBlocked());
        expect(toasts()).toHaveLength(1);
    });
});

describe('the strip at the top of the demo', () => {
    it('says it is the demo version, and links to the project and to how to install it', () => {
        const {container} = renderApp(<ShowcaseBanner />);
        const banner = container.querySelector('.showcase-banner')!;
        expect(banner.querySelector('strong')!.textContent).toBe('Versión demo');
        const [repo, install] = banner.querySelectorAll('a');
        expect(repo.getAttribute('href')).toBe('https://github.com/josee9988/local-simple-lingo-app');
        expect(repo.getAttribute('rel')).toBe('noopener noreferrer');
        expect(install.getAttribute('href')).toBe('/#install');
    });
});
