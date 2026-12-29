import {
  MediaType,
  OfflineDownloadItem,
  OfflineSubtitleTrack,
  ServerPickerTarget,
  StreamSource,
  SubtitleTrack,
} from '../types/media';
import { streamProviderService } from './streamProviderService';

const KEYSTORE_DB_NAME = 'kinostream_offline_keystore';
const KEYSTORE_STORE = 'keys';
const VAULT_MASTER_KEY_ID = 'app-master-vault-key';

const VAULT_DB_NAME = 'kinostream_offline_vault';
const VAULT_ITEMS_STORE = 'items';
const VAULT_CHUNKS_STORE = 'chunks';
const VAULT_HLS_META_STORE = 'hlsMeta';

const MP4_CHUNK_BYTES = 2 * 1024 * 1024; // 2 MB encrypted chunks

interface StoredKeyRecord {
  id: string;
  key: CryptoKey;
  fingerprint: string;
  createdAt: number;
}

interface EncryptedChunkRecord {
  id: string; // `${downloadId}::${unitId}`
  downloadId: string;
  unitId: string;
  ivBase64: string;
  ciphertext: ArrayBuffer;
  byteLength: number;
}

interface HlsSegmentTask {
  unitId: string;
  url: string;
  rangeHeader?: string;
}

interface HlsMetaRecord {
  downloadId: string;
  tasks: HlsSegmentTask[];
}

function readChunkWithTimeout(
  reader: ReadableStreamDefaultReader<Uint8Array>,
  timeoutMs: number,
  callerSignal: AbortSignal
): Promise<ReadableStreamReadResult<Uint8Array>> {
  return new Promise((resolve, reject) => {
    if (callerSignal.aborted) {
      reject(new DOMException('Aborted', 'AbortError'));
      return;
    }
    let settled = false;
    const timer = window.setTimeout(() => {
      if (settled) return;
      settled = true;
      callerSignal.removeEventListener('abort', onAbort);
      reject(new Error(`Stream stalled (no data received for ${Math.round(timeoutMs / 1000)}s)`));
    }, timeoutMs);
    const onAbort = () => {
      if (settled) return;
      settled = true;
      window.clearTimeout(timer);
      reject(new DOMException('Aborted', 'AbortError'));
    };
    callerSignal.addEventListener('abort', onAbort, { once: true });
    reader.read().then(
      (res) => {
        if (settled) return;
        settled = true;
        window.clearTimeout(timer);
        callerSignal.removeEventListener('abort', onAbort);
        resolve(res);
      },
      (err) => {
        if (settled) return;
        settled = true;
        window.clearTimeout(timer);
        callerSignal.removeEventListener('abort', onAbort);
        reject(err);
      }
    );
  });
}

export interface OfflineVaultStorageInfo {
  vaultBytes: number;
  completedCount: number;
  quotaBytes: number | null;
  usageBytes: number | null;
}

export function buildOfflineMediaKey(
  mediaType: MediaType,
  mediaId: number,
  seasonNumber?: number,
  episodeNumber?: number
): string {
  if (mediaType === 'tv' && seasonNumber && episodeNumber) {
    return `tv:${mediaId}:s${seasonNumber}e${episodeNumber}`;
  }
  return `${mediaType}:${mediaId}`;
}

function bytesToBase64(bytes: Uint8Array): string {
  let bin = '';
  for (let i = 0; i < bytes.length; i += 1) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin);
}

function base64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i += 1) {
    bytes[i] = bin.charCodeAt(i);
  }
  return bytes;
}

function openKeystoreDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(KEYSTORE_DB_NAME, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(KEYSTORE_STORE)) {
        db.createObjectStore(KEYSTORE_STORE, { keyPath: 'id' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error || new Error('Failed to open offline keystore'));
  });
}

let cachedVaultDbPromise: Promise<IDBDatabase> | null = null;

function openVaultDb(): Promise<IDBDatabase> {
  if (cachedVaultDbPromise) return cachedVaultDbPromise;
  cachedVaultDbPromise = new Promise<IDBDatabase>((resolve, reject) => {
    const req = indexedDB.open(VAULT_DB_NAME, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(VAULT_ITEMS_STORE)) {
        db.createObjectStore(VAULT_ITEMS_STORE, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(VAULT_CHUNKS_STORE)) {
        const chunks = db.createObjectStore(VAULT_CHUNKS_STORE, { keyPath: 'id' });
        chunks.createIndex('byDownloadId', 'downloadId', { unique: false });
      }
      if (!db.objectStoreNames.contains(VAULT_HLS_META_STORE)) {
        db.createObjectStore(VAULT_HLS_META_STORE, { keyPath: 'downloadId' });
      }
    };
    req.onsuccess = () => {
      const db = req.result;
      db.onversionchange = () => {
        db.close();
        cachedVaultDbPromise = null;
      };
      db.onclose = () => {
        cachedVaultDbPromise = null;
      };
      resolve(db);
    };
    req.onerror = () => {
      cachedVaultDbPromise = null;
      reject(req.error || new Error('Failed to open offline media vault'));
    };
  });
  return cachedVaultDbPromise;
}

function idbRequest<T>(req: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error || new Error('IndexedDB request failed'));
  });
}

function idbTxComplete(tx: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error || new Error('IndexedDB transaction failed'));
    tx.onabort = () => reject(tx.error || new Error('IndexedDB transaction aborted'));
  });
}

function requireCryptoSubtle(): SubtleCrypto {
  if (typeof window === 'undefined' || !window.crypto?.subtle) {
    throw new Error('Secure WebCrypto context (HTTPS or localhost) is required for encrypted offline downloads.');
  }
  return window.crypto.subtle;
}

let cachedKeyPromise: Promise<StoredKeyRecord> | null = null;

async function getOrCreateAppVaultKey(): Promise<StoredKeyRecord> {
  if (cachedKeyPromise) return cachedKeyPromise;

  cachedKeyPromise = (async () => {
    const subtle = requireCryptoSubtle();
    const db = await openKeystoreDb();
    try {
      const tx = db.transaction(KEYSTORE_STORE, 'readonly');
      const existing = await idbRequest<StoredKeyRecord | undefined>(
        tx.objectStore(KEYSTORE_STORE).get(VAULT_MASTER_KEY_ID)
      );
      if (existing?.key && existing.fingerprint) {
        return existing;
      }
    } finally {
      db.close();
    }

    // Generate non-extractable AES-256-GCM key bound to this browser origin & app IndexedDB enclave
    const key = await subtle.generateKey(
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt', 'decrypt']
    );
    const randomTag = crypto.getRandomValues(new Uint8Array(16));
    const digest = await subtle.digest('SHA-256', randomTag);
    const hex = Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('')
      .slice(0, 12)
      .toUpperCase();
    const record: StoredKeyRecord = {
      id: VAULT_MASTER_KEY_ID,
      key,
      fingerprint: `AES256-${hex}`,
      createdAt: Date.now(),
    };

    const writeDb = await openKeystoreDb();
    try {
      const wtx = writeDb.transaction(KEYSTORE_STORE, 'readwrite');
      wtx.objectStore(KEYSTORE_STORE).put(record);
      await idbTxComplete(wtx);
    } finally {
      writeDb.close();
    }
    return record;
  })();

  return cachedKeyPromise;
}

function buildChunkAad(downloadId: string, unitId: string): Uint8Array<ArrayBuffer> {
  const origin = typeof window !== 'undefined' ? window.location.origin : 'kinostream';
  const encoded = new TextEncoder().encode(`kinostream-offline-vault::${origin}::${downloadId}::${unitId}`);
  const buffer = new ArrayBuffer(encoded.byteLength);
  new Uint8Array(buffer).set(encoded);
  return new Uint8Array(buffer);
}

async function encryptAndStoreUnit(
  downloadId: string,
  unitId: string,
  plainBuffer: ArrayBuffer
): Promise<number> {
  const subtle = requireCryptoSubtle();
  const { key } = await getOrCreateAppVaultKey();
  const iv = new Uint8Array(new ArrayBuffer(12));
  crypto.getRandomValues(iv);
  const aad = buildChunkAad(downloadId, unitId);

  const ciphertext = await subtle.encrypt(
    {
      name: 'AES-GCM',
      iv,
      additionalData: aad,
    },
    key,
    plainBuffer
  );

  const rec: EncryptedChunkRecord = {
    id: `${downloadId}::${unitId}`,
    downloadId,
    unitId,
    ivBase64: bytesToBase64(iv),
    ciphertext,
    byteLength: plainBuffer.byteLength,
  };

  const db = await openVaultDb();
  const tx = db.transaction(VAULT_CHUNKS_STORE, 'readwrite');
  tx.objectStore(VAULT_CHUNKS_STORE).put(rec);
  await idbTxComplete(tx);

  return ciphertext.byteLength;
}

