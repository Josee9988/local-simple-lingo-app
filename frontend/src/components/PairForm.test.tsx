import {screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {setSuggestionsOn} from '../lib/suggest';
import {renderApp} from '../test-utils';
import {PairForm} from './PairForm';

beforeEach(() => localStorage.clear());

const form = (onAdd = vi.fn(async () => true)) => {
    renderApp(<PairForm formId="add" frontId="add-front" backId="add-back" draftKey="test" onAdd={onAdd} />);
    return {onAdd, front: screen.getByLabelText('Texto en Italiano'), back: screen.getByLabelText('Texto en Español')};
};

describe('the two-box add form', () => {
    it('names both languages in its boxes', () => {
        const {front, back} = form();
        expect(front).toHaveAttribute('placeholder', expect.stringContaining('Italiano'));
        expect(back).toHaveAttribute('placeholder', expect.stringContaining('Español'));
        expect(front).toHaveAttribute('lang', 'it');
        expect(back).toHaveAttribute('lang', 'es');
    });

    it('moves to the second box with Enter and saves with Enter, with no button', async () => {
        const user = userEvent.setup();
        const {onAdd, front, back} = form();
        await user.type(front, 'sbrigarsi{Enter}');
        expect(back).toHaveFocus();
        await user.type(back, 'darse prisa{Enter}');
        expect(onAdd).toHaveBeenCalledWith('sbrigarsi', 'darse prisa', 'it');
    });

    it('is empty and ready for the next entry the moment it is sent, before the server has answered', async () => {
        const user = userEvent.setup();
        let finish: (ok: boolean) => void = () => undefined;
        const {front, back} = form(vi.fn(() => new Promise<boolean>((resolve) => { finish = resolve; })));
        await user.type(front, 'ciao{Enter}');
        await user.type(back, 'hola{Enter}');
        expect(front).toHaveValue('');
        expect(back).toHaveValue('');
        expect(front).toHaveFocus();
        await user.type(front, 'grazie'); // typed while the first is still saving
        finish(true);
        await waitFor(() => expect(front).toHaveValue('grazie')); // and never wiped
    });

    it('gives the text back when saving fails', async () => {
        const user = userEvent.setup();
        const {front, back} = form(vi.fn(async () => false));
        await user.type(front, 'ciao{Enter}');
        await user.type(back, 'hola{Enter}');
        await waitFor(() => expect(front).toHaveValue('ciao'));
        expect(back).toHaveValue('hola');
    });

    it('does not send half an entry', async () => {
        const user = userEvent.setup();
        const {onAdd, front} = form();
        await user.type(front, 'ciao{Enter}{Enter}');
        expect(onAdd).not.toHaveBeenCalled();
    });

    it('keeps what you type in the browser, so a closed tab does not lose it', async () => {
        const user = userEvent.setup();
        const {front} = form();
        await user.type(front, 'ciao');
        expect(JSON.parse(localStorage.getItem('simplelingo.draft.test')!)).toEqual({front: 'ciao', back: ''});
    });

    it('offers the language to choose when several are studied and none is in focus', async () => {
        const user = userEvent.setup();
        const onAdd = vi.fn(async () => true);
        renderApp(<PairForm formId="add" frontId="add-front" backId="add-back" draftKey="test2" onAdd={onAdd} />,
            {languages: [{code: 'it', level: null, entries: 0}, {code: 'fr', level: null, entries: 0}]});
        await user.selectOptions(screen.getByLabelText('Idioma de la entrada'), 'fr');
        await user.type(screen.getByLabelText('Texto en Francés'), 'bonjour{Enter}hola{Enter}');
        expect(onAdd).toHaveBeenCalledWith('bonjour', 'hola', 'fr');
    });
});


describe('translation suggestions', () => {
    const serve = (pair: string, words: Record<string, string>) => vi.stubGlobal('fetch', vi.fn(async (url: string) =>
        (url === `/api/dictionary/${pair}` ? new Response(JSON.stringify(words), {status: 200}) : new Response('{}', {status: 404}))));
    const ready = async (pair = 'it/es') => {
        await vi.waitFor(() => expect(fetch).toHaveBeenCalledWith(`/api/dictionary/${pair}`));
        await new Promise((resolve) => setTimeout(resolve, 10)); // the answer is read
    };

    beforeEach(() => setSuggestionsOn(true));

    it('fills the other box with the translation by the time you tab to it, and selects it', async () => {
        const user = userEvent.setup();
        serve('it/es', {formaggio: 'queso'});
        const {front, back, onAdd} = form();
        await ready();
        await user.type(front, 'formaggio');
        await user.tab();
        expect(back).toHaveFocus();
        expect(back).toHaveValue('queso');
        await waitFor(() => expect([back.selectionStart, back.selectionEnd]).toEqual([0, 5]));
        await user.keyboard('{Enter}'); // liked it: Enter, as always
        expect(onAdd).toHaveBeenCalledWith('formaggio', 'queso', 'it');
    });

    it('lets you type over a suggestion you do not like', async () => {
        const user = userEvent.setup();
        serve('it/es', {formaggio: 'queso'});
        const {front, back, onAdd} = form();
        await ready();
        await user.type(front, 'formaggio');
        await user.tab();
        await waitFor(() => expect(back.selectionEnd).toBe(5));
        await user.keyboard('requesón{Enter}');
        expect(onAdd).toHaveBeenCalledWith('formaggio', 'requesón', 'it');
    });

    it('suggests while you are still on the first box, and Enter on it moves on with the suggestion selected', async () => {
        const user = userEvent.setup();
        serve('it/es', {casa: 'casa'});
        const {front, back} = form();
        await ready();
        await user.type(front, 'casa');
        await waitFor(() => expect(back).toHaveValue('casa'), {timeout: 1000}); // a moment after the last key
        expect(back).toHaveClass('suggested');
        await user.keyboard('{Enter}');
        expect(back).toHaveFocus();
        await waitFor(() => expect(back.selectionEnd).toBe(4));
    });

    it('finds words typed without accents', async () => {
        const user = userEvent.setup();
        serve('it/es', {'perché': 'porque'});
        const {front, back} = form();
        await ready();
        await user.type(front, 'perche');
        await user.tab();
        expect(back).toHaveValue('porque');
    });

    it('follows the word: change it and the suggestion changes or goes away', async () => {
        const user = userEvent.setup();
        serve('it/es', {casa: 'casa', formaggio: 'queso'});
        const {front, back} = form();
        await ready();
        await user.type(front, 'casa');
        await user.tab();
        expect(back).toHaveValue('casa');
        await user.click(front);
        await user.clear(front);
        await user.type(front, 'formaggio');
        await user.tab();
        expect(back).toHaveValue('queso');
        await user.click(front);
        await user.type(front, 'xx'); // "formaggioxx" is no word
        await user.tab();
        expect(back).toHaveValue('');
    });

    it('never touches what you wrote yourself in the other box', async () => {
        const user = userEvent.setup();
        serve('it/es', {casa: 'casa'});
        const {front, back} = form();
        await ready();
        await user.type(back, 'mi traducción');
        await user.type(front, 'casa');
        await user.tab();
        await user.click(front);
        expect(back).toHaveValue('mi traducción');
    });

    it('suggests nothing for phrases or unknown words', async () => {
        const user = userEvent.setup();
        serve('it/es', {formaggio: 'queso'});
        const {front, back} = form();
        await ready();
        await user.type(front, 'il formaggio');
        await user.tab();
        expect(back).toHaveValue('');
        await user.click(front);
        await user.clear(front);
        await user.type(front, 'sbrigarsi');
        await user.tab();
        expect(back).toHaveValue('');
    });

    it('does nothing, and asks for nothing, when there is no dictionary for the pair', async () => {
        const user = userEvent.setup();
        const {front, back} = form(); // every dictionary request is answered 404
        await ready();
        await user.type(front, 'casa');
        await user.tab();
        expect(back).toHaveValue('');
    });

    it('does not even ask for a dictionary when suggestions are switched off', async () => {
        setSuggestionsOn(false);
        serve('it/es', {casa: 'casa'});
        const {front, back} = form();
        await new Promise((resolve) => setTimeout(resolve, 30));
        expect(fetch).not.toHaveBeenCalledWith('/api/dictionary/it/es');
        const user = userEvent.setup();
        await user.type(front, 'casa');
        await user.tab();
        expect(back).toHaveValue('');
    });

    it('goes the other way when the columns are swapped: the box on the left is the one you type first', async () => {
        localStorage.setItem('simplelingo.swapColumns', '1');
        const user = userEvent.setup();
        serve('es/it', {queso: 'formaggio'});
        const {front, back} = form(); // front = Italian (now on the right), back = Spanish (now on the left)
        await ready('es/it');
        await user.type(back, 'queso');
        await user.tab();
        expect(front).toHaveFocus();
        expect(front).toHaveValue('formaggio');
        localStorage.removeItem('simplelingo.swapColumns');
    });

    it('does not keep a suggestion as a draft, only what you wrote', async () => {
        const user = userEvent.setup();
        serve('it/es', {casa: 'casa'});
        const {front, back} = form();
        await ready();
        await user.type(front, 'casa');
        await user.tab();
        expect(back).toHaveValue('casa');
        expect(JSON.parse(localStorage.getItem('simplelingo.draft.test')!)).toEqual({front: 'casa', back: ''});
    });

    it('tells screen readers about a suggestion', async () => {
        const user = userEvent.setup();
        serve('it/es', {formaggio: 'queso'});
        const {front} = form();
        await ready();
        await user.type(front, 'formaggio');
        await user.tab();
        expect(await screen.findByText('Sugerencia de traducción: queso')).toHaveAttribute('role', 'status');
    });
});
