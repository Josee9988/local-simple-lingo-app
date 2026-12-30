const KEY = 'simplelingo.theme';

/** The scheme currently in effect: the saved choice, or the operating system's. */
export function currentTheme(): 'light' | 'dark' {
    return (document.documentElement.dataset.theme as 'light' | 'dark' | undefined)
        ?? (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');
}

interface Transition {
    ready: Promise<void>;
    finished: Promise<void>;
}

/**
 * Flips between light and dark and remembers the choice. Where the browser can, the new theme spreads out in a circle
 * from the button that was pressed (a view transition); otherwise, or under reduced motion, it just changes.
 */
export function toggleTheme(origin?: {x: number; y: number}): 'light' | 'dark' {
    const next = currentTheme() === 'dark' ? 'light' : 'dark';
    const apply = () => {
        document.documentElement.dataset.theme = next;
        try {
            localStorage.setItem(KEY, next);
        } catch {
            // storage blocked: the choice just lasts for this visit
        }
        document.querySelector('meta[name="theme-color"]')?.setAttribute('content', next === 'dark' ? '#111110' : '#2a78d6');
    };
    const start = (document as Document & {startViewTransition?: (update: () => void) => Transition}).startViewTransition?.bind(document);
    if (!start || matchMedia('(prefers-reduced-motion: reduce)').matches) {
        apply();
        return next;
    }
    const x = origin?.x ?? innerWidth / 2;
    const y = origin?.y ?? 0;
    const radius = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
    const root = document.documentElement;
    root.dataset.vt = 'theme';
    const transition = start(apply);
    void transition.ready.then(() => {
        root.animate({clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`]},
            {duration: 700, easing: 'cubic-bezier(.2,.8,.2,1)', pseudoElement: '::view-transition-new(root)'});
    }).catch(() => undefined);
    void transition.finished.finally(() => delete root.dataset.vt);
    return next;
}

// ---- accent colour and reading font ---------------------------------------------------------------------------

export const ACCENTS = ['blue', 'violet', 'green', 'orange', 'rose', 'teal'] as const;
export type Accent = (typeof ACCENTS)[number];
export const FONTS = ['system', 'readable'] as const;
export type Font = (typeof FONTS)[number];

const ACCENT_KEY = 'simplelingo.accent';
const FONT_KEY = 'simplelingo.font';
const CHANGED = 'appearance-changed';

function read<T extends string>(key: string, allowed: readonly T[], fallback: T): T {
    try {
        const value = localStorage.getItem(key) as T | null;
        return value && allowed.includes(value) ? value : fallback;
    } catch {
        return fallback;
    }
}

export const currentAccent = (): Accent => read(ACCENT_KEY, ACCENTS, 'blue');
export const currentFont = (): Font => read(FONT_KEY, FONTS, 'system');

/** Puts the chosen accent colour and font on the page (the blue and the system font are the plain ones: nothing is set for them). */
export function applyAppearance(root: HTMLElement = document.documentElement): void {
    const accent = currentAccent();
    const font = currentFont();
    if (accent === 'blue') delete root.dataset.accent;
    else root.dataset.accent = accent;
    if (font === 'system') delete root.dataset.font;
    else root.dataset.font = font;
}

function remember(key: string, value: string): void {
    try {
        localStorage.setItem(key, value);
    } catch {
        // storage blocked: the choice just lasts for this visit
    }
}

export function setAccent(accent: Accent): void {
    remember(ACCENT_KEY, accent);
    applyAppearance();
    dispatchEvent(new Event(CHANGED));
}

export function setFont(font: Font): void {
    remember(FONT_KEY, font);
    applyAppearance();
    dispatchEvent(new Event(CHANGED));
}

export const subscribeAppearance = (listener: () => void) => {
    addEventListener(CHANGED, listener);
    return () => removeEventListener(CHANGED, listener);
};
