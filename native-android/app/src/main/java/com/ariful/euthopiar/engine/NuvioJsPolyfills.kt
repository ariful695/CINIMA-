package com.ariful.euthopiar.engine

/**
 * Node/Browser compatibility polyfills (fetch, axios, cheerio, crypto/CryptoJS, Buffer, URL, AbortSignal,
 * util, events, timers) injected once per QuickJS scraper runtime.
 */
internal val NUVIO_JS_POLYFILL_BOOTSTRAP: String = """
            var global = globalThis;
            var process = { env: {} };
            var console = {
                log: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                info: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                warn: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                error: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                debug: function() {}
            };
            function btoa(str) { return __native_b64_encode(String(str == null ? '' : str)); }
            function atob(str) { return __native_b64_decode(String(str == null ? '' : str)); }

            var __nextTimerId = 1;
            var __activeTimers = {};
            function setTimeout(fn, ms) {
                if (typeof fn !== 'function') return 0;
                var extraArgs = Array.prototype.slice.call(arguments, 2);
                var id = __nextTimerId++;
                var delayMs = Number(ms);
                if (!isFinite(delayMs) || delayMs < 0) delayMs = 0;
                delayMs = Math.min(Math.round(delayMs), 10000);
                __activeTimers[id] = true;
                __native_sleep(String(id), String(delayMs)).then(function(ok) {
                    if (__activeTimers[id] && ok === '1') {
                        delete __activeTimers[id];
                        try { fn.apply(null, extraArgs); } catch(e) {}
                    } else {
                        delete __activeTimers[id];
                    }
                }, function() {
                    delete __activeTimers[id];
                });
                return id;
            }
            function clearTimeout(id) {
                if (id != null && __activeTimers[id]) {
                    delete __activeTimers[id];
                    try { __native_cancel_sleep(String(id)); } catch(e) {}
                }
            }

            function __toU8(src) {
                if (!src) return new Uint8Array(0);
                if (src instanceof Uint8Array) return src;
                if (src instanceof ArrayBuffer) return new Uint8Array(src);
                if (ArrayBuffer.isView(src)) return new Uint8Array(src.buffer, src.byteOffset, src.byteLength);
                return new Uint8Array(0);
            }
            function __u8ToB64(u8) {
                var arr = __toU8(u8);
                var bin = '';
                for (var i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
                return btoa(bin);
            }
            function __b64ToU8(b64) {
                var bin = atob(b64 || '');
                var out = new Uint8Array(bin.length);
                for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i) & 0xff;
                return out;
            }

            class TextEncoder {
                constructor() { this.encoding = 'utf-8'; }
                encode(str) {
                    var s = String(str == null ? '' : str);
                    var bytes = [];
                    for (var i = 0; i < s.length; i++) {
                        var code = s.charCodeAt(i);
                        if (code < 0x80) {
                            bytes.push(code);
                        } else if (code < 0x800) {
                            bytes.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
                        } else if (code >= 0xd800 && code <= 0xdbff && i + 1 < s.length) {
                            var next = s.charCodeAt(++i);
                            var cp = 0x10000 + (((code & 0x3ff) << 10) | (next & 0x3ff));
                            bytes.push(
                                0xf0 | (cp >> 18),
                                0x80 | ((cp >> 12) & 0x3f),
                                0x80 | ((cp >> 6) & 0x3f),
                                0x80 | (cp & 0x3f)
                            );
                        } else {
                            bytes.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
                        }
                    }
                    return new Uint8Array(bytes);
                }
            }

            class TextDecoder {
                constructor(label) { this.encoding = String(label || 'utf-8').toLowerCase(); }
                decode(input) {
                    var bytes = __toU8(input);
                    var out = '';
                    var i = 0;
                    while (i < bytes.length) {
                        var b0 = bytes[i++];
                        if (b0 < 0x80) {
                            out += String.fromCharCode(b0);
                        } else if ((b0 & 0xe0) === 0xc0 && i < bytes.length) {
                            var b1 = bytes[i++];
                            out += String.fromCharCode(((b0 & 0x1f) << 6) | (b1 & 0x3f));
                        } else if ((b0 & 0xf0) === 0xe0 && i + 1 < bytes.length) {
                            var c1 = bytes[i++], c2 = bytes[i++];
                            out += String.fromCharCode(((b0 & 0x0f) << 12) | ((c1 & 0x3f) << 6) | (c2 & 0x3f));
                        } else if ((b0 & 0xf8) === 0xf0 && i + 2 < bytes.length) {
                            var d1 = bytes[i++], d2 = bytes[i++], d3 = bytes[i++];
                            var cp = ((b0 & 0x07) << 18) | ((d1 & 0x3f) << 12) | ((d2 & 0x3f) << 6) | (d3 & 0x3f);
                            cp -= 0x10000;
                            out += String.fromCharCode(0xd800 + (cp >> 10), 0xdc00 + (cp & 0x3ff));
                        } else {
                            out += '\ufffd';
                        }
                    }
                    return out;
                }
            }

            var crypto = {
                getRandomValues: function(typedArray) {
                    var u8 = __toU8(typedArray);
                    var rnd = __b64ToU8(__native_crypto_random_bytes(String(u8.length)));
                    for (var i = 0; i < u8.length; i++) u8[i] = rnd[i] || 0;
                    return typedArray;
                },
                subtle: {
                    digest: async function(algorithm, data) {
                        var algoName = typeof algorithm === 'string' ? algorithm : (algorithm && algorithm.name) || 'SHA-256';
                        var resB64 = __native_crypto_digest(String(algoName), __u8ToB64(data));
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) throw new Error(resB64 || 'digest failed');
                        var out = __b64ToU8(resB64);
                        return out.buffer;
                    },
                    importKey: async function(format, keyData, algorithm, extractable, keyUsages) {
                        var fmt = String(format || '').toLowerCase();
                        if (fmt !== 'raw') throw new Error('Unsupported key format: ' + format);
                        var algoObj = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
                        return {
                            type: 'secret',
                            extractable: !!extractable,
                            algorithm: algoObj,
                            usages: keyUsages || [],
                            __keyB64: __u8ToB64(keyData)
                        };
                    },
                    decrypt: async function(algorithm, key, data) {
                        var algoObj = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
                        var name = String(algoObj.name || '').toUpperCase();
                        if (name !== 'AES-GCM') throw new Error('Unsupported cipher: ' + name);
                        var ivB64 = __u8ToB64(algoObj.iv);
                        var ctB64 = __u8ToB64(data);
                        var tagLen = algoObj.tagLength ? String(algoObj.tagLength) : '128';
                        var aadB64 = algoObj.additionalData ? __u8ToB64(algoObj.additionalData) : '';
                        var resB64 = __native_crypto_aes_gcm_decrypt(key && key.__keyB64 ? key.__keyB64 : '', ivB64, ctB64, tagLen, aadB64);
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) throw new Error(resB64 || 'AES-GCM decrypt failed');
                        var out = __b64ToU8(resB64);
                        return out.buffer;
                    }
                }
            };
            globalThis.crypto = crypto;
            globalThis.TextEncoder = TextEncoder;
            globalThis.TextDecoder = TextDecoder;

            class URLSearchParams {
                constructor(init) {
                    this._map = [];
                    if (!init) return;
                    if (typeof init === 'string') {
                        var s = init.charAt(0) === '?' ? init.slice(1) : init;
                        if (s) s.split('&').forEach((p) => {
                            var eq = p.indexOf('=');
                            var k = eq >= 0 ? p.slice(0, eq) : p;
                            var v = eq >= 0 ? p.slice(eq + 1) : '';
                            this._map.push([decodeURIComponent(k.replace(/\+/g, ' ')), decodeURIComponent(v.replace(/\+/g, ' '))]);
                        });
                    } else if (typeof init === 'object') {
                        Object.keys(init).forEach((k) => this._map.push([k, String(init[k])]));
                    }
                }
                get(k) { var f = this._map.find((e) => e[0] === k); return f ? f[1] : null; }
                getAll(k) { return this._map.filter((e) => e[0] === k).map((e) => e[1]); }
                has(k) { return this._map.some((e) => e[0] === k); }
                set(k, v) { this.delete(k); this._map.push([String(k), String(v)]); }
                append(k, v) { this._map.push([String(k), String(v)]); }
                delete(k) { this._map = this._map.filter((e) => e[0] !== k); }
                toString() { return this._map.map((e) => encodeURIComponent(e[0]) + '=' + encodeURIComponent(e[1])).join('&'); }
                forEach(cb) { this._map.forEach((e) => cb(e[1], e[0], this)); }
                keys() { return this._map.map((e) => e[0])[Symbol.iterator](); }
                values() { return this._map.map((e) => e[1])[Symbol.iterator](); }
                entries() { return this._map.map((e) => [e[0], e[1]])[Symbol.iterator](); }
                [Symbol.iterator]() { return this.entries(); }
                sort() { this._map.sort((a, b) => a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0)); }
            }

            class URL {
                constructor(u, base) {
                    var s = String(u || '');
                    if (base && !/^https?:\/\//i.test(s)) {
                        var b = String(base);
                        var mBase = b.match(/^(https?:)(\/\/[^\/?#]+)/i);
                        if (s.startsWith('//')) s = (mBase ? mBase[1] : 'https:') + s;
                        else if (s.startsWith('/')) s = (mBase ? (mBase[1] + mBase[2]) : '') + s;
                        else s = b.replace(/\/[^\/]*$/, '/') + s;
                    }
                    var m = s.match(/^(https?:)\/\/([^\/?#]+)([^?#]*)(\?[^#]*)?(#.*)?$/i);
                    this.href = s;
                    this.protocol = m ? m[1] : '';
                    this.host = m ? m[2] : '';
                    this.hostname = this.host.split(':')[0];
                    this.origin = m ? (m[1] + '//' + m[2]) : '';
                    this.pathname = m ? (m[3] || '/') : '/';
                    this.search = m && m[4] ? m[4] : '';
                    this.hash = m && m[5] ? m[5] : '';
                    this.searchParams = new URLSearchParams(this.search);
                }
                toString() {
                    var q = this.searchParams.toString();
                    return this.origin + this.pathname + (q ? '?' + q : '') + this.hash;
                }
            }

            function __wrapBuffer(u8) {
                var arr = __toU8(u8);
                arr.toString = function(outEnc) {
                    var e = String(outEnc || 'utf8').toLowerCase();
                    if (e === 'base64') return __u8ToB64(arr);
                    if (e === 'base64url') return __u8ToB64(arr).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
                    if (e === 'hex') {
                        var h = '';
                        for (var i = 0; i < arr.length; i++) h += ('0' + arr[i].toString(16)).slice(-2);
                        return h;
                    }
                    if (e === 'latin1' || e === 'binary' || e === 'ascii') {
                        var bin = '';
                        for (var j = 0; j < arr.length; j++) bin += String.fromCharCode(arr[j]);
                        return bin;
                    }
                    return new TextDecoder().decode(arr);
                };
                return arr;
            }
            var Buffer = {
                isBuffer: function(v) { return v instanceof Uint8Array; },
                alloc: function(size, fill) {
                    var u = new Uint8Array(Math.max(0, Number(size) || 0));
                    if (typeof fill === 'number') u.fill(fill & 0xff);
                    return __wrapBuffer(u);
                },
                concat: function(list, totalLength) {
                    var parts = (list || []).map(__toU8);
                    var len = typeof totalLength === 'number' ? totalLength : parts.reduce(function(a, p) { return a + p.length; }, 0);
                    var out = new Uint8Array(len), off = 0;
                    for (var i = 0; i < parts.length && off < len; i++) {
                        var chunk = parts[i].subarray(0, len - off);
                        out.set(chunk, off);
                        off += chunk.length;
                    }
                    return __wrapBuffer(out);
                },
                from: function(input, enc) {
                    if (input == null) return __wrapBuffer(new Uint8Array(0));
                    if (typeof input === 'string') {
                        var e = String(enc || 'utf8').toLowerCase();
                        if (e === 'base64' || e === 'base64url') return __wrapBuffer(__b64ToU8(input));
                        if (e === 'hex') {
                            var clean = input.replace(/[^0-9a-f]/gi, '');
                            var u = new Uint8Array(clean.length >> 1);
                            for (var i = 0; i < u.length; i++) u[i] = parseInt(clean.substr(i * 2, 2), 16) || 0;
                            return __wrapBuffer(u);
                        }
                        if (e === 'latin1' || e === 'binary' || e === 'ascii') {
                            var b = new Uint8Array(input.length);
                            for (var j = 0; j < input.length; j++) b[j] = input.charCodeAt(j) & 0xff;
                            return __wrapBuffer(b);
                        }
                        return __wrapBuffer(new TextEncoder().encode(input));
                    }
                    if (Array.isArray(input)) return __wrapBuffer(new Uint8Array(input));
                    return __wrapBuffer(__toU8(input));
                }
            };
            globalThis.Buffer = Buffer;

            class Headers {
                constructor(init) {
                    this._map = {};
                    if (!init) return;
                    if (init instanceof Headers || typeof init.forEach === 'function') {
                        init.forEach((v, k) => this.set(k, v));
                    } else if (Array.isArray(init)) {
                        init.forEach((p) => { if (Array.isArray(p) && p.length >= 2) this.set(p[0], p[1]); });
                    } else if (typeof init === 'object') {
                        Object.keys(init).forEach((k) => this.set(k, init[k]));
                    }
                }
                append(k, v) { var lk = String(k || '').toLowerCase(); this._map[lk] = this._map[lk] ? (this._map[lk] + ', ' + String(v)) : String(v); }
                set(k, v) { this._map[String(k || '').toLowerCase()] = String(v); }
                get(k) { var lk = String(k || '').toLowerCase(); return Object.prototype.hasOwnProperty.call(this._map, lk) ? this._map[lk] : null; }
                has(k) { return Object.prototype.hasOwnProperty.call(this._map, String(k || '').toLowerCase()); }
                delete(k) { delete this._map[String(k || '').toLowerCase()]; }
                forEach(cb) { Object.keys(this._map).forEach((k) => cb(this._map[k], k, this)); }
                keys() { return Object.keys(this._map)[Symbol.iterator](); }
                values() { return Object.keys(this._map).map((k) => this._map[k])[Symbol.iterator](); }
                entries() { return Object.keys(this._map).map((k) => [k, this._map[k]])[Symbol.iterator](); }
            }
            globalThis.Headers = Headers;

            class AbortController {
                constructor() {
                    var self = this;
                    this.signal = {
                        aborted: false,
                        reason: undefined,
                        onabort: null,
                        addEventListener: function() {},
                        removeEventListener: function() {}
                    };
                }
                abort(reason) {
                    if (this.signal.aborted) return;
                    this.signal.aborted = true;
                    this.signal.reason = reason || new Error('Aborted');
                    if (typeof this.signal.onabort === 'function') {
                        try { this.signal.onabort({ type: 'abort' }); } catch(e) {}
                    }
                }
            }
            globalThis.AbortController = AbortController;
            var AbortSignal = {
                timeout: function(ms) {
                    var c = new AbortController();
                    setTimeout(function() { try { c.abort(new Error('TimeoutError')); } catch(e) {} }, Number(ms) || 5000);
                    return c.signal;
                },
                abort: function(reason) {
                    var c = new AbortController();
                    c.abort(reason);
                    return c.signal;
                }
            };
            globalThis.AbortSignal = AbortSignal;

            async function fetch(url, opts) {
                var cleanOpts = {};
                if (opts && typeof opts === 'object') {
                    if (opts.signal && opts.signal.aborted) {
                        throw new Error('The operation was aborted.');
                    }
                    Object.keys(opts).forEach(function(k) {
                        if (k === 'signal') return;
                        if (k === 'headers' && opts.headers) {
                            if (typeof opts.headers.forEach === 'function') {
                                var ho = {};
                                opts.headers.forEach(function(v, hk) { ho[hk] = v; });
                                cleanOpts.headers = ho;
                            } else {
                                cleanOpts.headers = opts.headers;
                            }
                        } else {
                            cleanOpts[k] = opts[k];
                        }
                    });
                }
                var raw = await __native_fetch(String(url || ''), opts ? JSON.stringify(cleanOpts) : '{}');
                var parsed = JSON.parse(raw || '{}');
                var hdrs = parsed.headers || {};
                var bodyStr = String(parsed.body || '');
                function makeRes() {
                    var resObj = {
                        ok: !!parsed.ok,
                        status: parsed.status || 0,
                        statusText: parsed.statusText || '',
                        url: parsed.url || String(url || ''),
                        headers: {
                            get: function(k) { return hdrs[String(k || '').toLowerCase()] || null; },
                            has: function(k) { return Object.prototype.hasOwnProperty.call(hdrs, String(k || '').toLowerCase()); },
                            forEach: function(cb) { Object.keys(hdrs).forEach(function(k) { cb(hdrs[k], k); }); }
                        },
                        body: {
                            cancel: function() { return Promise.resolve(); },
                            getReader: function() {
                                return {
                                    read: async function() { return { done: true, value: undefined }; },
                                    cancel: async function() {}
                                };
                            }
                        },
                        text: async function() { return bodyStr; },
                        json: async function() { return JSON.parse(bodyStr); },
                        arrayBuffer: async function() { return new TextEncoder().encode(bodyStr).buffer; },
                        clone: function() { return makeRes(); }
                    };
                    return resObj;
                }
                return makeRes();
            }

            function __wrapCheerio(ids, isDoc) {
                var navMany = function(op, sel) {
                    var out = [];
                    for (var i = 0; i < ids.length; i++) {
                        var sub = JSON.parse(__native_html_nav(String(ids[i]), op, String(sel || '')) || '[]');
                        out = out.concat(sub);
                    }
                    return __wrapCheerio(out, false);
                };
                var obj = {
                    length: ids.length,
                    find: function(sel) {
                        var out = [];
                        for (var i = 0; i < ids.length; i++) {
                            var sub = JSON.parse(__native_html_select(String(ids[i]), String(sel), isDoc ? '1' : '0') || '[]');
                            out = out.concat(sub);
                        }
                        return __wrapCheerio(out, false);
                    },
                    text: function() { return __native_html_text(JSON.stringify(ids)); },
                    html: function() { return ids.length ? __native_html_html(String(ids[0])) : ''; },
                    attr: function(name) { return ids.length ? (__native_html_attr(String(ids[0]), String(name)) || undefined) : undefined; },
                    data: function(name) { return obj.attr('data-' + String(name || '')); },
                    hasClass: function(cls) { return ids.length ? (__native_html_has_class(String(ids[0]), String(cls)) === '1') : false; },
                    first: function() { return __wrapCheerio(ids.length ? [ids[0]] : [], false); },
                    last: function() { return __wrapCheerio(ids.length ? [ids[ids.length - 1]] : [], false); },
                    eq: function(idx) { var j = idx < 0 ? ids.length + idx : idx; return __wrapCheerio(j >= 0 && j < ids.length ? [ids[j]] : [], false); },
                    get: function(idx) { return arguments.length ? (idx < 0 ? ids[ids.length + idx] : ids[idx]) : ids.slice(); },
                    slice: function(start, end) { return __wrapCheerio(ids.slice(start, end), false); },
                    parent: function() { return __wrapCheerio(ids.length ? JSON.parse(__native_html_parent(String(ids[0])) || '[]') : [], false); },
                    children: function(sel) {
                        var ch = __wrapCheerio(ids.length ? JSON.parse(__native_html_children(String(ids[0])) || '[]') : [], false);
                        return sel ? ch.filter(sel) : ch;
                    },
                    next: function(sel) { return navMany('next', sel); },
                    prev: function(sel) { return navMany('prev', sel); },
                    nextAll: function(sel) { return navMany('nextAll', sel); },
                    siblings: function(sel) { return navMany('siblings', sel); },
                    closest: function(sel) { return navMany('closest', sel); },
                    not: function(sel) { return navMany('not', sel); },
                    is: function(sel) { return navMany('is', sel).length > 0; },
                    filter: function(selOrFn) {
                        if (typeof selOrFn === 'function') {
                            var keep = [];
                            for (var i = 0; i < ids.length; i++) {
                                if (selOrFn.call(ids[i], i, ids[i])) keep.push(ids[i]);
                            }
                            return __wrapCheerio(keep, false);
                        }
                        return navMany('filter', selOrFn);
                    },
                    each: function(cb) {
                        for (var i = 0; i < ids.length; i++) {
                            if (cb.call(ids[i], i, ids[i]) === false) break;
                        }
                        return obj;
                    },
                    map: function(cb) {
                        var res = [];
                        for (var i = 0; i < ids.length; i++) res.push(cb.call(ids[i], i, ids[i]));
                        return { get: function() { return res; }, toArray: function() { return res; } };
                    },
                    toArray: function() { return ids.slice(); }
                };
                return obj;
            }

            var __cheerio = {
                load: function(html) {
                    var docId = Number(__native_html_parse(String(html || '')));
                    var dollar = function(sel) {
                        if (typeof sel === 'number') return __wrapCheerio([sel], false);
                        if (sel && typeof sel === 'object' && typeof sel.find === 'function') return sel;
                        var ids = JSON.parse(__native_html_select(String(docId), String(sel || ''), '1') || '[]');
                        return __wrapCheerio(ids, false);
                    };
                    dollar.html = function() { return String(html || ''); };
                    dollar.root = function() { return __wrapCheerio([docId], true); };
                    return dollar;
                }
            };

            function __wa(u8) {
                var arr = u8 instanceof Uint8Array ? u8 : new Uint8Array(0);
                return {
                    __isWordArray: true,
                    __u8: arr,
                    sigBytes: arr.length,
                    words: (function() {
                        var w = [];
                        for (var i = 0; i < arr.length; i += 4) {
                            w.push(((arr[i] || 0) << 24) | ((arr[i + 1] || 0) << 16) | ((arr[i + 2] || 0) << 8) | (arr[i + 3] || 0));
                        }
                        return w;
                    })(),
                    toString: function(enc) {
                        if (enc && typeof enc.stringify === 'function') return enc.stringify(this);
                        return CryptoJS.enc.Hex.stringify(this);
                    }
                };
            }
            function __toWordBytes(v, fallbackEnc) {
                if (!v) return new Uint8Array(0);
                if (v.__u8) return v.__u8;
                if (v.ciphertext && v.ciphertext.__u8) return v.ciphertext.__u8;
                if (Array.isArray(v.words)) {
                    var sb = typeof v.sigBytes === 'number' ? v.sigBytes : v.words.length * 4;
                    var out = new Uint8Array(sb);
                    for (var i = 0; i < sb; i++) out[i] = (v.words[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
                    return out;
                }
                if (typeof v === 'string') {
                    if (fallbackEnc === 'base64') return __b64ToU8(v);
                    return new TextEncoder().encode(v);
                }
                return new Uint8Array(0);
            }
            var CryptoJS = {
                lib: {
                    WordArray: {
                        create: function(wordsOrU8, sigBytes) {
                            if (wordsOrU8 instanceof Uint8Array || ArrayBuffer.isView(wordsOrU8)) {
                                var view = __toU8(wordsOrU8);
                                return __wa(typeof sigBytes === 'number' ? view.slice(0, sigBytes) : view);
                            }
                            if (Array.isArray(wordsOrU8)) {
                                var sb = typeof sigBytes === 'number' ? sigBytes : wordsOrU8.length * 4;
                                var u = new Uint8Array(sb);
                                for (var i = 0; i < sb; i++) u[i] = (wordsOrU8[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
                                return __wa(u);
                            }
                            return __wa(new Uint8Array(0));
                        },
                        random: function(nBytes) {
                            return __wa(__b64ToU8(__native_crypto_random_bytes(String(nBytes || 16))));
                        }
                    }
                },
                enc: {
                    Utf8: {
                        parse: function(s) { return __wa(new TextEncoder().encode(String(s == null ? '' : s))); },
                        stringify: function(wa) { return new TextDecoder().decode(__toWordBytes(wa, 'utf8')); }
                    },
                    Latin1: {
                        parse: function(s) {
                            var str = String(s == null ? '' : s), u = new Uint8Array(str.length);
                            for (var i = 0; i < str.length; i++) u[i] = str.charCodeAt(i) & 0xff;
                            return __wa(u);
                        },
                        stringify: function(wa) {
                            var u = __toWordBytes(wa, 'utf8'), o = '';
                            for (var i = 0; i < u.length; i++) o += String.fromCharCode(u[i]);
                            return o;
                        }
                    },
                    Base64: {
                        parse: function(s) { return __wa(__b64ToU8(String(s || ''))); },
                        stringify: function(wa) { return __u8ToB64(__toWordBytes(wa, 'base64')); }
                    },
                    Base64url: {
                        parse: function(s) { return __wa(__b64ToU8(String(s || ''))); },
                        stringify: function(wa) { return __u8ToB64(__toWordBytes(wa, 'base64')).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); }
                    },
                    Hex: {
                        parse: function(hex) {
                            var h = String(hex || '').replace(/[^0-9a-f]/gi, '');
                            var u = new Uint8Array(h.length >> 1);
                            for (var i = 0; i < u.length; i++) u[i] = parseInt(h.substr(i * 2, 2), 16) || 0;
                            return __wa(u);
                        },
                        stringify: function(wa) {
                            var u = __toWordBytes(wa, 'utf8'), hex = '';
                            for (var i = 0; i < u.length; i++) hex += ('0' + u[i].toString(16)).slice(-2);
                            return hex;
                        }
                    }
                },
                mode: { CBC: { __name: 'CBC' }, ECB: { __name: 'ECB' } },
                pad: { Pkcs7: { __name: 'PKCS7' }, NoPadding: { __name: 'NOPADDING' } },
                MD5: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('MD5', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                SHA1: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('SHA-1', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                SHA256: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('SHA-256', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                SHA512: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('SHA-512', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                HmacMD5: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('MD5', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                HmacSHA1: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('SHA1', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                HmacSHA256: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('SHA256', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                HmacSHA512: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('SHA512', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                AES: {
                    encrypt: function(message, key, cfg) {
                        var m = (cfg && cfg.mode && cfg.mode.__name) || 'CBC';
                        var p = (cfg && cfg.padding && cfg.padding.__name) || 'PKCS7';
                        var isPass = typeof key === 'string';
                        var ptB64 = __u8ToB64(__toWordBytes(message, 'utf8'));
                        var keyB64 = isPass ? '' : __u8ToB64(__toWordBytes(key, 'utf8'));
                        var ivB64 = cfg && cfg.iv ? __u8ToB64(__toWordBytes(cfg.iv, 'utf8')) : '';
                        var resB64 = __native_cryptojs_aes('enc', m, p, keyB64, ivB64, ptB64, isPass ? key : '', isPass ? '1' : '0');
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) throw new Error(resB64 || 'AES encrypt failed');
                        var ctWa = __wa(__b64ToU8(resB64));
                        return {
                            ciphertext: ctWa,
                            toString: function(fmt) { return fmt && fmt.stringify ? fmt.stringify(ctWa) : resB64; }
                        };
                    },
                    decrypt: function(cipherParams, key, cfg) {
                        var m = (cfg && cfg.mode && cfg.mode.__name) || 'CBC';
                        var p = (cfg && cfg.padding && cfg.padding.__name) || 'PKCS7';
                        var isPass = typeof key === 'string';
                        var ctB64 = typeof cipherParams === 'string'
                            ? cipherParams
                            : __u8ToB64(__toWordBytes(cipherParams && (cipherParams.ciphertext || cipherParams), 'base64'));
                        var keyB64 = isPass ? '' : __u8ToB64(__toWordBytes(key, 'utf8'));
                        var ivB64 = cfg && cfg.iv ? __u8ToB64(__toWordBytes(cfg.iv, 'utf8')) : '';
                        var resB64 = __native_cryptojs_aes('dec', m, p, keyB64, ivB64, ctB64, isPass ? key : '', isPass ? '1' : '0');
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) return __wa(new Uint8Array(0));
                        return __wa(__b64ToU8(resB64));
                    }
                }
            };
            globalThis.CryptoJS = CryptoJS;

            var __crypto = {
                webcrypto: crypto,
                subtle: crypto.subtle,
                getRandomValues: crypto.getRandomValues,
                randomBytes: function(n) {
                    return __wrapBuffer(__b64ToU8(__native_crypto_random_bytes(String(n || 16))));
                },
                createHash: function(algo) {
                    var parts = [];
                    return {
                        update: function(chunk, enc) {
                            if (chunk != null) parts.push(typeof chunk === 'string' ? (enc ? Buffer.from(chunk, enc).toString('latin1') : chunk) : __wrapBuffer(chunk).toString('latin1'));
                            return this;
                        },
                        digest: function(outEnc) {
                            var hex = __native_hash(String(algo || 'sha256'), parts.join(''));
                            if (outEnc === 'hex') return hex;
                            var buf = Buffer.from(hex, 'hex');
                            return outEnc ? buf.toString(outEnc) : buf;
                        }
                    };
                },
                createHmac: function(algo, key) {
                    var keyBytes = typeof key === 'string' ? new TextEncoder().encode(key) : __toU8(key);
                    var chunks = [];
                    return {
                        update: function(chunk, enc) {
                            if (chunk != null) chunks.push(typeof chunk === 'string' ? Buffer.from(chunk, enc || 'utf8') : __toU8(chunk));
                            return this;
                        },
                        digest: function(outEnc) {
                            var msg = Buffer.concat(chunks);
                            var resB64 = __native_crypto_hmac(String(algo || 'sha256'), __u8ToB64(keyBytes), __u8ToB64(msg));
                            var buf = Buffer.from(resB64, 'base64');
                            return outEnc ? buf.toString(outEnc) : buf;
                        }
                    };
                }
            };
            var __querystring = {
                parse: function(s) {
                    var out = {};
                    new URLSearchParams(String(s || '')).forEach(function(v, k) {
                        out[k] = Object.prototype.hasOwnProperty.call(out, k) ? [].concat(out[k], v) : v;
                    });
                    return out;
                },
                stringify: function(obj) { return new URLSearchParams(obj || {}).toString(); },
                escape: function(s) { return encodeURIComponent(String(s == null ? '' : s)); },
                unescape: function(s) { return decodeURIComponent(String(s == null ? '' : s).replace(/\+/g, ' ')); }
            };

            function __makeAxios(defaultCfg) {
                var defs = defaultCfg || {};
                async function req(cfgOrUrl, maybeCfg) {
                    var rawCfg = typeof cfgOrUrl === 'string'
                        ? Object.assign({}, maybeCfg || {}, { url: cfgOrUrl })
                        : (cfgOrUrl || {});
                    var cfg = Object.assign({}, defs, rawCfg);
                    cfg.headers = Object.assign({}, defs.headers || {}, rawCfg.headers || {});
                    var base = String(cfg.baseURL || '');
                    var u = String(cfg.url || '');
                    if (base && u && !/^https?:\/\//i.test(u)) {
                        u = base.replace(/\/+$/, '') + '/' + u.replace(/^\/+/, '');
                    } else if (base && !u) {
                        u = base;
                    }
                    if (cfg.params && typeof cfg.params === 'object') {
                        var qs = new URLSearchParams(cfg.params).toString();
                        if (qs) u += (u.indexOf('?') >= 0 ? '&' : '?') + qs;
                    }
                    var method = String(cfg.method || 'GET').toUpperCase();
                    var hdrs = Object.assign({}, cfg.headers || {});
                    var body = cfg.data;
                    if (body != null && typeof body === 'object' && !(body instanceof URLSearchParams) && typeof body !== 'string') {
                        if (!hdrs['Content-Type'] && !hdrs['content-type']) hdrs['Content-Type'] = 'application/json';
                        body = JSON.stringify(body);
                    }
                    var sig = cfg.signal;
                    if (!sig && cfg.timeout > 0) sig = AbortSignal.timeout(cfg.timeout);
                    var fOpts = { method: method, headers: hdrs };
                    if (sig) fOpts.signal = sig;
                    if (method !== 'GET' && method !== 'HEAD' && body !== undefined) fOpts.body = body;
                    var res = await fetch(u, fOpts);
                    var text = await res.text();
                    var data = text;
                    if (cfg.responseType !== 'text') {
                        try { data = JSON.parse(text); } catch (e) { data = text; }
                    }
                    var outHeaders = {};
                    if (res.headers && typeof res.headers.forEach === 'function') {
                        res.headers.forEach(function(v, k) { outHeaders[k] = v; });
                    }
                    if (!res.ok) {
                        var err = new Error('Request failed with status code ' + res.status);
                        err.response = { status: res.status, statusText: res.statusText, headers: outHeaders, data: data };
                        throw err;
                    }
                    return { status: res.status, statusText: res.statusText, headers: outHeaders, data: data, config: cfg };
                }
                req.get = function(u, c) { return req(u, Object.assign({}, c || {}, { method: 'GET' })); };
                req.delete = function(u, c) { return req(u, Object.assign({}, c || {}, { method: 'DELETE' })); };
                req.head = function(u, c) { return req(u, Object.assign({}, c || {}, { method: 'HEAD' })); };
                req.post = function(u, d, c) { return req(u, Object.assign({}, c || {}, { method: 'POST', data: d })); };
                req.put = function(u, d, c) { return req(u, Object.assign({}, c || {}, { method: 'PUT', data: d })); };
                req.patch = function(u, d, c) { return req(u, Object.assign({}, c || {}, { method: 'PATCH', data: d })); };
                req.request = function(c) { return req(c); };
                req.create = function(defaults) {
                    var d = defaults || {};
                    var merged = Object.assign({}, defs, d);
                    merged.headers = Object.assign({}, defs.headers || {}, d.headers || {});
                    return __makeAxios(merged);
                };
                req.default = req;
                return req;
            }
            var __axios = __makeAxios();
            var __util = {
                promisify: function(fn) {
                    return function() {
                        var args = Array.prototype.slice.call(arguments);
                        return new Promise(function(resolve, reject) {
                            args.push(function(err, res) { if (err) reject(err); else resolve(res); });
                            try { fn.apply(null, args); } catch (e) { reject(e); }
                        });
                    };
                },
                format: function() { return Array.prototype.slice.call(arguments).join(' '); },
                TextEncoder: TextEncoder,
                TextDecoder: TextDecoder
            };
            var __events = {
                EventEmitter: function() {
                    this._ev = {};
                    this.on = function(k, fn) { (this._ev[k] = this._ev[k] || []).push(fn); return this; };
                    this.once = this.on;
                    this.off = function() { return this; };
                    this.emit = function(k) {
                        var args = Array.prototype.slice.call(arguments, 1);
                        (this._ev[k] || []).forEach(function(fn) { try { fn.apply(null, args); } catch(e) {} });
                    };
                }
            };

            function require(mod) {
                var m = String(mod || '').toLowerCase().replace(/^node:/, '');
                if (m === 'cheerio' || m === 'cheerio-without-node-native') return __cheerio;
                if (m === 'crypto-js' || m.endsWith('/crypto-js')) return CryptoJS;
                if (m === 'axios') return __axios;
                if (m === 'crypto') return __crypto;
                if (m === 'buffer') return { Buffer: Buffer };
                if (m === 'url') return { URL: URL, URLSearchParams: URLSearchParams };
                if (m === 'querystring' || m === 'qs') return __querystring;
                if (m === 'node-fetch' || m === 'undici') return { default: fetch, fetch: fetch, Headers: Headers };
                if (m === 'util') return __util;
                if (m === 'events') return __events;
                if (m === 'timers') return { setTimeout: setTimeout, clearTimeout: clearTimeout };
                return {};
            }
        """.trimIndent()
