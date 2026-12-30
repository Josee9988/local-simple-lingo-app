import {useEffect, useRef, useState} from 'react';
import {useApp} from '../../context/AppContext';
import {useToast} from '../../context/Toasts';
import {api} from '../../lib/api';
import {isImageFile, prepareImage} from '../../lib/images';
import type {Entry} from '../../lib/types';

/** A picture shown large. */
export function Lightbox({src, alt, onClose, className = 'lightbox'}: {src: string; alt: string; onClose: () => void; className?: string}) {
    const {t} = useApp();
    const dialog = useRef<HTMLDialogElement>(null);
    useEffect(() => dialog.current?.showModal(), []);
    return (
        <dialog ref={dialog} className={className} aria-label={alt} onClose={onClose}>
            <form method="dialog"><img src={src} alt={alt} /><button className="btn" value="close">{t('common.close')}</button></form>
        </dialog>
    );
}

/** Asks for a title and notes for one photo and uploads it (downsized in the browser first). */
function PhotoDialog({file, onDone}: {file: File; onDone: (created?: Entry) => void}) {
    const {t, scope, languages} = useApp();
    const toast = useToast();
    const {languageName, defaultLanguage} = useApp();
    const [picked, setPicked] = useState<string | null>(null);
    const [error, setError] = useState('');
    const dialog = useRef<HTMLDialogElement>(null);
    const title = useRef<HTMLInputElement>(null);
    const [preview] = useState(() => URL.createObjectURL(file));
    const [notes, setNotes] = useState('');
    const [caption, setCaption] = useState('');
    const [saving, setSaving] = useState(false);
    const saved = useRef<Entry | undefined>(undefined);

    useEffect(() => {
        dialog.current?.showModal();
        title.current?.focus();
        return () => URL.revokeObjectURL(preview);
    }, [preview]);

    const several = !scope && languages.length > 1;
    const language = (several ? picked ?? defaultLanguage() : scope ?? languages[0]?.code) ?? null;

    const submit = async () => {
        if (saving) return;
        setSaving(true);
        setError('');
        try {
            const {image, thumbnail} = await prepareImage(file);
            const body = new FormData();
            body.set('file', image, 'photo.jpg');
            body.set('thumbnail', thumbnail, 'thumbnail.jpg');
            body.set('title', caption);
            body.set('notes', notes);
            if (language) body.set('language', language);
            saved.current = await api.upload<Entry>('/api/entries/image', body);
            toast(t('photo.added'));
            dialog.current?.close('saved');
        } catch (error) {
            setError((error as Error).message); // a toast would hide behind the dialog's backdrop
            setSaving(false);
        }
    };

    return (
        <dialog ref={dialog} aria-label={t('photo.dialog')} onClose={() => onDone(saved.current)}
                onKeyDown={(event) => {
                    if ((event.ctrlKey || event.metaKey) && event.key === 'Enter') {
                        event.preventDefault();
                        void submit();
                    }
                }}>
            <form method="dialog" className="dialog-body photo-form" onSubmit={(event) => {
                event.preventDefault();
                void submit();
            }}>
                <h2>{t('photo.dialog')}</h2>
                <img src={preview} alt={t('photo.preview')} />
                <input ref={title} name="title" placeholder={t('photo.title')} aria-label={t('photo.titleLabel')} autoComplete="off" maxLength={200} value={caption} onChange={(event) => setCaption(event.target.value)} />
                <textarea name="notes" rows={3} placeholder={t('photo.notes')} aria-label={t('photo.notesLabel')} value={notes} onChange={(event) => setNotes(event.target.value)} />
                {several && (
                    <label className="field"><span>{t('form.language')}</span>
                        <select name="language" value={language ?? ''} onChange={(event) => setPicked(event.target.value)}>
                            {languages.map((l) => <option key={l.code} value={l.code}>{languageName(l.code)}</option>)}
                        </select>
                    </label>
                )}
                {error && <p role="alert" className="error">{error}</p>}
                <div className="dialog-actions">
                    <button className="btn btn-ghost" type="button" value="cancel" onClick={() => dialog.current?.close()}>{t('common.cancel')}</button>
                    <button className="btn btn-primary" type="submit" value="save" disabled={saving}>{saving ? t('photo.saving') : t('photo.save')} <kbd>Ctrl Enter</kbd></button>
                </div>
            </form>
        </dialog>
    );
}

/**
 * Photos of notes: pick them, drag them onto the page, or paste them (Ctrl+V). They are queued and asked about one by one.
 * `pick` is bumped by the parent's "Add photo" button to open the file chooser.
 */
