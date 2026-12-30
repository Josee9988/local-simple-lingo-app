import {act, fireEvent} from '@testing-library/react';
import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Landing, copyText} from './Landing';

afterEach(() => vi.useRealTimers());

describe('the landing page', () => {
    it('invites someone who has done nothing yet to start with the welcome steps', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const start = container.querySelector<HTMLAnchorElement>('#landing-start')!;
        expect(start.textContent).toContain('Empezar');
        expect(start.getAttribute('href')).toBe('/welcome');
        expect(container.querySelector('h1')!.textContent).toBe('Aprende idiomas con tus propias palabras');
    });

    it('lets someone who is already learning go back to where they were', () => {
        const {container} = renderApp(<Landing />);
        const start = container.querySelector<HTMLAnchorElement>('#landing-start')!;
        expect(start.textContent).toContain('Seguir aprendiendo');
        expect(start.getAttribute('href')).toBe('/');
    });

    it('lets you try a card: tap it, see the answer, say how it went and see when it would come back', () => {
        vi.useFakeTimers();
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const card = () => container.querySelector<HTMLButtonElement>('#try-card')!;
        expect(card().textContent).toContain('the cat');
        expect(container.querySelector<HTMLElement>('.lp-grades')!.hidden).toBe(true);
        fireEvent.click(card());
        expect(card().textContent).toContain('el gato');
        expect(container.querySelector<HTMLElement>('.lp-grades')!.hidden).toBe(false);
        fireEvent.click(container.querySelector('[data-result="remembered"]')!);
        expect(container.querySelector('.lp-next')!.textContent).toMatch(/Volvería en 3/);
        act(() => { vi.advanceTimersByTime(1200); });
        expect(card().textContent).toContain('How are you?');
        expect(container.querySelector<HTMLElement>('.lp-grades')!.hidden).toBe(true); // a new card starts hidden again
    });

    it('goes through the three cards and then offers to start over', () => {
        vi.useFakeTimers();
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        for (const result of ['struggled', 'remembered', 'easy']) {
            fireEvent.click(container.querySelector('#try-card')!);
            fireEvent.click(container.querySelector(`[data-result="${result}"]`)!);
            act(() => { vi.advanceTimersByTime(1200); });
        }
        expect(container.querySelector('#try-card')).toBeNull();
        expect(container.querySelector('.lp-done')!.textContent).toContain('Así de simple');
        fireEvent.click(container.querySelector('#try-again')!);
        expect(container.querySelector('#try-card')!.textContent).toContain('the cat');
    });

    it('shows English, the most common language to learn, to everyone who does not already speak it', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        expect(container.querySelector('#try-card .lp-front')!.getAttribute('lang')).toBe('en');
        expect([...container.querySelectorAll('.lp-shot img')].map((img) => img.getAttribute('src'))).toEqual(
            ['/pics/landing-en-fruit.webp', '/pics/landing-en-verb.webp', '/pics/landing-en-idioms.webp', '/pics/landing-en-past.webp']);
        expect(container.querySelector('.lp-shot figcaption')!.textContent).toBe('Fruit');
    });

    it('turns it around for an English speaker: they see Spanish, with the answers in English', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false, base: 'en'});
        const card = container.querySelector<HTMLButtonElement>('#try-card')!;
        expect(card.textContent).toContain('el gato');
        expect(card.querySelector('.lp-front')!.getAttribute('lang')).toBe('es');
        fireEvent.click(card);
        expect(card.textContent).toContain('the cat'); // answers use the interface language: the base is English here
        expect([...container.querySelectorAll('.lp-shot img')].every((img) => img.getAttribute('src')!.includes('landing-es-'))).toBe(true);
    });

    it('shows the pictures, the levels and the companions', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        expect(container.querySelectorAll('.lp-shot img')).toHaveLength(4);
        expect(container.querySelectorAll('.lp-steps li')).toHaveLength(6);
        expect(container.querySelectorAll('.lp-pets svg.pet')).toHaveLength(7);
        expect(container.querySelectorAll('.lp-feature')).toHaveLength(8); // the app has at least eight features to show
    });

    it('explains how to install it in three steps, with commands to copy and paste', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        expect(container.querySelectorAll('#install .lp-install-steps > li')).toHaveLength(3);
        expect(container.querySelector('#cmd-download')!.textContent).toBe('git clone https://github.com/josee9988/local-simple-lingo-app.git\ncd local-simple-lingo-app');
        expect(container.querySelector('#cmd-start')!.textContent).toBe('sudo systemctl enable --now docker containerd\nmake up\nmake autostart-install');
        expect(container.querySelector('#cmd-requirements')!.textContent).toContain('docker');
        // and a way that needs no Docker at all: an installer with its own Java and database
        expect(container.querySelector('#cmd-installer')!.textContent).toContain('scripts/install.sh');
        expect(container.querySelector<HTMLAnchorElement>('#no-docker a[href$="/releases/latest"]')!.rel).toContain('noopener');
        expect(container.querySelector<HTMLAnchorElement>('#install a[href^="https://github.com/josee9988/"]')!.rel).toContain('noopener');
    });

    it('explains the install to people who never use a terminal: four steps, a downloads page and a file for each system', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const easy = container.querySelector('#easy-install')!;
        expect(easy.querySelectorAll('.lp-easy-steps > li')).toHaveLength(4);
        expect(easy.querySelector('pre, code')).toBeNull(); // not one command in it
        const releases = easy.querySelector<HTMLAnchorElement>('#easy-releases')!;
        expect(releases.getAttribute('href')).toBe('https://github.com/josee9988/local-simple-lingo-app/releases/latest');
        expect(releases.rel).toContain('noopener');
        expect(easy.textContent).toContain('Releases');
        const links = Object.fromEntries([...easy.querySelectorAll<HTMLAnchorElement>('[data-installer]')].map((a) => [a.dataset.installer, a.getAttribute('href')]));
        const base = 'https://github.com/josee9988/local-simple-lingo-app/releases/latest/download/';
        expect(links).toEqual({
            windows: `${base}SimpleLingo-windows-x64.msi`, macApple: `${base}SimpleLingo-macos-arm64.dmg`, macIntel: `${base}SimpleLingo-macos-x64.dmg`, linux: `${base}SimpleLingo-linux-x64.deb`,
        });
        expect(easy.querySelector('.lp-os-steps')!.textContent).toContain('Windows protegió');
        // the technical way is still there, after it
        expect(container.querySelector('#easy-install')!.compareDocumentPosition(container.querySelector('#no-docker')!) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it('says that it is a local program that sends nothing and leaves you in control', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const safe = container.querySelector('#safe')!;
        expect(safe.querySelectorAll('.lp-trust')).toHaveLength(4);
        const text = safe.textContent!.toLowerCase();
        expect(text).toContain('no manda ningún dato');
        expect(text).toContain('tu propio ordenador');
        expect(text).toContain('tú tienes todo el control');
    });

    it('invites people to help the project: two ways to donate and four ways to help for free', () => {
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const support = container.querySelector('#support')!;
        const sponsors = support.querySelector<HTMLAnchorElement>('#support-sponsors')!;
        const paypal = support.querySelector<HTMLAnchorElement>('#support-paypal')!;
        expect(sponsors.getAttribute('href')).toBe('https://github.com/sponsors/Josee9988');
        expect(paypal.getAttribute('href')).toBe('https://www.paypal.me/josee9988');
        for (const link of [sponsors, paypal]) {
            expect(link.target).toBe('_blank');
            expect(link.rel).toContain('noopener');
        }
        expect(support.querySelectorAll('.lp-free li')).toHaveLength(4);
        expect(support.textContent).toContain('voluntarias'); // no pressure: the app is complete without donations
    });

    it('copies a command when its button is pressed and says so', async () => {
        const writeText = vi.fn(async () => undefined);
        Object.defineProperty(navigator, 'clipboard', {value: {writeText}, configurable: true});
        const {container} = renderApp(<Landing />, {languages: [], onboarded: false});
        const button = container.querySelector<HTMLButtonElement>('[data-copy="cmd-start"]')!;
        expect(button.textContent).toContain('Copiar');
        await act(async () => { fireEvent.click(button); });
        expect(writeText).toHaveBeenCalledWith('sudo systemctl enable --now docker containerd\nmake up\nmake autostart-install');
        expect(button.textContent).toContain('¡Copiado!');
    });

    it('falls back to selecting the text when the clipboard is not available', async () => {
        Object.defineProperty(navigator, 'clipboard', {value: {writeText: vi.fn(async () => { throw new Error('denied'); })}, configurable: true});
        const exec = vi.fn(() => true);
        (document as unknown as {execCommand: typeof exec}).execCommand = exec;
        expect(await copyText('make up')).toBe(true);
        expect(exec).toHaveBeenCalledWith('copy');
    });

    it('has every text in every language', () => {
        const dir = resolve(process.cwd(), '../src/main/resources/static/i18n');
        const keys = Object.keys(JSON.parse(readFileSync(resolve(dir, 'es.json'), 'utf8'))).filter((k) => k.startsWith('landing.') || k.startsWith('page.landing.') || k === 'settings.landing');
        expect(keys.length).toBeGreaterThan(30);
        for (const file of ['en', 'it', 'de', 'pt', 'fr']) {
            const texts = JSON.parse(readFileSync(resolve(dir, `${file}.json`), 'utf8')) as Record<string, string>;
            for (const key of keys) expect(texts[key], `${file} ${key}`).toBeTruthy();
        }
    });
});
