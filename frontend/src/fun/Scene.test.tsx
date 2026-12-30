import {describe, expect, it} from 'vitest';
import {renderApp} from '../test-utils';
import {GLYPHS, Scene, sceneFor, type SceneKind} from './Scene';

describe('the scene behind each page', () => {
    it.each(Object.keys(GLYPHS) as SceneKind[])('draws the %s scene as decoration only, with its own glyphs', (kind) => {
        const {container} = renderApp(<Scene kind={kind} />);
        const scene = container.querySelector('.scene')!;
        expect(scene.getAttribute('aria-hidden')).toBe('true');
        expect(scene.querySelectorAll('.glyph')).toHaveLength(GLYPHS[kind].length);
        const drawn = [...scene.querySelectorAll('.glyph')].map((g) => g.getAttribute('data-g'));
        expect(drawn).toEqual(GLYPHS[kind]);
        expect(scene.textContent).toBe(''); // the glyphs are painted by CSS, so they are never read or checked as text
    });

    it('gives every page its own scene', () => {
        expect(sceneFor('/')).toBe('home');
        expect(sceneFor('/session')).toBe('session');
        expect(sceneFor('/entries')).toBe('entries');
        expect(sceneFor('/import')).toBe('import');
        expect(sceneFor('/stats')).toBe('stats');
        expect(sceneFor('/settings')).toBe('settings');
        expect(sceneFor('/welcome')).toBe('welcome');
        expect(sceneFor('/offline')).toBe('welcome');
        expect(new Set(Object.values(GLYPHS).map((g) => g.join()))).toHaveLength(7);
    });
});
