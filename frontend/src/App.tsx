import {Navigate, Outlet, createBrowserRouter, RouterProvider} from 'react-router-dom';
import {Layout} from './components/Layout';
import {RouteError} from './components/ui';
import {useApp} from './context/AppContext';
import {Entries} from './pages/Entries';
import {Home} from './pages/Home';
import {Landing} from './pages/Landing';
import {Import} from './pages/Import';
import {Offline} from './pages/Offline';
import {Session} from './pages/Session';
import {Settings} from './pages/Settings';
import {Stats} from './pages/Stats';
import {Welcome} from './pages/Welcome';

/** The review waits for the welcome: until the learner says who they are and what they study, the front door is the landing. */
function RequireWelcome() {
    const {onboarded} = useApp();
    return onboarded ? <Outlet /> : <Navigate to="/" replace />;
}

/** "/" is the landing for someone who has done nothing yet (no languages), and Today for someone who is learning. */
function HomeOrLanding() {
    const {onboarded, languages} = useApp();
    return !onboarded || languages.length === 0 ? <Landing /> : <Home />;
}

const router = createBrowserRouter([
    {
        element: <Layout />,
        errorElement: <RouteError />,
        children: [
            {path: '/', element: <HomeOrLanding />},
            {element: <RequireWelcome />, children: [{path: '/session', element: <Session />}]},
            {path: '/landing', element: <Landing />},
            {path: '/entries', element: <Entries />},
            {path: '/stats', element: <Stats />},
            {path: '/import', element: <Import />},
            {path: '/settings', element: <Settings />},
            {path: '/welcome', element: <Welcome />},
            {path: '/offline', element: <Offline />},
            {path: '*', element: <Navigate to="/" replace />},
        ],
    },
]);

export function App() {
    return <RouterProvider router={router} />;
}
