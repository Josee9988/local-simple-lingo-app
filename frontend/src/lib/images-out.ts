/**
 * Pictures made in the browser, to keep or to share: the learner profile card and any chart of the statistics page.
 * Nothing leaves the computer: they are drawn on a canvas and handed over as a download (or to the system's share sheet).
 */

/** Breaks a text into lines no wider than `max`, word by word (a single word longer than that stays whole). */
export function wrapLines(text: string, max: number, measure: (line: string) => number): string[] {
    const lines: string[] = [];
    let line = '';
    for (const word of text.split(/\s+/).filter(Boolean)) {
        const attempt = line ? `${line} ${word}` : word;
        if (line && measure(attempt) > max) {
            lines.push(line);
            line = word;
        } else {
            line = attempt;
        }
    }
    if (line) lines.push(line);
    return lines;
}

/** A colour of the page (a custom property, which may hold light-dark()) as something a canvas understands. */
export function cssColor(expression: string): string {
    const probe = document.createElement('span');
    probe.style.cssText = `position:absolute;visibility:hidden;color:${expression}`;
    document.body.append(probe);
    const color = getComputedStyle(probe).color;
    probe.remove();
    return color;
}

export function toBlob(canvas: HTMLCanvasElement): Promise<Blob> {
    return new Promise((resolve, reject) => canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('The picture could not be made'))), 'image/png'));
}

/** Saves a file through the browser's download. */
export function saveBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 2000);
}

/** The system's share sheet when it can take a picture (phones), a download otherwise. */
export async function shareOrSave(blob: Blob, filename: string, text: string): Promise<'shared' | 'saved'> {
    const file = new File([blob], filename, {type: 'image/png'});
    if (typeof navigator.canShare === 'function' && navigator.canShare({files: [file]})) {
        try {
            await navigator.share({files: [file], text});
            return 'shared';
        } catch (error) {
            if ((error as Error).name === 'AbortError') return 'shared'; // the learner closed the sheet: nothing more to do
        }
    }
    saveBlob(blob, filename);
    return 'saved';
}

export interface CardContent {
    emoji: string;
    name: string;
    description: string;
    caption: string;
    facts: {value: string; label: string}[];
    brand: string;
}

const EMOJI_FONT = '"Apple Color Emoji","Segoe UI Emoji","Noto Color Emoji",sans-serif';

/** The learner profile as a picture, 1200 x 630 (the size social networks show). */
export async function profileCard(content: CardContent): Promise<Blob> {
    const W = 1200;
    const H = 630;
    const canvas = document.createElement('canvas');
    canvas.width = W;
    canvas.height = H;
    const g = canvas.getContext('2d')!;
    const bg = cssColor('var(--bg)');
    const surface = cssColor('var(--surface)');
    const text = cssColor('var(--text)');
    const muted = cssColor('var(--muted)');
    const accent = cssColor('var(--accent)');
    const fill = cssColor('var(--accent-fill)');
    const family = getComputedStyle(document.body).fontFamily || 'sans-serif';

    g.fillStyle = bg;
    g.fillRect(0, 0, W, H);
    const glow = g.createRadialGradient(0, 0, 0, 0, 0, 900);
    glow.addColorStop(0, accent.replace('rgb(', 'rgba(').replace(')', ', .28)'));
    glow.addColorStop(1, 'rgba(0,0,0,0)');
    g.fillStyle = glow;
    g.fillRect(0, 0, W, H);
    g.fillStyle = surface;
    g.beginPath();
    g.roundRect(40, 40, W - 80, H - 80, 36);
    g.fill();

    // the emoji in a ring
    g.fillStyle = accent.replace('rgb(', 'rgba(').replace(')', ', .18)');
    g.beginPath();
    g.arc(210, 250, 120, 0, Math.PI * 2);
    g.fill();
    g.font = `120px ${EMOJI_FONT}`;
    g.textAlign = 'center';
    g.textBaseline = 'middle';
    g.fillStyle = text;
    g.fillText(content.emoji, 210, 258);

    g.textAlign = 'left';
    g.textBaseline = 'alphabetic';
    g.fillStyle = fill;
    g.font = `700 24px ${family}`;
    g.fillText(content.caption.toUpperCase(), 380, 150);
    g.fillStyle = text;
    g.font = `800 76px ${family}`;
    const title = wrapLines(content.name, 760, (line) => g.measureText(line).width);
    title.slice(0, 2).forEach((line, i) => g.fillText(line, 380, 235 + i * 80));
    const top = 235 + (Math.min(title.length, 2) - 1) * 80;
    g.fillStyle = muted;
    g.font = `400 30px ${family}`;
    wrapLines(content.description, 760, (line) => g.measureText(line).width).slice(0, 3).forEach((line, i) => g.fillText(line, 380, top + 60 + i * 42));

    // the figures that give it away
    const boxW = 300;
    content.facts.slice(0, 3).forEach((fact, i) => {
        const x = 80 + i * (boxW + 24);
        g.fillStyle = bg;
        g.beginPath();
        g.roundRect(x, 420, boxW, 120, 22);
        g.fill();
        g.fillStyle = text;
        g.font = `800 44px ${family}`;
        g.fillText(fact.value, x + 24, 478);
        g.fillStyle = muted;
        g.font = `400 20px ${family}`;
        wrapLines(fact.label, boxW - 48, (line) => g.measureText(line).width).slice(0, 2).forEach((line, k) => g.fillText(line, x + 24, 510 + k * 24));
    });
    g.fillStyle = muted;
    g.font = `700 22px ${family}`;
    g.textAlign = 'right';
    g.fillText(content.brand, W - 80, 585);
    return toBlob(canvas);
}

