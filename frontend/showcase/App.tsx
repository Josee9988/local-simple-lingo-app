import {useEffect, useState} from 'react';
import {Navigate, RouterProvider, createBrowserRouter} from 'react-router-dom';
import {Layout} from '../src/components/Layout';
import {RouteError} from '../src/components/ui';
import {HOME} from '../src/lib/showcase';
import {Landing} from '../src/pages/Landing';

type Sections = typeof import('./sections');
type Name = Exclude<keyof Sections, 'DemoServer'>;

let loaded: Sections | null = null;
let loading: Promise<Sections> | null = null;

/** The pages behind the landing, fetched once. */
export function loadSections(): Promise<Sections> {
    loading ??= import('./sections').then((sections) => (loaded = sections)).catch((error: unknown) => {
        loading = null; // no connection just now: the next visit tries again
        throw error;
    });
    return loading;
}

function Section({name}: {name: Name}) {
    const [ready, setReady] = useState(loaded);
    const [error, setError] = useState<unknown>(null);
    useEffect(() => {
        if (!ready) loadSections().then(setReady, setError);
    }, [ready]);
    if (error) throw error;
    if (!ready) return <main className="page" id="main" tabIndex={-1} aria-busy="true"><div className="skeleton" style={{height: '22rem', marginTop: '2rem'}} /></main>;
    const Page = ready[name];
    return <Page />;
}

/** The addresses of the demo that are sections of the app (each one gets its own file: see assets.mjs). */
export const SECTIONS: Record<string, Name> = {
    [HOME]: 'Home', '/session': 'Session', '/entries': 'Entries', '/stats': 'Stats', '/import': 'Import', '/settings': 'Settings', '/welcome': 'Welcome',
};

/** The landing at the front door, and the sections of the app with an invented learner inside. */
export function createShowcaseRouter(basename: string) {
    return createBrowserRouter([
        {
            element: <Layout />,
            errorElement: <RouteError />,
            children: [
                {path: '/', element: <Landing />},
                {path: '/landing', element: <Navigate to="/" replace />},
                ...Object.entries(SECTIONS).map(([path, name]) => ({path, element: <Section key={name} name={name} />})),
                {path: '*', element: <Navigate to="/" replace />},
            ],
        },
    ], {basename});
}

export function ShowcaseApp({basename}: {basename: string}) {
    const [router] = useState(() => createShowcaseRouter(basename));
    return <RouterProvider router={router} />;
}