async function getChunkRecord(downloadId: string, unitId: string): Promise<EncryptedChunkRecord | null> {
  const db = await openVaultDb();
  const tx = db.transaction(VAULT_CHUNKS_STORE, 'readonly');
  const rec = await idbRequest<EncryptedChunkRecord | undefined>(
    tx.objectStore(VAULT_CHUNKS_STORE).get(`${downloadId}::${unitId}`)
  );
  return rec || null;
}

async function decryptStoredUnit(downloadId: string, unitId: string): Promise<ArrayBuffer> {
  const subtle = requireCryptoSubtle();
  const rec = await getChunkRecord(downloadId, unitId);
  if (!rec) {
    throw new Error(`Encrypted offline chunk "${unitId}" is missing.`);
  }
  const { key } = await getOrCreateAppVaultKey();
  const rawIv = base64ToBytes(rec.ivBase64);
  const iv = new Uint8Array(new ArrayBuffer(rawIv.byteLength));
  iv.set(rawIv);
  const aad = buildChunkAad(downloadId, unitId);
  return subtle.decrypt(
    {
      name: 'AES-GCM',
      iv,
      additionalData: aad,
    },
    key,
    rec.ciphertext
  );
}

async function deleteDownloadUnitsFromDb(downloadId: string): Promise<void> {
  const db = await openVaultDb();
  const tx = db.transaction([VAULT_CHUNKS_STORE, VAULT_HLS_META_STORE], 'readwrite');
  const chunksStore = tx.objectStore(VAULT_CHUNKS_STORE);
  const idx = chunksStore.index('byDownloadId');
  const keys = await idbRequest<IDBValidKey[]>(idx.getAllKeys(downloadId));
  for (const key of keys) {
    chunksStore.delete(key);
  }
  tx.objectStore(VAULT_HLS_META_STORE).delete(downloadId);
  await idbTxComplete(tx);
}

function extractProxyHeaderParams(proxyUrl: string): URLSearchParams {
  const params = new URLSearchParams();
  try {
    const parsed = new URL(proxyUrl, window.location.origin);
    if (parsed.pathname === '/api/stream-proxy') {
      for (const key of ['h', 'referer', 'origin', 'cookie', 'ua', 'userAgent', 'user-agent']) {
        const val = parsed.searchParams.get(key);
        if (val) params.set(key, val);
      }
    }
  } catch {
    // Ignore parse error
  }
  return params;
}

function buildFetchableStreamUrl(
  url: string,
  isSegment = false,
  parentProxyUrl?: string
): string {
  const trimmed = (url || '').trim();
  if (!trimmed) return trimmed;
  if (trimmed.startsWith('blob:')) {
    return trimmed;
  }
  const sameOriginApiPath = (() => {
    if (trimmed.startsWith('/api/')) return trimmed;
    try {
      const parsed = new URL(trimmed, window.location.origin);
      if (parsed.origin === window.location.origin && parsed.pathname.startsWith('/api/')) {
        return `${parsed.pathname}${parsed.search}`;
      }
    } catch {
      // Ignore parse error
    }
    return null;
  })();
  if (sameOriginApiPath) {
    if (sameOriginApiPath.startsWith('/api/stream-proxy')) {
      try {
        const parsed = new URL(sameOriginApiPath, window.location.origin);
        if (isSegment && !parsed.searchParams.has('seg')) {
          parsed.searchParams.set('seg', '1');
        }
        if (parentProxyUrl) {
          const inherited = extractProxyHeaderParams(parentProxyUrl);
          inherited.forEach((v, k) => {
            if (!parsed.searchParams.has(k)) parsed.searchParams.set(k, v);
          });
        }
        return `${parsed.pathname}${parsed.search}`;
      } catch {
        return sameOriginApiPath;
      }
    }
    return sameOriginApiPath;
  }
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    const params = new URLSearchParams();
    params.set('url', trimmed);
    if (parentProxyUrl) {
      const inherited = extractProxyHeaderParams(parentProxyUrl);
      inherited.forEach((v, k) => params.set(k, v));
    }
    if (isSegment) params.set('seg', '1');
    return `/api/stream-proxy?${params.toString()}`;
  }
  return trimmed;
}

function rankDownloadableSources(sources: StreamSource[]): StreamSource[] {
  const candidates = sources.filter(
    (s) =>
      s.format !== 'youtube' &&
      s.format !== 'embed' &&
      Boolean(s.url) &&
      (s.format === 'mp4' ||
        s.format === 'hls' ||
        /\.(mp4|m4v|mov|mkv|webm|ts|m3u8)(\b|\?|&|$)/i.test(s.url))
  );
  if (candidates.length === 0) return [];

  const scored = candidates.map((s) => {
    let score = 0;
    const isP2P = s.url.includes('/api/torrent/stream');
    const isRemux = s.url.includes('remux=1');
    if (s.isVerified) score += 400;
    if (s.isDirectPlayable !== false) score += 200;
    if (s.format === 'mp4' && !isRemux && !isP2P) score += 260;
    if (s.format === 'hls' && !isRemux && !isP2P) score += 230;
    if (isRemux) score -= 500;
    // Never put P2P first priority over direct HTTP/HLS sources
    if (isP2P) score -= 650;
    const q = (s.quality || '').toUpperCase();
    // Match 720p preference for fast, reliable offline downloads while keeping 1080p high
    if (q.includes('720')) score += 45;
    else if (q.includes('1080')) score += 35;
    else if (q.includes('4K') || q.includes('2160')) score += 15;
    return { source: s, score };
  });

  scored.sort((a, b) => b.score - a.score);
  const seen = new Set<string>();
  const deduped: StreamSource[] = [];
  for (const entry of scored) {
    const key = entry.source.url.split('#')[0].trim();
    if (!key || seen.has(key)) continue;
    seen.add(key);
    deduped.push(entry.source);
  }
  return deduped;
}

function isHtmlOrJsonErrorText(text: string): boolean {
  const head = text.replace(/^\uFEFF/, '').trimStart().slice(0, 256).toLowerCase();
  return (
    head.startsWith('<!doctype') ||
    head.startsWith('<html') ||
    head.startsWith('<head') ||
    head.startsWith('<body') ||
    head.startsWith('{"error"')
  );
}

function isHtmlOrJsonErrorBuffer(buf: ArrayBuffer): boolean {
  if (buf.byteLength === 0 || buf.byteLength > 64 * 1024) return false;
  try {
    const slice = new Uint8Array(buf, 0, Math.min(buf.byteLength, 256));
    const head = new TextDecoder('utf-8', { fatal: false }).decode(slice);
    return isHtmlOrJsonErrorText(head);
  } catch {
    return false;
  }
}

function sleepAbortable(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal.aborted) {
      reject(new DOMException('Aborted', 'AbortError'));
      return;
    }
    const timer = window.setTimeout(() => {
      signal.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    const onAbort = () => {
      window.clearTimeout(timer);
      reject(new DOMException('Aborted', 'AbortError'));
    };
    signal.addEventListener('abort', onAbort, { once: true });
  });
}

async function fetchWithRetry(
  url: string,
  init: RequestInit,
  options: { maxRetries?: number; timeoutMs?: number; callerSignal: AbortSignal }
): Promise<Response> {
  const maxRetries = options.maxRetries ?? 3;
  const timeoutMs = options.timeoutMs ?? 20000;
  let lastErr: unknown = null;

  for (let attempt = 0; attempt <= maxRetries; attempt += 1) {
    if (options.callerSignal.aborted) {
      throw new DOMException('Aborted', 'AbortError');
    }
    const attemptController = new AbortController();
    let timedOut = false;
    const onCallerAbort = () => attemptController.abort();
    options.callerSignal.addEventListener('abort', onCallerAbort, { once: true });
    const timer = window.setTimeout(() => {
      timedOut = true;
      attemptController.abort();
    }, timeoutMs);

    try {
      const res = await fetch(url, { ...init, signal: attemptController.signal });
      window.clearTimeout(timer);
      options.callerSignal.removeEventListener('abort', onCallerAbort);

      if (res.ok || res.status === 206) {
        return res;
      }
      const retryableStatus =
        res.status === 408 || res.status === 429 || res.status >= 500 || (res.status === 403 && attempt === 0);
      if (!retryableStatus || attempt === maxRetries) {
        return res;
      }
      const retryAfterSec = parseInt(res.headers.get('retry-after') || '', 10);
      const waitMs =
        Number.isFinite(retryAfterSec) && retryAfterSec > 0
          ? Math.min(10000, retryAfterSec * 1000)
          : Math.min(8000, 600 * Math.pow(2, attempt)) + Math.floor(Math.random() * 350);
      void res.body?.cancel();
      await sleepAbortable(waitMs, options.callerSignal);
    } catch (err) {
      window.clearTimeout(timer);
      options.callerSignal.removeEventListener('abort', onCallerAbort);
      if (options.callerSignal.aborted) {
        throw new DOMException('Aborted', 'AbortError');
      }
      lastErr = timedOut ? new Error(`Request timed out after ${Math.round(timeoutMs / 1000)}s`) : err;
      if (attempt === maxRetries) {
        throw lastErr;
      }
      const waitMs = Math.min(8000, 600 * Math.pow(2, attempt)) + Math.floor(Math.random() * 350);
      await sleepAbortable(waitMs, options.callerSignal);
    }
  }
  throw lastErr || new Error('Network request failed');
}

