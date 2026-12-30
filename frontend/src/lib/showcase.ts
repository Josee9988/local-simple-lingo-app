/**
 * The "showcase" build is the limited version published on GitHub Pages (`make docs`): only the landing page, no server and
 * no database. This flag is fixed when the app is built, so the normal build contains none of the showcase behaviour.
 */
export const SHOWCASE: boolean = import.meta.env.VITE_SHOWCASE === 'true';

/** Sent when something that needs the real app (the server, the database) is asked for in the showcase. */
export const BLOCKED_EVENT = 'showcase:blocked';
export const notifyBlocked = () => dispatchEvent(new CustomEvent(BLOCKED_EVENT));

/**
 * The address of a file that ships with the site (pictures): the real app serves them from the root, the showcase from wherever the
 * site is published (GitHub Pages serves a project from a sub-folder).
 */
export function assetUrl(path: string): string {
    const root = SHOWCASE ? import.meta.env.BASE_URL : '/';
    return root + path.replace(/^\//, '');
}
