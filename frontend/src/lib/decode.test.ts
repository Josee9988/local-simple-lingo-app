import {describe, expect, it} from 'vitest';
import {decodeText} from './decode';

const of = (...bytes: number[]) => decodeText(new Uint8Array(bytes).buffer);

describe('decodeText', () => {
    it('reads UTF-8, with or without a mark', () => {
        expect(of(0xc3, 0xb1)).toBe('ñ');
        expect(of(0xef, 0xbb, 0xbf, 0x61)).toBe('a');
    });

    it('falls back to Windows-1252', () => {
        expect(of(0x61, 0xf1, 0x6f)).toBe('año');
    });

    it('honours a UTF-16 byte order mark', () => {
        expect(of(0xff, 0xfe, 0xf1, 0x00)).toBe('ñ');
        expect(of(0xfe, 0xff, 0x00, 0xf1)).toBe('ñ');
    });
});