function srtToVtt(raw: string): string {
  const normalized = raw
    .replace(/\r+/g, '')
    .replace(/(\d{2}:\d{2}:\d{2}),(\d{3})/g, '$1.$2');
  return normalized.trim().startsWith('WEBVTT')
    ? normalized
    : `WEBVTT\n\n${normalized}`;
}

function unwrapProxyUrl(url: string): string {
  try {
    const parsed = new URL(url, window.location.origin);
    if (parsed.pathname === '/api/stream-proxy' || parsed.pathname === '/api/proxy') {
      return parsed.searchParams.get('url') || url;
    }
  } catch {
    // Ignore parse error
  }
  return url;
}

function resolvePlaylistAbsoluteUrl(rawRef: string, baseUrl: string): string {
  const trimmed = rawRef.trim();
  if (trimmed.startsWith('/api/')) {
    return new URL(trimmed, window.location.origin).toString();
  }
  if (/^https?:\/\//i.test(trimmed)) {
    return trimmed;
  }
  // Always resolve relative segment/key/variant paths against the unwrapped upstream base URL
  // so proxied manifests never resolve relative URIs to http://origin/api/seg.ts (404).
  const upstreamBase = unwrapProxyUrl(baseUrl);
  return new URL(trimmed, new URL(upstreamBase, window.location.origin)).toString();
}

interface ParsedHlsDownloadPlan {
  rewrittenPlaylist: string;
  tasks: HlsSegmentTask[];
}

async function resolveHlsMediaPlaylistPlan(
  initialUrl: string,
  downloadId: string,
  signal: AbortSignal
): Promise<ParsedHlsDownloadPlan> {
  let playlistFetchUrl = buildFetchableStreamUrl(initialUrl, false);
  let res = await fetchWithRetry(playlistFetchUrl, {}, { maxRetries: 3, timeoutMs: 18000, callerSignal: signal });
  if (!res.ok) {
    throw new Error(`Failed to fetch HLS manifest (HTTP ${res.status})`);
  }
  let text = await res.text();
  if (isHtmlOrJsonErrorText(text)) {
    throw new Error('HLS source returned an HTML/JSON error page instead of a playlist');
  }
  if (!text.includes('#EXTM3U')) {
    throw new Error('Upstream stream did not return a valid HLS playlist');
  }

  // Classify HLS Encryption Tiers early (Tier 3 DRM / EXT-X-SESSION-KEY cannot play from raw ciphertext)
  const checkHlsDrmUnsupported = (playlistText: string): string | null => {
    for (const rawLine of playlistText.split(/\r?\n/)) {
      const upper = rawLine.trim().toUpperCase();
      if (upper.startsWith('#EXT-X-SESSION-KEY:')) {
        return 'Stream uses HLS session DRM protection (#EXT-X-SESSION-KEY) unavailable for raw offline export.';
      }
      if (upper.startsWith('#EXT-X-KEY:')) {
        const methodMatch = upper.match(/METHOD=([^,\s]+)/);
        const method = (methodMatch?.[1] || '').trim();
        if (
          method &&
          method !== 'NONE' &&
          method !== 'AES-128'
        ) {
          return `Stream uses hardware DRM (${method}) that cannot be decrypted offline.`;
        }
        if (/URI="SKD:\/\//i.test(rawLine)) {
          return 'Stream uses FairPlay DRM (skd://) unavailable for offline download.';
        }
      }
    }
    return null;
  };

  const masterDrmError = checkHlsDrmUnsupported(text);
  if (masterDrmError) {
    throw new Error(masterDrmError);
  }

  // If master playlist, select preferred media stream variant (prefer <=720p for speed, fallback to best)
  if (text.includes('#EXT-X-STREAM-INF')) {
    const lines = text.split(/\r?\n/);
    const variants: Array<{ bandwidth: number; height: number; url: string }> = [];
    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i].trim();
      if (line.startsWith('#EXT-X-STREAM-INF')) {
        const bwMatch = line.match(/BANDWIDTH=(\d+)/i);
        const bw = bwMatch ? parseInt(bwMatch[1], 10) : 0;
        const resMatch = line.match(/RESOLUTION=\d+x(\d+)/i);
        const height = resMatch ? parseInt(resMatch[1], 10) : 0;
        let nextUri = '';
        for (let j = i + 1; j < lines.length; j += 1) {
          const cand = lines[j].trim();
          if (cand && !cand.startsWith('#')) {
            nextUri = cand;
            break;
          }
        }
        if (nextUri) {
          const absVariant = resolvePlaylistAbsoluteUrl(nextUri, playlistFetchUrl);
          variants.push({
            bandwidth: bw,
            height,
            url: buildFetchableStreamUrl(absVariant, false, playlistFetchUrl),
          });
        }
      }
    }
    if (variants.length > 0) {
      variants.sort((a, b) => {
        const aPref = a.height >= 480 && a.height <= 720 ? 1 : 0;
        const bPref = b.height >= 480 && b.height <= 720 ? 1 : 0;
        if (aPref !== bPref) return bPref - aPref;
        if (a.height && b.height && a.height !== b.height) return b.height - a.height;
        return b.bandwidth - a.bandwidth;
      });
      const chosen = variants[0];
      playlistFetchUrl = chosen.url;
      res = await fetchWithRetry(playlistFetchUrl, {}, { maxRetries: 3, timeoutMs: 18000, callerSignal: signal });
      if (!res.ok) {
        throw new Error(`Failed to fetch HLS media variant (HTTP ${res.status})`);
      }
      text = await res.text();
      if (isHtmlOrJsonErrorText(text) || !text.includes('#EXTM3U')) {
        throw new Error('HLS media variant returned an invalid playlist');
      }
      const mediaDrmError = checkHlsDrmUnsupported(text);
      if (mediaDrmError) {
        throw new Error(mediaDrmError);
      }
    }
  }

  const lines = text.split(/\r?\n/);
  const tasks: HlsSegmentTask[] = [];
  const rewrittenLines: string[] = [];

  let keyCounter = 0;
  let mapCounter = 0;
  let segCounter = 0;
  let pendingByteRange: { length: number; offset: number } | null = null;
  let lastByteRangeEnd = 0;

  for (let i = 0; i < lines.length; i += 1) {
    const rawLine = lines[i];
    const trimmed = rawLine.trim();

    if (!trimmed) {
      rewrittenLines.push(rawLine);
      continue;
    }

    if (trimmed.startsWith('#EXT-X-BYTERANGE:')) {
      const val = trimmed.slice('#EXT-X-BYTERANGE:'.length).trim();
      const parts = val.split('@');
      const len = parseInt(parts[0], 10);
      const offset = parts[1] !== undefined ? parseInt(parts[1], 10) : lastByteRangeEnd;
      if (Number.isFinite(len) && Number.isFinite(offset)) {
        pendingByteRange = { length: len, offset };
        lastByteRangeEnd = offset + len;
      }
      // Omit EXT-X-BYTERANGE in offline playlist because each segment becomes an individual decrypted unit
      continue;
    }

    if (trimmed.startsWith('#EXT-X-KEY:')) {
      const updated = rawLine.replace(/URI="([^"]+)"/i, (_m, uriVal: string) => {
        const unitId = `key-${keyCounter++}`;
        const abs = resolvePlaylistAbsoluteUrl(uriVal, playlistFetchUrl);
        tasks.push({
          unitId,
          url: buildFetchableStreamUrl(abs, false, playlistFetchUrl),
        });
        return `URI="offline-hls://${downloadId}/${unitId}"`;
      });
      rewrittenLines.push(updated);
      continue;
    }

    if (trimmed.startsWith('#EXT-X-MAP:')) {
      const brMatch = trimmed.match(/BYTERANGE="(\d+)(?:@(\d+))?"/i);
      const mapRangeHeader = brMatch
        ? `bytes=${parseInt(brMatch[2] || '0', 10)}-${parseInt(brMatch[2] || '0', 10) + parseInt(brMatch[1], 10) - 1}`
        : undefined;
      let updated = rawLine.replace(/URI="([^"]+)"/i, (_m, uriVal: string) => {
        const unitId = `init-${mapCounter++}`;
        const abs = resolvePlaylistAbsoluteUrl(uriVal, playlistFetchUrl);
        tasks.push({
          unitId,
          url: buildFetchableStreamUrl(abs, true, playlistFetchUrl),
          rangeHeader: mapRangeHeader,
        });
        return `URI="offline-hls://${downloadId}/${unitId}"`;
      });
      if (mapRangeHeader) {
        updated = updated.replace(/,?\s*BYTERANGE="[^"]+"/i, '');
      }
      rewrittenLines.push(updated);
      continue;
    }

    if (trimmed.startsWith('#')) {
      rewrittenLines.push(rawLine);
      continue;
    }

    const absSeg = resolvePlaylistAbsoluteUrl(trimmed, playlistFetchUrl);
    const unitId = `seg-${segCounter++}`;
    const rangeHeader = pendingByteRange
      ? `bytes=${pendingByteRange.offset}-${pendingByteRange.offset + pendingByteRange.length - 1}`
      : undefined;
    pendingByteRange = null;

    tasks.push({
      unitId,
      url: buildFetchableStreamUrl(absSeg, true, playlistFetchUrl),
      rangeHeader,
    });
    rewrittenLines.push(`offline-hls://${downloadId}/${unitId}`);
  }

  const segCount = tasks.filter((t) => t.unitId.startsWith('seg-')).length;
  if (segCount === 0) {
    throw new Error('HLS playlist contains no downloadable video segments');
  }

  // Ensure VOD playlists terminate cleanly offline
  const hasEndList = rewrittenLines.some((l) => l.trim() === '#EXT-X-ENDLIST');
  if (!hasEndList) {
    rewrittenLines.push('#EXT-X-ENDLIST');
  }

  return {
    rewrittenPlaylist: rewrittenLines.join('\n'),
    tasks,
  };
}

