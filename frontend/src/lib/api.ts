/** Tiny fetch wrapper: JSON in, JSON out. Errors carry the server's RFC 9457 `detail` as their message. */
export class ApiError extends Error {
    constructor(message: string, readonly status?: number) {
        super(message);
    }
}

interface Options {
    keepalive?: boolean; // lets a request started just before the page closes still complete
    signal?: AbortSignal;
}

async function failure(response: Response): Promise<ApiError> {
    let message = response.statusText || `Error ${response.status}`;
    try {
        message = ((await response.json()) as {detail?: string}).detail || message;
    } catch {
        // the body was not JSON
    }
    return new ApiError(message, response.status);
}

async function request<T>(method: string, url: string, body?: unknown, options: Options = {}): Promise<T> {
    const response = await fetch(url, {
        method,
        keepalive: options.keepalive,
        signal: options.signal,
        headers: body === undefined ? {} : {'Content-Type': 'application/json'},
        body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (!response.ok) throw await failure(response);
    return (response.status === 204 ? null : await response.json()) as T;
}

export const api = {
    get: <T>(url: string, options?: Options) => request<T>('GET', url, undefined, options),
    post: <T>(url: string, body?: unknown, options?: Options) => request<T>('POST', url, body ?? {}, options),
    put: <T>(url: string, body?: unknown, options?: Options) => request<T>('PUT', url, body, options),
    patch: <T>(url: string, body?: unknown, options?: Options) => request<T>('PATCH', url, body, options),
    del: <T = null>(url: string) => request<T>('DELETE', url),
    /** multipart/form-data upload; the browser sets the boundary. */
    async upload<T>(url: string, form: FormData): Promise<T> {
        const response = await fetch(url, {method: 'POST', body: form});
        if (!response.ok) throw await failure(response);
        return response.json() as Promise<T>;
    },
};

/** `?a=1&b=2` from an object, leaving out empty values. */
export function queryString(params: Record<string, string | number | boolean | null | undefined | (string | number)[]>): string {
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(params)) {
        if (value == null || value === '' || value === false) continue;
        if (Array.isArray(value)) value.forEach((item) => query.append(key, String(item)));
        else query.set(key, String(value));
    }
    const text = query.toString();
    return text ? `?${text}` : '';
}
