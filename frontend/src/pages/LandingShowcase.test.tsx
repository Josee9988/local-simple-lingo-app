import {afterEach, describe, expect, it, vi} from 'vitest';

afterEach(() => { vi.unstubAllEnvs(); vi.resetModules(); });

async function load() {
    vi.stubEnv('VITE_SHOWCASE', 'true');
    vi.resetModules();
    const {renderApp} = await import('../test-utils');
    const {Landing} = await import('./Landing');
    return {renderApp, Landing};
}

describe('the landing in the demo', () => {
    it('invites to walk around the demo and to install the real app, instead of starting it', async () => {
        const {renderApp, Landing} = await load();
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const explore = container.querySelectorAll<HTMLAnchorElement>('#landing-start, .lp-cta .btn-primary');
        expect(explore).toHaveLength(2);
        explore.forEach((button) => {
            expect(button.getAttribute('href')).toBe('/today');
            expect(button.textContent).toContain('Probar la demo');
        });
        expect(container.querySelectorAll('.hero-actions a[href="#install"]')).toHaveLength(2);
        expect(container.querySelector('#install')).not.toBeNull();
    });

    it('is still the whole landing: the card to try, the features, the pictures and the pets', async () => {
        const {renderApp, Landing} = await load();
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        expect(container.querySelector('#try-card')).not.toBeNull();
        expect(container.querySelectorAll('.lp-feature')).toHaveLength(8);
        expect(container.querySelectorAll('.lp-shot img')).toHaveLength(4);
        expect(container.querySelectorAll('.lp-pets svg.pet')).toHaveLength(7);
    });

    it('finds its pictures under the folder where the demo is published', async () => {
        const {assetUrl} = await import('../lib/showcase');
        expect(assetUrl('/pics/landing-en-fruit.webp')).toBe('/pics/landing-en-fruit.webp'); // BASE_URL is "/" under test
        vi.stubEnv('VITE_SHOWCASE', '');
    });
});

describe('messages in the demo', () => {
    it('do not repeat as an error what the demo has just said', async () => {
        vi.stubEnv('VITE_SHOWCASE', 'true');
        vi.resetModules();
        const {isBlockedText, setBlockedText} = await import('../lib/showcase');
        expect(isBlockedText('No se pudo borrar: anything')).toBe(false); // nothing set yet
        setBlockedText('Esto es una demo');
        expect(isBlockedText('No se pudo borrar: Esto es una demo')).toBe(true);
        expect(isBlockedText('Sin conexión')).toBe(false);
    });
});