export function PhotoIntake({pick, onAdded}: {pick: number; onAdded: (created: Entry) => void}) {
    const {t} = useApp();
    const toast = useToast();
    const input = useRef<HTMLInputElement>(null);
    // each photo gets its own id: the dialog must not be remade (and lose the title) when another one is queued
    const [queue, setQueue] = useState<{id: number; file: File}[]>([]);
    const nextId = useRef(0);
    const depth = useRef(0);

    const add = (files: FileList | File[]) => {
        const images = [...files].filter(isImageFile);
        if (images.length === 0) {
            if (files.length) toast(t('photo.notImage'), {kind: 'error'});
            return;
        }
        const queued = images.map((file) => ({id: ++nextId.current, file}));
        setQueue((current) => [...current, ...queued]);
    };

    useEffect(() => {
        if (pick > 0) input.current?.click();
    }, [pick]);

    useEffect(() => {
        const hasFiles = (event: DragEvent) => [...(event.dataTransfer?.types ?? [])].includes('Files');
        const enter = (event: DragEvent) => {
            if (!hasFiles(event)) return;
            depth.current++;
            document.body.dataset.drop = t('photo.drop');
            document.body.classList.add('dragging-file');
        };
        const leave = (event: DragEvent) => {
            if (!hasFiles(event)) return;
            depth.current = Math.max(0, depth.current - 1);
            if (depth.current === 0) document.body.classList.remove('dragging-file');
        };
        const over = (event: DragEvent) => hasFiles(event) && event.preventDefault();
        const drop = (event: DragEvent) => {
            if (!hasFiles(event)) return;
            event.preventDefault();
            depth.current = 0;
            document.body.classList.remove('dragging-file');
            add(event.dataTransfer!.files);
        };
        const paste = (event: ClipboardEvent) => {
            const files = [...(event.clipboardData?.files ?? [])].filter(isImageFile);
            if (files.length) {
                event.preventDefault();
                add(files);
            }
        };
        document.addEventListener('dragenter', enter);
        document.addEventListener('dragleave', leave);
        document.addEventListener('dragover', over);
        document.addEventListener('drop', drop);
        document.addEventListener('paste', paste);
        return () => {
            document.removeEventListener('dragenter', enter);
            document.removeEventListener('dragleave', leave);
            document.removeEventListener('dragover', over);
            document.removeEventListener('drop', drop);
            document.removeEventListener('paste', paste);
            document.body.classList.remove('dragging-file');
        };
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [t]);

    return (
        <>
            <input ref={input} id="photo-input" type="file" accept="image/*" multiple hidden aria-label={t('photo.pick')}
                   onChange={(event) => { add(event.target.files ?? []); event.target.value = ''; }} />
            {queue[0] && <PhotoDialog key={queue[0].id} file={queue[0].file} onDone={(created) => {
                setQueue((current) => current.slice(1));
                if (created) onAdded(created);
            }} />}
        </>
    );
}

/** The labels of one entry, typed separated by commas; the ones already in use are offered as you type. */
export function TagsDialog({entry, known, onDone}: {entry: Entry; known: string[]; onDone: (updated?: Entry) => void}) {
    const {t} = useApp();
    const [error, setError] = useState('');
    const dialog = useRef<HTMLDialogElement>(null);
    const input = useRef<HTMLInputElement>(null);
    const [value, setValue] = useState(entry.tags.join(', '));
    const saved = useRef<Entry | undefined>(undefined);

    useEffect(() => {
        dialog.current?.showModal();
        input.current?.focus();
        input.current?.select();
    }, []);

    const save = async () => {
        setError('');
        try {
            saved.current = await api.patch<Entry>(`/api/entries/${entry.id}`, {tags: value});
            dialog.current?.close('saved');
        } catch (error) {
            setError((error as Error).message);
        }
    };

    return (
        <dialog ref={dialog} aria-labelledby="tags-title" onClose={() => onDone(saved.current)}>
            <form method="dialog" className="dialog-body" onSubmit={(event) => {
                event.preventDefault();
                void save();
            }}>
                <h2 id="tags-title">{t('tags.title')}</h2>
                <p className="muted small"><strong>{entry.front}</strong></p>
                <label className="field"><span>{t('tags.label')}</span>
                    <input ref={input} id="tags-input" name="tags" list="known-tags" autoComplete="off" maxLength={300} placeholder={t('tags.placeholder')} value={value} onChange={(event) => setValue(event.target.value)} />
                </label>
                <datalist id="known-tags">{known.map((tag) => <option key={tag} value={tag} />)}</datalist>
                <p className="muted small">{t('tags.hint')}</p>
                {error && <p role="alert" className="error">{error}</p>}
                <div className="dialog-actions">
                    <button className="btn btn-ghost" type="button" value="cancel" onClick={() => dialog.current?.close()}>{t('common.cancel')}</button>
                    <button className="btn btn-primary" type="submit" value="save">{t('tags.save')}</button>
                </div>
            </form>
        </dialog>
    );
}
