/**
 * Copyright 2018 Google Inc. All Rights Reserved.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *     http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// If the loader is already loaded, just stop.
if (!self.define) {
  let registry = {};

  // Used for `eval` and `importScripts` where we can't get script URL by other means.
  // In both cases, it's safe to use a global var because those functions are synchronous.
  let nextDefineUri;

  const singleRequire = (uri, parentUri) => {
    uri = new URL(uri + ".js", parentUri).href;
    return registry[uri] || (
      
        new Promise(resolve => {
          if ("document" in self) {
            const script = document.createElement("script");
            script.src = uri;
            script.onload = resolve;
            document.head.appendChild(script);
          } else {
            nextDefineUri = uri;
            importScripts(uri);
            resolve();
          }
        })
      
      .then(() => {
        let promise = registry[uri];
        if (!promise) {
          throw new Error(`Module ${uri} didn’t register its module`);
        }
        return promise;
      })
    );
  };

  self.define = (depsNames, factory) => {
    const uri = nextDefineUri || ("document" in self ? document.currentScript.src : "") || location.href;
    if (registry[uri]) {
      // Module is already loading or loaded.
      return;
    }
    let exports = {};
    const require = depUri => singleRequire(depUri, uri);
    const specialDeps = {
      module: { uri },
      exports,
      require
    };
    registry[uri] = Promise.all(depsNames.map(
      depName => specialDeps[depName] || require(depName)
    )).then(deps => {
      factory(...deps);
      return exports;
    });
  };
}
define(['./workbox-afac4cd2'], (function (workbox) { 'use strict';

  self.skipWaiting();
  workbox.clientsClaim();
  /**
   * The precacheAndRoute() method efficiently caches and responds to
   * requests for URLs in the manifest.
   * See https://goo.gl/S9QRab
   */
  workbox.precacheAndRoute([{
    "url": "pwa-maskable-512x512.png",
    "revision": "9b1f3449bcfa2b6912f88845f8b74ef6"
  }, {
    "url": "pwa-512x512.png",
    "revision": "d389e6d6856f44086125e842be5f2352"
  }, {
    "url": "pwa-192x192.png",
    "revision": "9ea2fb471c790b4f87d6a1d0dd279e2d"
  }, {
    "url": "index.html",
    "revision": "99db59db3a43bd5d3623b29b5d572f4f"
  }, {
    "url": "icon.svg",
    "revision": "c094a726a5108beabe1ee219411d45b5"
  }, {
    "url": "apple-touch-icon.png",
    "revision": "63add91df48fb538dbf2e734d567c95b"
  }, {
    "url": "assets/workbox-window.prod.es5-Bd17z0YL.js",
    "revision": null
  }, {
    "url": "assets/web-jA3uLWfN.js",
    "revision": null
  }, {
    "url": "assets/index-CaMv1TiY.js",
    "revision": null
  }, {
    "url": "assets/index-Be29GINS.css",
    "revision": null
  }, {
    "url": "assets/aistudio/Playlist_a3c5ed7e.png",
    "revision": null
  }, {
    "url": "assets/aistudio/Player_Lyrics_View_e65c7635.png",
    "revision": null
  }, {
    "url": "assets/aistudio/Player_2_43b69339.png",
    "revision": null
  }, {
    "url": "assets/aistudio/Home_1145185d.png",
    "revision": null
  }, {
    "url": "apple-touch-icon.png",
    "revision": "63add91df48fb538dbf2e734d567c95b"
  }, {
    "url": "icon.svg",
    "revision": "c094a726a5108beabe1ee219411d45b5"
  }, {
    "url": "pwa-192x192.png",
    "revision": "9ea2fb471c790b4f87d6a1d0dd279e2d"
  }, {
    "url": "pwa-512x512.png",
    "revision": "d389e6d6856f44086125e842be5f2352"
  }, {
    "url": "pwa-maskable-512x512.png",
    "revision": "9b1f3449bcfa2b6912f88845f8b74ef6"
  }, {
    "url": "manifest.webmanifest",
    "revision": "4ecfdf57a20a62ec32266440fc2c570d"
  }], {});
  workbox.cleanupOutdatedCaches();
  workbox.registerRoute(new workbox.NavigationRoute(workbox.createHandlerBoundToURL("index.html"), {
    denylist: [/^\/api\//]
  }));
  workbox.registerRoute(/^https:\/\/fonts\.googleapis\.com\/.*/i, new workbox.CacheFirst({
    "cacheName": "google-fonts-cache",
    plugins: [new workbox.ExpirationPlugin({
      maxEntries: 10,
      maxAgeSeconds: 31536000
    }), new workbox.CacheableResponsePlugin({
      statuses: [0, 200]
    })]
  }), 'GET');
  workbox.registerRoute(/^https:\/\/fonts\.gstatic\.com\/.*/i, new workbox.CacheFirst({
    "cacheName": "gstatic-fonts-cache",
    plugins: [new workbox.ExpirationPlugin({
      maxEntries: 10,
      maxAgeSeconds: 31536000
    }), new workbox.CacheableResponsePlugin({
      statuses: [0, 200]
    })]
  }), 'GET');
  workbox.registerRoute(/^https:\/\/image\.tmdb\.org\/.*/i, new workbox.CacheFirst({
    "cacheName": "tmdb-images-cache",
    plugins: [new workbox.ExpirationPlugin({
      maxEntries: 150,
      maxAgeSeconds: 604800
    }), new workbox.CacheableResponsePlugin({
      statuses: [0, 200]
    })]
  }), 'GET');

}));