type Subscriber = (items: OfflineDownloadItem[]) => void;

class OfflineDownloadService {
  private subscribers = new Set<Subscriber>();
  private abortControllers = new Map<string, AbortController>();
  private cancelReason = new Map<string, 'canceled' | 'paused'>();

  subscribe(fn: Subscriber): () => void {
    this.subscribers.add(fn);
    return () => {
      this.subscribers.delete(fn);
    };
  }

  private async notifySubscribers(): Promise<void> {
    const all = await this.getAllDownloads();
    for (const fn of this.subscribers) {
      fn(all);
    }
  }

  async getAllDownloads(): Promise<OfflineDownloadItem[]> {
    if (typeof indexedDB === 'undefined') return [];
    try {
      const db = await openVaultDb();
      const tx = db.transaction(VAULT_ITEMS_STORE, 'readonly');
      const items = await idbRequest<OfflineDownloadItem[]>(
        tx.objectStore(VAULT_ITEMS_STORE).getAll()
      );
      return (items || []).sort((a, b) => b.updatedAt - a.updatedAt);
    } catch {
      return [];
    }
  }

  async getDownloadById(id: string): Promise<OfflineDownloadItem | null> {
    if (typeof indexedDB === 'undefined') return null;
    try {
      const db = await openVaultDb();
      const tx = db.transaction(VAULT_ITEMS_STORE, 'readonly');
      const item = await idbRequest<OfflineDownloadItem | undefined>(
        tx.objectStore(VAULT_ITEMS_STORE).get(id)
      );
      return item || null;
    } catch {
      return null;
    }
  }

  private async saveItem(item: OfflineDownloadItem): Promise<OfflineDownloadItem> {
    const updated: OfflineDownloadItem = { ...item, updatedAt: Date.now() };
    const db = await openVaultDb();
    const tx = db.transaction(VAULT_ITEMS_STORE, 'readwrite');
    tx.objectStore(VAULT_ITEMS_STORE).put(updated);
    await idbTxComplete(tx);
    await this.notifySubscribers();
    return updated;
  }

  async reconcileInterruptedDownloads(): Promise<OfflineDownloadItem[]> {
    try {
      const all = await this.getAllDownloads();
      let changed = false;
      for (const item of all) {
        if ((item.status === 'downloading' || item.status === 'queued') && !this.abortControllers.has(item.id)) {
          item.status = 'paused';
          item.errorMessage = 'Download interrupted when session closed. Click Continue to resume.';
          item.updatedAt = Date.now();
          changed = true;
          const db = await openVaultDb();
          const tx = db.transaction(VAULT_ITEMS_STORE, 'readwrite');
          tx.objectStore(VAULT_ITEMS_STORE).put(item);
          await idbTxComplete(tx);
        }
      }
      if (changed) {
        await this.notifySubscribers();
      }
      return this.getAllDownloads();
    } catch {
      return [];
    }
  }

  async getStorageInfo(): Promise<OfflineVaultStorageInfo> {
    const items = await this.getAllDownloads().catch(() => [] as OfflineDownloadItem[]);
    const vaultBytes = items.reduce((sum, item) => sum + (item.bytesDownloaded || 0), 0);
    const completedCount = items.filter((i) => i.status === 'completed').length;
    let quotaBytes: number | null = null;
    let usageBytes: number | null = null;
    try {
      if (typeof navigator !== 'undefined' && navigator.storage?.estimate) {
        const est = await navigator.storage.estimate();
        quotaBytes = typeof est.quota === 'number' ? est.quota : null;
        usageBytes = typeof est.usage === 'number' ? est.usage : null;
      }
    } catch {
      // Storage estimate unavailable
    }
    return { vaultBytes, completedCount, quotaBytes, usageBytes };
  }

