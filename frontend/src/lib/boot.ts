import type {BootData, SessionMode, StudyCard} from './types';

/** The first batch of cards can travel inside the page, so the first card needs no request. It can be used once. */
let initial: BootData['initialBatch'] = null;

export function setInitialBatch(batch: BootData['initialBatch']) {
    initial = batch;
}

/** The embedded batch, if it is for exactly this mode and size (and then it is gone: later visits ask the server). */
export function takeInitialBatch(mode: SessionMode, size: number | null): StudyCard[] | null {
    const batch = initial;
    initial = null;
    return batch && batch.mode === mode && (batch.size ?? null) === size ? batch.cards : null;
}
