/** Browser-side image preparation: photos are downsized before upload so the database stays small. */

/** Scales (width, height) down so the longer side is at most `max`; never scales up. */
export function fitWithin(width: number, height: number, max: number) {
    const scale = Math.min(1, max / Math.max(width, height));
    return {width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale))};
}

/** True for files the browser can decode as pictures. */
export function isImageFile(file: unknown): file is File {
    return file instanceof Blob && file.type.startsWith('image/');
}

/**
 * Returns `{image, thumbnail}` as JPEG blobs: the picture limited to `max` pixels on its longer side
 * and a small preview. Transparent areas become white so notes stay legible.
 */
export async function prepareImage(file: Blob, {max = 1600, thumb = 240, quality = 0.85} = {}): Promise<{image: Blob; thumbnail: Blob}> {
    const bitmap = await createImageBitmap(file); // applies the camera's rotation (EXIF) for us
    const render = (side: number, q: number) => {
        const {width, height} = fitWithin(bitmap.width, bitmap.height, side);
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const context = canvas.getContext('2d')!;
        context.fillStyle = '#fff';
        context.fillRect(0, 0, width, height);
        context.drawImage(bitmap, 0, 0, width, height);
        return new Promise<Blob>((resolve, reject) => canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('Image could not be processed'))), 'image/jpeg', q));
    };
    try {
        return {image: await render(max, quality), thumbnail: await render(thumb, 0.8)};
    } finally {
        bitmap.close?.();
    }
}