  async startDownload(
    target: ServerPickerTarget,
    preferredSource?: StreamSource,
    existingSources?: StreamSource[],
    existingSubtitles?: SubtitleTrack[]
  ): Promise<OfflineDownloadItem> {
    // Ensure key can be created in secure context first
    const keyInfo = await getOrCreateAppVaultKey();

    let resolvedSources = existingSources || [];
    let resolvedSubtitles = existingSubtitles || [];

    if (preferredSource) {
      if (!resolvedSources.some((s) => s.id === preferredSource.id)) {
        resolvedSources = [preferredSource, ...resolvedSources];
      }
    }

    if (resolvedSources.length === 0) {
      const query = {
        tmdbId: target.mediaId,
        imdbId: target.imdbId,
        dejavuId: target.dejavuId,
        archiveIdentifier: target.archiveIdentifier,
        mediaType: target.mediaType,
        title: target.title,
        genreIds: target.genreIds,
        originalLanguage: target.originalLanguage,
        releaseYear: target.releaseYear,
        seasonNumber: target.seasonNumber,
        episodeNumber: target.episodeNumber,
      };
      const res =
        target.mediaType === 'tv'
          ? await streamProviderService.resolveEpisodeStreams(query)
          : await streamProviderService.resolveMovieStreams(query);
      resolvedSources = res.sources || [];
      resolvedSubtitles = res.subtitles || [];
    }

    const rankedSources = rankDownloadableSources(resolvedSources);
    const chosenSource =
      (preferredSource && (preferredSource.format === 'mp4' || preferredSource.format === 'hls')
        ? preferredSource
        : null) || rankedSources[0] || null;
    const fallbackSources = rankedSources.filter(
      (s) => s.url.split('#')[0].trim() !== chosenSource?.url.split('#')[0].trim()
    ).slice(0, 6);

    const mediaKey = buildOfflineMediaKey(
      target.mediaType,
      target.mediaId,
      target.seasonNumber,
      target.episodeNumber
    );

    const allExisting = await this.getAllDownloads();
    const existingForKey = allExisting.find((d) => d.key === mediaKey);
    const id = existingForKey?.id || `dl-${mediaKey}-${Date.now()}`;

    if (existingForKey && this.abortControllers.has(existingForKey.id)) {
      this.cancelReason.set(existingForKey.id, 'canceled');
      this.abortControllers.get(existingForKey.id)?.abort();
    }

    // Clear stale chunks when starting a fresh download for the same title
    if (existingForKey) {
      await deleteDownloadUnitsFromDb(existingForKey.id);
    }

    if (!chosenSource) {
      const failedStub: OfflineDownloadItem = {
        id,
        key: mediaKey,
        mediaId: target.mediaId,
        mediaType: target.mediaType,
        title: target.title,
        subtitle: target.subtitle,
        posterPath: target.posterPath,
        backdropPath: target.backdropPath,
        fallbackPoster: target.fallbackPoster,
        fallbackBackdrop: target.fallbackBackdrop,
        imdbId: target.imdbId,
        dejavuId: target.dejavuId,
        archiveIdentifier: target.archiveIdentifier,
        originalLanguage: target.originalLanguage,
        releaseYear: target.releaseYear,
        seasonNumber: target.seasonNumber,
        episodeNumber: target.episodeNumber,
        episodeTitle: target.episodeTitle,
        providerName: 'No Direct Mirror',
        quality: 'Unavailable',
        format: 'mp4',
        mimeType: 'video/mp4',
        sourceUrl: '',
        sourceId: '',
        status: 'failed',
        progress: 0,
        bytesDownloaded: 0,
        totalBytes: 0,
        completedUnits: 0,
        totalUnits: 0,
        encryptionAlg: 'AES-GCM-256',
        keyFingerprint: keyInfo.fingerprint,
        errorMessage:
          'No downloadable MP4 or HLS stream was available for this title. Try selecting a server manually.',
        createdAt: existingForKey?.createdAt || Date.now(),
        updatedAt: Date.now(),
      };
      return this.saveItem(failedStub);
    }

    const format: 'mp4' | 'hls' =
      chosenSource.format === 'hls' || chosenSource.url.toLowerCase().includes('.m3u8')
        ? 'hls'
        : 'mp4';

    const newItem: OfflineDownloadItem = {
      id,
      key: mediaKey,
      mediaId: target.mediaId,
      mediaType: target.mediaType,
      title: target.title,
      subtitle: target.subtitle,
      posterPath: target.posterPath,
      backdropPath: target.backdropPath,
      fallbackPoster: target.fallbackPoster,
      fallbackBackdrop: target.fallbackBackdrop,
      imdbId: target.imdbId,
      dejavuId: target.dejavuId,
      archiveIdentifier: target.archiveIdentifier,
      originalLanguage: target.originalLanguage,
      releaseYear: target.releaseYear,
      seasonNumber: target.seasonNumber,
      episodeNumber: target.episodeNumber,
      episodeTitle: target.episodeTitle,
      providerName: chosenSource.providerName,
      quality: chosenSource.quality || 'HD',
      audioLanguage: chosenSource.audioLanguage,
      format,
      mimeType: format === 'hls' ? 'application/vnd.apple.mpegurl' : 'video/mp4',
      sourceUrl: chosenSource.url,
      sourceId: chosenSource.id,
      status: 'downloading',
      progress: 0,
      bytesDownloaded: 0,
      totalBytes: 0,
      completedUnits: 0,
      totalUnits: 0,
      encryptionAlg: 'AES-GCM-256',
      keyFingerprint: keyInfo.fingerprint,
      createdAt: existingForKey?.createdAt || Date.now(),
      updatedAt: Date.now(),
    };

    await this.saveItem(newItem);
    void this.runDownloadJob(newItem, resolvedSubtitles, fallbackSources);
    return newItem;
  }

  async cancelDownload(id: string, pauseOnly = false): Promise<void> {
    const controller = this.abortControllers.get(id);
    this.cancelReason.set(id, pauseOnly ? 'paused' : 'canceled');
    if (controller) {
      controller.abort();
      return;
    }
    const existing = await this.getDownloadById(id);
    if (existing && existing.status !== 'completed') {
      await this.saveItem({
        ...existing,
        status: pauseOnly ? 'paused' : 'canceled',
        errorMessage: pauseOnly
          ? 'Download paused. Click Continue to resume encrypted download.'
          : 'Download canceled. Click Continue to resume where you left off.',
      });
    }
  }

  async continueDownload(id: string): Promise<void> {
    const existing = await this.getDownloadById(id);
    if (!existing) return;
    if (existing.status === 'completed' || existing.status === 'downloading') return;

    if (!existing.sourceUrl) {
      await this.startDownload({
        mediaId: existing.mediaId,
        mediaType: existing.mediaType,
        title: existing.title,
        subtitle: existing.subtitle,
        posterPath: existing.posterPath,
        backdropPath: existing.backdropPath,
        fallbackPoster: existing.fallbackPoster,
        fallbackBackdrop: existing.fallbackBackdrop,
        imdbId: existing.imdbId,
        dejavuId: existing.dejavuId,
        archiveIdentifier: existing.archiveIdentifier,
        originalLanguage: existing.originalLanguage,
        releaseYear: existing.releaseYear,
        seasonNumber: existing.seasonNumber,
        episodeNumber: existing.episodeNumber,
        episodeTitle: existing.episodeTitle,
      });
      return;
    }

    const updated = await this.saveItem({
      ...existing,
      status: 'downloading',
      errorMessage: undefined,
    });
    void this.runDownloadJob(updated, [], []);
  }

  async deleteDownload(id: string): Promise<void> {
    const controller = this.abortControllers.get(id);
    if (controller) {
      this.cancelReason.set(id, 'canceled');
      controller.abort();
    }
    await deleteDownloadUnitsFromDb(id);
    const db = await openVaultDb();
    const tx = db.transaction(VAULT_ITEMS_STORE, 'readwrite');
    tx.objectStore(VAULT_ITEMS_STORE).delete(id);
    await idbTxComplete(tx);
    await this.notifySubscribers();
  }

  async clearAllDownloads(): Promise<void> {
    for (const [id, controller] of this.abortControllers.entries()) {
      this.cancelReason.set(id, 'canceled');
      controller.abort();
    }
    const db = await openVaultDb();
    const tx = db.transaction(
      [VAULT_ITEMS_STORE, VAULT_CHUNKS_STORE, VAULT_HLS_META_STORE],
      'readwrite'
    );
    tx.objectStore(VAULT_ITEMS_STORE).clear();
    tx.objectStore(VAULT_CHUNKS_STORE).clear();
    tx.objectStore(VAULT_HLS_META_STORE).clear();
    await idbTxComplete(tx);
    await this.notifySubscribers();
  }