const KEEP = ['fill', 'stroke', 'stroke-width', 'stroke-linecap', 'stroke-dasharray', 'stroke-opacity', 'fill-opacity', 'opacity', 'font-size', 'font-weight', 'font-family', 'text-anchor', 'dominant-baseline'];

/** One chart of the statistics page as a picture: its SVG with the page's styles written into it, under the card's title. */
export async function chartPicture(section: HTMLElement, title: string, subtitle: string, failure: string): Promise<Blob> {
    const svg = section.querySelector<SVGSVGElement>('.chart svg, .donut svg');
    if (!svg) throw new Error(failure); // already translated: this file has no texts
    const copy = svg.cloneNode(true) as SVGSVGElement;
    const originals = [svg, ...svg.querySelectorAll('*')];
    const copies = [copy, ...copy.querySelectorAll('*')];
    originals.forEach((element, i) => {
        const style = getComputedStyle(element);
        const target = copies[i] as SVGElement;
        for (const property of KEEP) target.style.setProperty(property, style.getPropertyValue(property));
        target.style.setProperty('animation', 'none');
    });
    const box = svg.getBoundingClientRect();
    const width = Math.max(Math.round(box.width), 320);
    const height = Math.max(Math.round(box.height), 120);
    copy.setAttribute('width', String(width));
    copy.setAttribute('height', String(height));
    copy.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
    const url = URL.createObjectURL(new Blob([new XMLSerializer().serializeToString(copy)], {type: 'image/svg+xml;charset=utf-8'}));
    try {
        const image = new Image();
        await new Promise<void>((resolve, reject) => {
            image.onload = () => resolve();
            image.onerror = () => reject(new Error(failure));
            image.src = url;
        });
        const scale = 2;
        const pad = 28;
        const head = 76;
        const canvas = document.createElement('canvas');
        canvas.width = (width + pad * 2) * scale;
        canvas.height = (height + head + pad * 2) * scale;
        const g = canvas.getContext('2d')!;
        g.scale(scale, scale);
        const family = getComputedStyle(document.body).fontFamily || 'sans-serif';
        g.fillStyle = cssColor('var(--surface)');
        g.fillRect(0, 0, canvas.width, canvas.height);
        g.fillStyle = cssColor('var(--text)');
        g.font = `700 22px ${family}`;
        g.fillText(title, pad, pad + 22);
        g.fillStyle = cssColor('var(--muted)');
        g.font = `400 14px ${family}`;
        g.fillText(subtitle, pad, pad + 46);
        g.drawImage(image, pad, pad + head - 8, width, height);
        return await toBlob(canvas);
    } finally {
        URL.revokeObjectURL(url);
    }
}
