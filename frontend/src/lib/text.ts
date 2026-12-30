/** True when the keyboard focus is somewhere the user is typing. */
export function isTyping(target: Element | null = document.activeElement): boolean {
    return target instanceof HTMLElement
        && (target.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName));
}

/** True while a modal dialog is open (global shortcuts must not fire behind it). */
export const dialogOpen = () => document.querySelector('dialog[open]') !== null;