  private async runDownloadJob(
    itemSnapshot: OfflineDownloadItem,
    rawSubtitles: SubtitleTrack[],
    fallbackSources: StreamSource[] = []
  ): Promise<void> {
    let item = { ...itemSnapshot };
    const controller = new AbortController();
    this.abortControllers.set(item.id, controller);
    this.cancelReason.delete(item.id);

    const attempts: Array<{ sourceUrl: string; format: 'mp4' | 'hls'; providerName: string; quality: string; sourceId: string; audioLanguage?: string }> = [
      {
        sourceUrl: item.sourceUrl,
        format: item.format,
        providerName: item.providerName,
        quality: item.quality,
        sourceId: item.sourceId,
        audioLanguage: item.audioLanguage,
      },
      ...fallbackSources.map((s) => ({
        sourceUrl: s.url,
        format: (s.format === 'hls' || s.url.toLowerCase().includes('.m3u8') ? 'hls' : 'mp4') as 'mp4' | 'hls',
        providerName: s.providerName,
        quality: s.quality || 'HD',
        sourceId: s.id,
        audioLanguage: s.audioLanguage,
      })),
    ];

    try {
      let lastError: unknown = null;
      let downloaded = false;

      for (let i = 0; i < attempts.length; i += 1) {
        if (controller.signal.aborted) {
          throw new DOMException('Aborted', 'AbortError');
        }
        const cand = attempts[i];
        if (i > 0) {
          await deleteDownloadUnitsFromDb(item.id);
          item = {
            ...item,
            sourceUrl: cand.sourceUrl,
            sourceId: cand.sourceId,
            format: cand.format,
            mimeType: cand.format === 'hls' ? 'application/vnd.apple.mpegurl' : 'video/mp4',
            providerName: cand.providerName,
            quality: cand.quality,
            audioLanguage: cand.audioLanguage,
            bytesDownloaded: 0,
            totalBytes: 0,
            completedUnits: 0,
            totalUnits: 0,
            progress: 0,
            errorMessage: `Switching to backup mirror (${cand.providerName})...`,
          };
          await this.saveItem(item);
        }

        try {
          if (item.sourceUrl.includes('/api/torrent/stream')) {
            const urlObj = new URL(item.sourceUrl, window.location.origin);
            const prepRes = await fetchWithRetry(
              `/api/torrent/prepare?${urlObj.searchParams.toString()}`,
              { method: 'POST' },
              { maxRetries: 2, timeoutMs: 20000, callerSignal: controller.signal }
            );
            if (!prepRes.ok) {
              throw new Error('Could not initialize torrent swarm for offline download.');
            }
          }

          if (item.format === 'hls') {
            item = await this.downloadAndEncryptHls(item, controller.signal);
          } else {
            item = await this.downloadAndEncryptMp4(item, controller.signal);
          }
          downloaded = true;
          break;
        } catch (attemptErr) {
          if (
            controller.signal.aborted ||
            (attemptErr instanceof DOMException && attemptErr.name === 'AbortError')
          ) {
            throw attemptErr;
          }
          lastError = attemptErr;
        }
      }

      if (!downloaded) {
        throw lastError || new Error('All available mirrors failed to download.');
      }

      // Encrypt offline subtitle tracks concurrently with a short timeout so dead subtitle URLs never stall completion at 99-100%
      if (rawSubtitles.length > 0 && (!item.subtitles || item.subtitles.length === 0)) {
        const subTargets = rawSubtitles.slice(0, 3);
        const subResults = await Promise.allSettled(
          subTargets.map(async (sub, subIdx) => {
            if (controller.signal.aborted) return null;
            const subUrl = buildFetchableStreamUrl(sub.url, false);
            const sRes = await fetchWithRetry(
              subUrl,
              {},
              { maxRetries: 0, timeoutMs: 4000, callerSignal: controller.signal }
            );
            if (!sRes.ok) return null;
            const rawText = await sRes.text();
            if (!rawText.trim()) return null;
            const vttText = sub.format === 'srt' ? srtToVtt(rawText) : rawText;
            const encoded = new TextEncoder().encode(vttText);
            const buf = new ArrayBuffer(encoded.byteLength);
            new Uint8Array(buf).set(encoded);
            await encryptAndStoreUnit(item.id, `sub-${subIdx}`, buf);
            return {
              id: sub.id || `offline-sub-${subIdx}`,
              label: sub.label,
              language: sub.language,
            } as OfflineSubtitleTrack;
          })
        );
        item.subtitles = subResults
          .filter((r): r is PromiseFulfilledResult<OfflineSubtitleTrack | null> => r.status === 'fulfilled')
          .map((r) => r.value)
          .filter((t): t is OfflineSubtitleTrack => Boolean(t));
      }

      item.status = 'completed';
      item.progress = 100;
      item.errorMessage = undefined;
      await this.saveItem(item);
    } catch (err) {
      const reason = this.cancelReason.get(item.id);
      const isAbort =
        controller.signal.aborted ||
        (err instanceof DOMException && err.name === 'AbortError');
      const latest = (await this.getDownloadById(item.id)) || item;

      if (isAbort) {
        const finalStatus = reason === 'paused' ? 'paused' : 'canceled';
        await this.saveItem({
          ...latest,
          status: finalStatus,
          errorMessage:
            finalStatus === 'paused'
              ? 'Download paused. Click Continue to resume encrypted download.'
              : 'Download canceled. Click Continue to resume or restart.',
        });
      } else {
        const message =
          err instanceof Error
            ? err.message
            : 'Download failed due to a network or stream error.';
        await this.saveItem({
          ...latest,
          status: 'failed',
          errorMessage: `${message} Click Continue to retry.`,
        });
      }
    } finally {
      this.abortControllers.delete(item.id);
      this.cancelReason.delete(item.id);
    }
  }

