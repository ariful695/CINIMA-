const rawEnvBase = (
  import.meta.env.VITE_API_BASE ||
  import.meta.env.VITE_BACKEND_URL ||
  ''
).trim();

function normalizeBase(base: string): string {
  return base.replace(/\/+$/, '');
}

export function getApiBase(): string {
  if (rawEnvBase) {
    return normalizeBase(rawEnvBase);
  }
  if (typeof window !== 'undefined') {
    const winOverride = (window as unknown as { __API_BASE__?: string }).__API_BASE__;
    if (winOverride && typeof winOverride === 'string') {
      return normalizeBase(winOverride.trim());
    }
    try {
      const stored = window.localStorage.getItem('kinetik_api_base');
      if (stored && /^https?:\/\//i.test(stored.trim())) {
        return normalizeBase(stored.trim());
      }
    } catch {
      // Ignore storage access restrictions
    }
  }
  return '';
}

export function resolveApiUrl(url: string): string {
  if (!url) return url;
  const base = getApiBase();
  if (!base) return url;

  if (url.startsWith('/api/') || url === '/api') {
    return `${base}${url}`;
  }

  if (typeof window !== 'undefined') {
    const originApiPrefix = `${window.location.origin}/api/`;
    if (url.startsWith(originApiPrefix)) {
      return `${base}/api/${url.slice(originApiPrefix.length)}`;
    }
  }

  return url;
}

let fetchPatched = false;

export function installApiBaseFetchInterceptor(): void {
  if (fetchPatched || typeof window === 'undefined' || typeof window.fetch !== 'function') {
    return;
  }
  fetchPatched = true;

  const nativeFetch = window.fetch.bind(window);
  window.fetch = (input: RequestInfo | URL, init?: RequestInit): Promise<Response> => {
    const base = getApiBase();
    if (!base) {
      return nativeFetch(input, init);
    }

    if (typeof input === 'string') {
      return nativeFetch(resolveApiUrl(input), init);
    }

    if (input instanceof URL) {
      const rewritten = resolveApiUrl(input.toString());
      return nativeFetch(rewritten, init);
    }

    if (typeof Request !== 'undefined' && input instanceof Request) {
      const rewritten = resolveApiUrl(input.url);
      if (rewritten !== input.url) {
        return nativeFetch(new Request(rewritten, input), init);
      }
    }

    return nativeFetch(input, init);
  };
}
