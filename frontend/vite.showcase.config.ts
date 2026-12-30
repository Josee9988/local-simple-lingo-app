import react from '@vitejs/plugin-react';
import {fileURLToPath} from 'node:url';
import {defineConfig} from 'vite';

const here = fileURLToPath(new URL('.', import.meta.url));

/**
 * The GitHub Pages version: only the landing page, built from the same sources with `VITE_SHOWCASE` on. It goes to ../docs (the folder GitHub
 * Pages publishes) and is served from a sub-folder (`/local-simple-lingo-app/`), so every address is relative to `base`.
 * `SHOWCASE_BASE` and `SHOWCASE_OUT` change where it is published and where it is written (the tests build into a temporary folder).
 */
export default defineConfig({
    root: fileURLToPath(new URL('./showcase/', import.meta.url)),
    base: process.env.SHOWCASE_BASE ?? '/local-simple-lingo-app/',
    plugins: [react()],
    define: {'import.meta.env.VITE_SHOWCASE': JSON.stringify('true')},
    build: {
        outDir: process.env.SHOWCASE_OUT ?? fileURLToPath(new URL('../docs', import.meta.url)),
        emptyOutDir: true,
        sourcemap: false,
    },
    server: {fs: {allow: [here]}},
});