  private async downloadAndEncryptMp4(
    item: OfflineDownloadItem,
    signal: AbortSignal
  ): Promise<OfflineDownloadItem> {
    const fetchUrl = buildFetchableStreamUrl(item.sourceUrl, false);
    const isRemux = item.sourceUrl.includes('remux=1') || fetchUrl.includes('remux=1');

    if (isRemux && (item.completedUnits || 0) > 0) {
      await deleteDownloadUnitsFromDb(item.id);
      item = { ...item, bytesDownloaded: 0, completedUnits: 0, totalUnits: 0, progress: 0 };
    }

    // Step 1: Probe Range support & file size on non-remux direct streams (split files >= 20 MB across parallel connections per architecture)
    let probeContentType = '';
    let probedTotalBytes = 0;
    let supportsRangeSplit = false;

    const isP2pStream = fetchUrl.includes('/api/torrent/stream');
    if (!isRemux && !isP2pStream) {
      try {
        const probeRes = await fetchWithRetry(
          fetchUrl,
          { headers: { Range: 'bytes=0-0' } },
          { maxRetries: 1, timeoutMs: 10000, callerSignal: signal }
        );
        probeContentType = (probeRes.headers.get('content-type') || '').toLowerCase();
        if (probeContentType.includes('mpegurl') || probeContentType.includes('m3u8')) {
          void probeRes.body?.cancel();
          return this.downloadAndEncryptHls(
            { ...item, format: 'hls', mimeType: 'application/vnd.apple.mpegurl' },
            signal
          );
        }
        if (probeContentType.includes('text/html') || probeContentType.includes('application/json')) {
          void probeRes.body?.cancel();
          throw new Error('Stream server returned an HTML/JSON error page instead of video.');
        }
        const cr = probeRes.headers.get('content-range') || '';
        const crMatch = /\/(\d+)$/.exec(cr);
        if (probeRes.status === 206 && crMatch) {
          probedTotalBytes = parseInt(crMatch[1], 10);
          supportsRangeSplit = Number.isFinite(probedTotalBytes) && probedTotalBytes >= 20 * 1024 * 1024;
        }
        void probeRes.body?.cancel();
      } catch (probeErr) {
        if (signal.aborted || (probeErr instanceof DOMException && probeErr.name === 'AbortError')) {
          throw probeErr;
        }
      }
    }

    // Fast Path A: Multi-connection parallel HTTP Range pipeline for files >= 20 MB (4-6 workers, zero-gap resume)
    if (supportsRangeSplit && probedTotalBytes >= 20 * 1024 * 1024) {
      const totalChunks = Math.ceil(probedTotalBytes / MP4_CHUNK_BYTES);
      const pendingIndices: number[] = [];
      let existingBytes = 0;
      let existingUnits = 0;

      for (let i = 0; i < totalChunks; i += 1) {
        const stored = await getChunkRecord(item.id, `chunk-${i}`);
        if (stored) {
          existingUnits += 1;
          existingBytes += stored.byteLength;
        } else {
          pendingIndices.push(i);
        }
      }

      let bytesDownloaded = existingBytes;
      let completedChunks = existingUnits;
      let lastSaveAt = Date.now();
      let cursor = 0;
      let workerCount = probedTotalBytes >= 220 * 1024 * 1024 ? 6 : 4;
      let fatalError: Error | null = null;
      let cooldownUntil = 0;

      item = {
        ...item,
        totalBytes: probedTotalBytes,
        bytesDownloaded,
        completedUnits: completedChunks,
        totalUnits: totalChunks,
        progress: totalChunks > 0 ? Math.min(99, Math.round((completedChunks / totalChunks) * 100)) : 0,
      };
      await this.saveItem(item);

      const fetchAndStoreChunk = async (chunkIdx: number) => {
        const start = chunkIdx * MP4_CHUNK_BYTES;
        const end = Math.min(probedTotalBytes - 1, start + MP4_CHUNK_BYTES - 1);
        const expectedLen = end - start + 1;
        const nowTs = Date.now();
        if (cooldownUntil > nowTs) {
          await sleepAbortable(cooldownUntil - nowTs, signal);
        }

        const chunkRes = await fetchWithRetry(
          fetchUrl,
          { headers: { Range: `bytes=${start}-${end}` } },
          { maxRetries: 4, timeoutMs: 25000, callerSignal: signal }
        );
        if (chunkRes.status === 429 || chunkRes.status === 503) {
          workerCount = Math.max(2, Math.floor(workerCount * 0.6));
          const retryAfter = parseInt(chunkRes.headers.get('retry-after') || '', 10);
          const backoffMs = Number.isFinite(retryAfter) && retryAfter > 0 ? Math.min(10000, retryAfter * 1000) : 1400;
          cooldownUntil = Math.max(cooldownUntil, Date.now() + backoffMs);
          void chunkRes.body?.cancel();
          throw new Error(`HTTP ${chunkRes.status}`);
        }
        if (!chunkRes.ok && chunkRes.status !== 206) {
          void chunkRes.body?.cancel();
          throw new Error(`Range chunk ${chunkIdx} failed (HTTP ${chunkRes.status})`);
        }
        const buf = await chunkRes.arrayBuffer();
        if (buf.byteLength === 0) {
          throw new Error(`Range chunk ${chunkIdx} returned empty body`);
        }
        if (chunkIdx === 0 && isHtmlOrJsonErrorBuffer(buf)) {
          throw new Error('Stream server returned an HTML/JSON error page instead of video.');
        }
        const finalBuf = buf.byteLength > expectedLen ? buf.slice(0, expectedLen) : buf;
        await encryptAndStoreUnit(item.id, `chunk-${chunkIdx}`, finalBuf);

        completedChunks += 1;
        bytesDownloaded += finalBuf.byteLength;
        const now = Date.now();
        if (now - lastSaveAt > 450 || completedChunks === totalChunks) {
          lastSaveAt = now;
          item = {
            ...item,
            totalBytes: probedTotalBytes,
            bytesDownloaded,
            completedUnits: completedChunks,
            totalUnits: totalChunks,
            progress: Math.min(99, Math.round((bytesDownloaded / probedTotalBytes) * 100)),
          };
          await this.saveItem(item);
        }
      };

      const failedChunks: number[] = [];
      const rangeWorker = async (workerId: number) => {
        while (cursor < pendingIndices.length) {
          if (signal.aborted) throw new DOMException('Aborted', 'AbortError');
          if (fatalError) return;
          if (workerId >= workerCount) {
            await sleepAbortable(300, signal);
            continue;
          }
          const nextPos = cursor;
          cursor += 1;
          const cIdx = pendingIndices[nextPos];
          try {
            await fetchAndStoreChunk(cIdx);
          } catch (err) {
            if (signal.aborted || (err instanceof DOMException && err.name === 'AbortError')) {
              throw err;
            }
            const msg = err instanceof Error ? err.message : '';
            if (/HTML\/JSON|HTTP 401|HTTP 403|HTTP 404|HTTP 410|HTTP 451/.test(msg)) {
              fatalError = err instanceof Error ? err : new Error(msg);
              return;
            }
            failedChunks.push(cIdx);
            if (!fatalError && err instanceof Error) {
              // Keep first error message for reporting if retry pass fails
            }
          }
        }
      };

      await Promise.all(
        Array.from({ length: Math.min(workerCount, pendingIndices.length) }, (_, wid) => rangeWorker(wid))
      );

      if (fatalError) throw fatalError;

      if (failedChunks.length > 0) {
        await sleepAbortable(750, signal);
        for (const cIdx of failedChunks) {
          if (signal.aborted) throw new DOMException('Aborted', 'AbortError');
          await fetchAndStoreChunk(cIdx);
        }
      }

      return {
        ...item,
        mimeType: probeContentType.startsWith('video/') ? probeContentType : 'video/mp4',
        bytesDownloaded,
        totalBytes: Math.max(probedTotalBytes, bytesDownloaded),
        completedUnits: totalChunks,
        totalUnits: totalChunks,
      };
    }

    // Path B: Single persistent keep-alive stream for <20 MB assets, non-Range servers, or live FFmpeg remuxes
    const alignedCompleted = isRemux ? 0 : Math.max(0, item.completedUnits || 0);
    let resumeOffset = alignedCompleted * MP4_CHUNK_BYTES;
    let nextChunkIndex = alignedCompleted;

    const headers: Record<string, string> = {};
    if (resumeOffset > 0 && !isRemux) {
      headers['Range'] = `bytes=${resumeOffset}-`;
    }

    const res = await fetchWithRetry(
      fetchUrl,
      { headers },
      { maxRetries: 3, timeoutMs: isP2pStream ? 50000 : 25000, callerSignal: signal }
    );
    if (!res.ok) {
      throw new Error(`Stream server returned HTTP ${res.status}`);
    }

    const contentType = (res.headers.get('content-type') || '').toLowerCase();
    if (contentType.includes('mpegurl') || contentType.includes('m3u8')) {
      return this.downloadAndEncryptHls({ ...item, format: 'hls', mimeType: 'application/vnd.apple.mpegurl' }, signal);
    }
    if (contentType.includes('text/html') || contentType.includes('application/json')) {
      void res.body?.cancel();
      throw new Error('Stream server returned an HTML/JSON error page instead of video.');
    }

    if (resumeOffset > 0 && res.status !== 206) {
      // Server ignored Range header; restart cleanly from 0
      resumeOffset = 0;
      nextChunkIndex = 0;
      await deleteDownloadUnitsFromDb(item.id);
      item = { ...item, bytesDownloaded: 0, completedUnits: 0, totalUnits: 0, progress: 0 };
    }

    const contentRange = res.headers.get('content-range');
    let totalBytes = item.totalBytes || 0;
    if (contentRange) {
      const m = contentRange.match(/\/(\d+)$/);
      if (m) totalBytes = parseInt(m[1], 10);
    } else {
      const cl = parseInt(res.headers.get('content-length') || '0', 10);
      if (cl > 0) totalBytes = resumeOffset + cl;
    }

    const reader = res.body?.getReader();
    if (!reader) {
      throw new Error('Readable stream body is not available from stream server.');
    }

    let bytesDownloaded = resumeOffset;
    const staging = new Uint8Array(MP4_CHUNK_BYTES);
    let stagingOffset = 0;
    let lastUiUpdateAt = Date.now();

    const flushStaging = async () => {
      if (stagingOffset === 0) return;
      const chunkBuf = staging.slice(0, stagingOffset).buffer;
      if (nextChunkIndex === 0 && isHtmlOrJsonErrorBuffer(chunkBuf)) {
        throw new Error('Stream server returned an HTML/JSON error page instead of video.');
      }
      await encryptAndStoreUnit(item.id, `chunk-${nextChunkIndex}`, chunkBuf);
      bytesDownloaded += stagingOffset;
      nextChunkIndex += 1;
      stagingOffset = 0;
      item = {
        ...item,
        totalBytes,
        bytesDownloaded,
        completedUnits: nextChunkIndex,
        totalUnits: totalBytes > 0 ? Math.ceil(totalBytes / MP4_CHUNK_BYTES) : nextChunkIndex,
        progress:
          totalBytes > 0
            ? Math.min(99, Math.round((bytesDownloaded / totalBytes) * 100))
            : Math.min(95, nextChunkIndex * 2),
      };
      await this.saveItem(item);
      lastUiUpdateAt = Date.now();
    };

    try {
      while (true) {
        if (signal.aborted) {
          throw new DOMException('Aborted', 'AbortError');
        }
        const { done, value } = await readChunkWithTimeout(reader, 22000, signal);
        if (done) break;
        if (!value || value.byteLength === 0) continue;

        let offset = 0;
        while (offset < value.byteLength) {
          const space = MP4_CHUNK_BYTES - stagingOffset;
          const take = Math.min(space, value.byteLength - offset);
          staging.set(value.subarray(offset, offset + take), stagingOffset);
          stagingOffset += take;
          offset += take;

          if (stagingOffset === MP4_CHUNK_BYTES) {
            await flushStaging();
          }
        }

        const liveBytes = bytesDownloaded + stagingOffset;
        if (totalBytes > 0 && liveBytes >= totalBytes) {
          void reader.cancel().catch(() => {});
          break;
        }

        const now = Date.now();
        if (now - lastUiUpdateAt > 550) {
          lastUiUpdateAt = now;
          item = {
            ...item,
            totalBytes,
            bytesDownloaded: liveBytes,
            progress:
              totalBytes > 0
                ? Math.min(99, Math.round((liveBytes / totalBytes) * 100))
                : item.progress,
          };
          await this.saveItem(item);
        }
      }

      await flushStaging();
    } finally {
      reader.releaseLock();
    }

    if (nextChunkIndex === 0) {
      throw new Error('Stream returned zero media bytes.');
    }

    return {
      ...item,
      mimeType: contentType.startsWith('video/') ? contentType : 'video/mp4',
      bytesDownloaded,
      totalBytes: Math.max(totalBytes, bytesDownloaded),
      completedUnits: nextChunkIndex,
      totalUnits: nextChunkIndex,
    };
  }

