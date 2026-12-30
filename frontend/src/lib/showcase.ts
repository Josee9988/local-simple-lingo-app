/**
 * The "showcase" build is the demo published on the web (`make docs`): the landing and the real pages with an invented learner, with no
 * server and no database. This flag is fixed when the app is built, so the normal build contains none of the showcase behaviour.
 */
export const SHOWCASE: boolean = import.meta.env.VITE_SHOWCASE === 'true';

/** Where "Today" lives: the front door of the app, but in the demo the front door is always the landing. */
export const HOME = SHOWCASE ? '/today' : '/';

/** Sent when something that needs the real app (the server, the database) is asked for in the showcase. */
export const BLOCKED_EVENT = 'showcase:blocked';
export const notifyBlocked = () => dispatchEvent(new CustomEvent(BLOCKED_EVENT));

let blockedText = '';
/** What the demo answers when it refuses something, in the language of the page. */
export function setBlockedText(text: string | undefined) {
    blockedText = text ?? '';
}
/** An error that only repeats what the demo's own message already says. */
export const isBlockedText = (message: string) => SHOWCASE && blockedText !== '' && message.includes(blockedText);

/**
 * The address of a file that ships with the site (pictures): the real app serves them from the root, the showcase from wherever the
 * site is published (it may be a sub-folder).
 */
export function assetUrl(path: string): string {
    const root = SHOWCASE ? import.meta.env.BASE_URL : '/';
    return root + path.replace(/^\//, '');
}
