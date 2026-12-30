import {act, fireEvent, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {renderApp} from '../test-utils';
import {useApp} from './AppContext';

function Probe() {
    const {flag, setScope} = useApp();
    return (
        <>
            <output>{flag}</output>
            <button onClick={() => void setScope('it')}>it</button>
            <button onClick={() => void setScope('fr')}>fr</button>
        </>
    );
}

describe('switching languages quickly', () => {
    it('keeps the flag of the latest choice when an older answer arrives last', async () => {
        const waiting = new Map<string, () => void>();
        vi.stubGlobal('fetch', vi.fn((url: string) => new Promise<Response>((resolve) => {
            const scope = url.split('scope=')[1];
            waiting.set(scope, () => resolve(new Response(JSON.stringify({gradient: `flag-${scope}`}), {status: 200})));
        })));
        const {container} = renderApp(<Probe />);
        fireEvent.click(screen.getByText('it'));
        fireEvent.click(screen.getByText('fr'));
        await act(async () => waiting.get('fr')!());
        await act(async () => waiting.get('it')!());
        expect(container.querySelector('output')!.textContent).toBe('flag-fr');
    });
});
