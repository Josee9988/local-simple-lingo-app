import {afterEach, describe, expect, it, vi} from 'vitest';

afterEach(() => { vi.unstubAllEnvs(); vi.resetModules(); });

async function load() {
    vi.stubEnv('VITE_SHOWCASE', 'true');
    vi.resetModules();
    const {renderApp} = await import('../test-utils');
    const {Landing} = await import('./Landing');
    return {renderApp, Landing};
}

describe('the landing in the GitHub Pages demo', () => {
    it('sends its main buttons to the installation steps, with a relative link, instead of starting the app', async () => {
        const {renderApp, Landing} = await load();
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const buttons = container.querySelectorAll<HTMLAnchorElement>('#landing-start, .lp-cta .btn-primary');
        expect(buttons).toHaveLength(2);
        buttons.forEach((button) => {
            expect(button.getAttribute('href')).toBe('#install');
            expect(button.textContent).toContain('Cómo instalarla');
        });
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
