/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react';
import {defineConfig, type Plugin} from 'vite';

/** The Spring Boot server the dev server borrows its pages and its API from. */
const backend = process.env.SIMPLELINGO_BACKEND || 'http://localhost:8080';

/** Paths the backend answers itself. The Host stays as the browser sent it: writes need an Origin that matches it. */
const proxied = ['/api', '/i18n', '/icons', '/pics', '/screenshots', '/manifest.webmanifest', '/sw.js', '/actuator', '/v3', '/swagger-ui'];

/**
 * Dev only: pages are rendered by the backend (context, translations and first batch travel inside them), so each
 * navigation is fetched from it and its built bundle is swapped for the sources, served by Vite.
 */
function backendShell(): Plugin {
    const own = [...proxied, '/app', '/src', '/@', '/node_modules'];
    return {
        name: 'simplelingo-backend-shell',
        apply: 'serve',
        configureServer(server) {
            server.middlewares.use(async (req, res, next) => {
                const url = req.url ?? '/';
                if (req.method !== 'GET' || !req.headers.accept?.includes('text/html') || own.some((p) => url.startsWith(p))) {
                    return next();
                }
                try {
                    const headers: Record<string, string> = {accept: 'text/html'};
                    for (const name of ['cookie', 'accept-language'] as const) {
                        const value = req.headers[name];
                        if (value) headers[name] = value;
                    }
                    // appended, not resolved: a path such as //host must not leave the backend
                    const page = await fetch(backend.replace(/\/$/, '') + url, {headers, redirect: 'manual'});
                    res.statusCode = page.status;
                    for (const name of ['content-type', 'location']) {
                        const value = page.headers.get(name);
                        if (value) res.setHeader(name, value);
                    }
                    const cookies = page.headers.getSetCookie();
                    if (cookies.length) res.setHeader('set-cookie', cookies);
                    let html = await page.text();
                    if (/\/app\/app\.js/.test(html)) {
                        // Only our tag goes through Vite (client, React refresh preamble, base): run on the whole page it
                        // would also put the base before the backend's own links, such as /icons.
                        const dev = await server.transformIndexHtml(url, '<script type="module" src="/src/main.tsx"></script>');
                        html = html
                            .replace(/<link\b[^>]*\/app\/app\.css[^>]*>/, '')
                            .replace(/<script\b[^>]*\/app\/app\.js[^>]*><\/script>/, () => dev);
                    }
                    res.end(html);
                } catch (error) {
                    server.config.logger.warn(`No page from ${backend}: ${String(error)}`);
                    res.statusCode = 502;
                    res.setHeader('content-type', 'text/plain; charset=utf-8');
                    res.end(`No backend at ${backend}. Start it with \`make dev\` and reload.\n`);
                }
            });
        },
    };
}

/**
 * The app is one bundle with fixed names (`/app/app.js`, `/app/app.css`): the Spring Boot page that hosts it
 * (and the service worker) can name them without reading a manifest. Caching is handled with ETags.
 */
export default defineConfig({
    base: '/app/',
    plugins: [react(), backendShell()],
    build: {
        outDir: 'dist/app',
        emptyOutDir: true,
        sourcemap: false,
        cssCodeSplit: false,
        rollupOptions: {
            input: 'src/main.tsx',
            output: {
                entryFileNames: 'app.js',
                chunkFileNames: '[name]-[hash].js',
                assetFileNames: (asset) => (asset.names?.some((n) => n.endsWith('.css')) ? 'app.css' : '[name]-[hash][extname]'),
            },
        },
    },
    server: {
        port: 5173,
        proxy: Object.fromEntries(proxied.map((path) => [path, {target: backend, changeOrigin: false}])),
    },
    test: {
        environment: 'jsdom',
        globals: true,
        setupFiles: ['src/test-setup.ts'],
        include: ['src/**/*.test.{js,ts,tsx}', 'showcase/**/*.test.{ts,tsx}'],
    },
});
