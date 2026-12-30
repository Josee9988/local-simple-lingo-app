import {fireEvent, screen} from '@testing-library/react';
import {beforeAll, describe, expect, it, vi} from 'vitest';
import {renderApp} from '../../test-utils';
import {PhotoIntake} from './Dialogs';

beforeAll(() => { // jsdom has no modal dialogs nor object addresses
    HTMLDialogElement.prototype.showModal ??= function showModal(this: HTMLDialogElement) { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close ??= function close(this: HTMLDialogElement) { this.removeAttribute('open'); this.dispatchEvent(new Event('close')); };
    URL.createObjectURL ??= () => 'blob:x';
    URL.revokeObjectURL ??= () => undefined;
});

const photo = (name: string) => new File(['x'], name, {type: 'image/png'});
const pick = (files: File[]) => fireEvent.change(document.querySelector('#photo-input')!, {target: {files}});

describe('adding a photo', () => {
    it('keeps the title when another photo arrives, lets you choose the language and cancels only by button', () => {
        renderApp(<PhotoIntake pick={0} onAdded={vi.fn()} />, {languages: [{code: 'it', level: 'B1', entries: 0}, {code: 'fr', level: 'A1', entries: 0}]});
        pick([photo('a.png')]);
        const title = screen.getByLabelText('Título');
        fireEvent.change(title, {target: {value: 'pizarra'}});
        pick([photo('b.png')]);
        expect(screen.getByLabelText('Título')).toHaveValue('pizarra');
        expect(document.querySelector('select[name=language]')).not.toBeNull();
        const cancel = screen.getByText('Cancelar');
        expect(cancel).toHaveAttribute('type', 'button');
        fireEvent.click(cancel);
        expect(screen.getByLabelText('Título')).toHaveValue(''); // the next one in the queue
    });
});
