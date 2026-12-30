import {RouterProvider, createBrowserRouter} from 'react-router-dom';
import {Layout} from '../src/components/Layout';
import {ShowcaseBlocked} from '../src/components/ShowcaseGate';
import {Landing} from '../src/pages/Landing';

/** The showcase has two addresses, the landing; every other section is only in the installed app (and says so). */
export function createShowcaseRouter(basename: string) {
    return createBrowserRouter([
        {
            element: <Layout />,
            children: [
                {path: '/', element: <Landing />},
                {path: '/landing', element: <Landing />},
                {path: '*', element: <ShowcaseBlocked />},
            ],
        },
    ], {basename});
}

export function ShowcaseApp({basename}: {basename: string}) {
    return <RouterProvider router={createShowcaseRouter(basename)} />;
}
