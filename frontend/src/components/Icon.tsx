import type {SVGProps} from 'react';
import {SPRITE} from './sprite';

/** `<svg class="icon"><use href="#i-name"/></svg>`, from the sprite rendered once by <Sprite/>. */
export function Icon({name, className = '', ...rest}: {name: string; className?: string} & Omit<SVGProps<SVGSVGElement>, 'name'>) {
    return (
        <svg className={`icon ${className}`.trim()} aria-hidden="true" focusable="false" {...rest}>
            <use href={`#i-${name}`} />
        </svg>
    );
}

export function Sprite() {
    return <svg xmlns="http://www.w3.org/2000/svg" width="0" height="0" style={{position: 'absolute'}} aria-hidden="true" focusable="false" dangerouslySetInnerHTML={{__html: SPRITE}} />;
}
