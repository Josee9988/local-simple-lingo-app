import {act, fireEvent, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {Import} from './Import';

const preview = {format: 'CSV', newCount: 1, duplicateCount: 0, skipped: [], rows: [{front: 'ciao', back: 'hola', type: 'CARD', duplicate: false, language: 'it', tags: 'saludos'}]};

describe('importing', () => {
    it('only imports the preview of what is written now, once', async () => {
        const commits: unknown[] = [];
        vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
            if (url === '/api/import/preview') return Response.json(preview);
            if (url === '/api/import/commit') {
                commits.push(JSON.parse(init!.body as string));
                return Response.json({created: 1, duplicates: 0});
            }
            if (url === '/api/profile') return Response.json({uiLanguage: 'es', languages: [{code: 'it', level: 'B1', entries: 1}]});
            return Response.json([]);
        }));
        const {container} = renderApp(<Import />);
        const text = container.querySelector('#text')!;
        const button = () => container.querySelector<HTMLButtonElement>('#commit')!;
        fireEvent.change(text, {target: {value: 'ciao,hola'}});
        await vi.waitFor(() => expect(button()).toBeEnabled());

        fireEvent.change(text, {target: {value: 'ciao,hola!'}});
        expect(button()).toBeDisabled();
        await vi.waitFor(() => expect(button()).toBeEnabled());

        await act(async () => {
            button().click();
            button().click();
        });
        expect(commits).toEqual([{rows: [{front: 'ciao', back: 'hola', language: 'it', tags: 'saludos'}], language: 'it'}]);
        expect(screen.getAllByText(/Entradas importadas: 1/).length).toBeGreaterThan(0);
    });
});