  private async downloadAndEncryptHls(
    item: OfflineDownloadItem,
    signal: AbortSignal
  ): Promise<OfflineDownloadItem> {
    let tasks: HlsSegmentTask[] = [];
    const existingManifestChunk = await getChunkRecord(item.id, 'manifest');

    const db = await openVaultDb();
    const tx = db.transaction(VAULT_HLS_META_STORE, 'readonly');
    const existingMeta = await idbRequest<HlsMetaRecord | undefined>(
      tx.objectStore(VAULT_HLS_META_STORE).get(item.id)
    );
    if (existingMeta?.tasks?.length && existingManifestChunk) {
      tasks = existingMeta.tasks;
    }

    if (tasks.length === 0) {
      const plan = await resolveHlsMediaPlaylistPlan(item.sourceUrl, item.id, signal);
      tasks = plan.tasks;

      const manifestBytes = new TextEncoder().encode(plan.rewrittenPlaylist);
      const manifestBuf = new ArrayBuffer(manifestBytes.byteLength);
      new Uint8Array(manifestBuf).set(manifestBytes);
      await encryptAndStoreUnit(item.id, 'manifest', manifestBuf);

      const metaDb = await openVaultDb();
      const metaTx = metaDb.transaction(VAULT_HLS_META_STORE, 'readwrite');
      metaTx.objectStore(VAULT_HLS_META_STORE).put({ downloadId: item.id, tasks });
      await idbTxComplete(metaTx);
    }

    let completedCount = 0;
    let totalBytesDownloaded = 0;
    const pendingTasks: HlsSegmentTask[] = [];

    for (const task of tasks) {
      const stored = await getChunkRecord(item.id, task.unitId);
      if (stored) {
        completedCount += 1;
        totalBytesDownloaded += stored.byteLength;
      } else {
        pendingTasks.push(task);
      }
    }

    const totalUnits = tasks.length;
    item = {
      ...item,
      completedUnits: completedCount,
      totalUnits,
      bytesDownloaded: totalBytesDownloaded,
      progress: totalUnits > 0 ? Math.round((completedCount / totalUnits) * 100) : 0,
    };
    await this.saveItem(item);

    // AIMD Adaptive Concurrency (4 -> 16 in-flight segment requests; additive increase on smooth hits, multiplicative decrease on 429/503)
    let cursor = 0;
    let lastSaveAt = Date.now();
    const maxConcurrency = 16;
    const minConcurrency = 4;
    let targetConcurrency = 6;
    let smoothStreak = 0;
    let globalCooldownUntil = 0;
    const failedTasks: HlsSegmentTask[] = [];
    let firstSegError: Error | null = null;
    let fatalAbortError: Error | null = null;

    const downloadOneTask = async (task: HlsSegmentTask): Promise<void> => {
      const waitMs = globalCooldownUntil - Date.now();
      if (waitMs > 0) {
        await sleepAbortable(waitMs, signal);
      }
      const headers: Record<string, string> = {};
      if (task.rangeHeader) headers['Range'] = task.rangeHeader;

      const segRes = await fetchWithRetry(
        task.url,
        { headers },
        { maxRetries: 3, timeoutMs: 22000, callerSignal: signal }
      );
      if (!segRes.ok && segRes.status !== 206) {
        if (segRes.status === 429 || segRes.status === 503) {
          targetConcurrency = Math.max(minConcurrency, Math.floor(targetConcurrency * 0.6));
          smoothStreak = 0;
          const retryAfter = parseInt(segRes.headers.get('retry-after') || '', 10);
          const backoffMs =
            Number.isFinite(retryAfter) && retryAfter > 0
              ? Math.min(12000, retryAfter * 1000)
              : 1400 + Math.floor(Math.random() * 400);
          globalCooldownUntil = Math.max(globalCooldownUntil, Date.now() + backoffMs);
        }
        void segRes.body?.cancel();
        throw new Error(`HLS segment failed (HTTP ${segRes.status})`);
      }
      const segCt = (segRes.headers.get('content-type') || '').toLowerCase();
      if (segCt.includes('text/html') || segCt.includes('application/json')) {
        void segRes.body?.cancel();
        throw new Error('HLS segment returned an HTML/JSON error page');
      }
      const buf = await segRes.arrayBuffer();
      if (buf.byteLength === 0) {
        throw new Error('HLS segment returned empty media data');
      }
      if (isHtmlOrJsonErrorBuffer(buf)) {
        throw new Error('HLS segment returned an invalid error payload');
      }
      if (task.unitId.startsWith('key-') && buf.byteLength !== 16) {
        throw new Error(`HLS decryption key invalid length (${buf.byteLength} bytes)`);
      }

      await encryptAndStoreUnit(item.id, task.unitId, buf);
      completedCount += 1;
      totalBytesDownloaded += buf.byteLength;
      smoothStreak += 1;
      if (smoothStreak >= 8 && targetConcurrency < maxConcurrency) {
        targetConcurrency += 1;
        smoothStreak = 0;
      }

      const avgBytes = completedCount > 0 ? totalBytesDownloaded / completedCount : 0;
      const estimatedTotal = Math.round(avgBytes * totalUnits);

      const now = Date.now();
      if (now - lastSaveAt > 450 || completedCount === totalUnits) {
        lastSaveAt = now;
        item = {
          ...item,
          completedUnits: completedCount,
          totalUnits,
          bytesDownloaded: totalBytesDownloaded,
          totalBytes: estimatedTotal,
          progress: Math.min(99, Math.round((completedCount / totalUnits) * 100)),
        };
        await this.saveItem(item);
      }
    };

    const worker = async (workerId: number) => {
      while (cursor < pendingTasks.length) {
        if (signal.aborted) {
          throw new DOMException('Aborted', 'AbortError');
        }
        if (fatalAbortError) return;
        if (workerId >= targetConcurrency) {
          await sleepAbortable(250, signal);
          if (cursor >= pendingTasks.length) break;
          continue;
        }
        const idx = cursor;
        cursor += 1;
        const task = pendingTasks[idx];
        try {
          await downloadOneTask(task);
        } catch (err) {
          if (signal.aborted || (err instanceof DOMException && err.name === 'AbortError')) {
            throw err;
          }
          const msg = err instanceof Error ? err.message : '';
          if (task.unitId.startsWith('key-') && /HTTP 401|HTTP 403|HTTP 404|invalid length/.test(msg)) {
            fatalAbortError = err instanceof Error ? err : new Error(msg);
            return;
          }
          failedTasks.push(task);
          if (!firstSegError && err instanceof Error) {
            firstSegError = err;
          }
        }
      }
    };

    await Promise.all(
      Array.from({ length: Math.min(maxConcurrency, pendingTasks.length) }, (_, wid) => worker(wid))
    );

    if (fatalAbortError) {
      throw fatalAbortError;
    }

    // Gentle second pass for transiently failed segments (excluding already-exhausted 401/403/410)
    if (failedTasks.length > 0 && failedTasks.length < totalUnits) {
      await sleepAbortable(850, signal);
      for (const task of failedTasks) {
        if (signal.aborted) throw new DOMException('Aborted', 'AbortError');
        await downloadOneTask(task);
      }
    } else if (failedTasks.length > 0) {
      throw firstSegError || new Error(`All ${failedTasks.length} HLS segments failed.`);
    }

    return {
      ...item,
      completedUnits: totalUnits,
      totalUnits,
      bytesDownloaded: totalBytesDownloaded,
      totalBytes: totalBytesDownloaded,
    };
  }

  /**
   * Decrypts an encrypted MP4 vault entry inside app memory ONLY and yields a temporary Blob URL.
   * Uses batched parallel WebCrypto decryption for fast movie startup.
   * Caller MUST revoke the Blob URL immediately upon closing playback.
   */
  async decryptMp4BlobUrl(downloadId: string): Promise<string> {
    const item = await this.getDownloadById(downloadId);
    if (!item || item.status !== 'completed') {
      throw new Error('Encrypted offline media is incomplete or unavailable.');
    }
    const buffers = new Array<ArrayBuffer>(item.completedUnits);
    const batchSize = 6;
    for (let start = 0; start < item.completedUnits; start += batchSize) {
      const end = Math.min(item.completedUnits, start + batchSize);
      await Promise.all(
        Array.from({ length: end - start }, async (_, offset) => {
          const idx = start + offset;
          buffers[idx] = await decryptStoredUnit(downloadId, `chunk-${idx}`);
        })
      );
    }
    const blob = new Blob(buffers, { type: item.mimeType || 'video/mp4' });
    return URL.createObjectURL(blob);
  }

  async decryptHlsManifestText(downloadId: string): Promise<string> {
    const buf = await decryptStoredUnit(downloadId, 'manifest');
    return new TextDecoder().decode(buf);
  }

  async decryptHlsUnit(downloadId: string, unitId: string): Promise<ArrayBuffer> {
    return decryptStoredUnit(downloadId, unitId);
  }

  async decryptOfflineSubtitles(
    downloadId: string
  ): Promise<Array<{ id: string; label: string; language: string; blobUrl: string }>> {
    const item = await this.getDownloadById(downloadId);
    if (!item?.subtitles?.length) return [];
    const out: Array<{ id: string; label: string; language: string; blobUrl: string }> = [];
    for (let i = 0; i < item.subtitles.length; i += 1) {
      const meta = item.subtitles[i];
      try {
        const plain = await decryptStoredUnit(downloadId, `sub-${i}`);
        const blob = new Blob([plain], { type: 'text/vtt' });
        out.push({
          id: meta.id,
          label: meta.label,
          language: meta.language,
          blobUrl: URL.createObjectURL(blob),
        });
      } catch {
        // Ignore missing/corrupted subtitle chunk
      }
    }
    return out;
  }
}

export const offlineDownloadService = new OfflineDownloadService();
