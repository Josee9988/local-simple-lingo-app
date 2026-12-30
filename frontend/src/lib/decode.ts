/** Text of a file that may not be UTF-8: spreadsheets on Windows still save CSV as UTF-16 or Windows-1252. */
export function decodeText(buffer: ArrayBuffer): string {
    const [first, second] = new Uint8Array(buffer);
    if (first === 0xff && second === 0xfe) return new TextDecoder('utf-16le').decode(buffer);
    if (first === 0xfe && second === 0xff) return new TextDecoder('utf-16be').decode(buffer);
    try {
        return new TextDecoder('utf-8', {fatal: true}).decode(buffer);
    } catch {
        return new TextDecoder('windows-1252').decode(buffer);
    }
}
