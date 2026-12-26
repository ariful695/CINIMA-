export interface NuvioDirectoryPlugin {
  id: string;
  name: string;
  description: string;
  types: string[];
  languages: string[];
  icon?: string;
}

export interface NuvioDirectoryRepo {
  id: string;
  name: string;
  author: string;
  description: string;
  tags: string[];
  types: string[];
  languages: string[];
  manifestUrl: string;
  plugins: NuvioDirectoryPlugin[];
}

export interface StremioNetDirectoryAddon {
  id: string;
  slug: string;
  name: string;
  manifestUrl: string;
  description: string;
  logo?: string;
  category: 'Streams' | 'Hindi & Regional' | 'Anime' | 'Live TV & Sports' | 'Music' | 'Subtitles' | 'Catalogs';
}

export const NUVIO_PLUGIN_REPOS: NuvioDirectoryRepo[] = [
  {
    "id": "nuvio-cb-providers",
    "name": "CB-Providers",
    "author": "SA7ANI",
    "description": "Verified Hindi & multi-audio OTT scrapers (NetMirror, Castle, MovieBox, DesiFlix, VegaMovies, MoviesDrive).",
    "tags": [
      "Hindi",
      "Multi language"
    ],
    "types": [
      "movie",
      "tv"
    ],
    "languages": [
      "hi",
      "en"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json",
    "plugins": [
      {
        "id": "cb-moviesdrive",
        "name": "MoviesDrive",
        "description": "Direct Hindi & Dual-Audio high speed streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-4khdhub",
        "name": "4KHDHub",
        "description": "Direct 4K and 1080p Hindi mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-hdhub4u",
        "name": "HDHub4u",
        "description": "Hindi dubbed & Bollywood movies in 1080p/4K.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-vegamovies",
        "name": "VegaMovies",
        "description": "Hindi & Dual-Audio direct cloud streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-castle",
        "name": "Castle",
        "description": "Hindi dubbed & English direct MP4/HLS streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-desiflix",
        "name": "DesiFlix",
        "description": "Dedicated Hindi & Bollywood movie and series scraper.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-moviebox",
        "name": "MovieBox",
        "description": "Hindi, Dual-Audio & HD direct mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-moviesmod",
        "name": "MoviesMod",
        "description": "Hindi movies and web series with multiple quality options.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-playimdb",
        "name": "PlayIMDb",
        "description": "Hindi & Indian regional streaming mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-netmirror",
        "name": "NetMirror",
        "description": "Fast Hindi & Multi-Audio OTT HLS streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-multimovies",
        "name": "MultiMovies",
        "description": "Hindi, Dual-Audio & South Indian Hindi dubbed streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-toonstream",
        "name": "ToonStream",
        "description": "Hindi cartoons, anime & animated series.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-puretoons",
        "name": "PureToons",
        "description": "Hindi dubbed classic & modern animated shows.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-animeworld",
        "name": "AnimeWorld",
        "description": "Hindi dubbed anime and animated features.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "ja"
        ]
      },
      {
        "id": "cb-animesalt",
        "name": "AnimeSalt",
        "description": "Hindi dub and sub anime streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "ja"
        ]
      },
      {
        "id": "cb-cinecity",
        "name": "CineCity",
        "description": "Latest Bollywood movies and regional content.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-movieblast",
        "name": "MovieBlast",
        "description": "Bollywood & Dual-Audio high speed releases.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-allmovieland",
        "name": "AllMovieLand",
        "description": "Hindi & Hollywood dubbed full HD streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-streamflix",
        "name": "StreamFlix",
        "description": "Direct Hindi streaming endpoints.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-hindmoviez",
        "name": "HindMoviez",
        "description": "Hindi dubbed films and series.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-topcartoons",
        "name": "TopCartoons",
        "description": "Hindi dubbed cartoon episodes and movies.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-uhdmovies",
        "name": "UHDMovies",
        "description": "Ultra HD Hindi & multi-audio streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-fibwatch",
        "name": "FibWatch",
        "description": "Hindi & Indian regional cinema mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-hdghartv",
        "name": "HDGharTV",
        "description": "Hindi television serials and movie streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-gramcinema",
        "name": "GramCinema",
        "description": "Hindi & desi movie releases.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "cb-ctgmovies",
        "name": "CTGMovies",
        "description": "Hindi dubbed Hollywood & Bollywood cinema.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "cb-peachify",
        "name": "Peachify",
        "description": "Fast multi-quality Hindi streaming mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      }
    ]
  },
  {
    "id": "nuvio-hindi-d3adlyrocket",
    "name": "Hindi-Nuvio",
    "author": "D3adlyRocket",
    "description": "Dedicated Hindi, Bollywood & Dual-Audio Nuvio plugin repository.",
    "tags": [
      "Hindi",
      "Dual Audio"
    ],
    "types": [
      "movie",
      "tv"
    ],
    "languages": [
      "hi",
      "en"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/D3adlyRocket/Hindi-Nuvio/refs/heads/main/manifest.json",
    "plugins": [
      {
        "id": "hindi-nuvio-4khdhub",
        "name": "4KHDHub",
        "description": "Direct high-bitrate Hindi & Dual-Audio mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-allmovieland",
        "name": "AllMovieLand",
        "description": "Hindi & Multi-language Bollywood and Hollywood dubbed streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-cinemacity",
        "name": "CinemaCity",
        "description": "Fast Hindi web series and latest movie mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-cinestream",
        "name": "CineStream",
        "description": "Direct Hindi & Bollywood stream index.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "hindi-nuvio-flixindia",
        "name": "FlixIndia",
        "description": "Indian OTT & Bollywood high speed streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ]
      },
      {
        "id": "hindi-nuvio-hindmoviez",
        "name": "HindMoviez",
        "description": "Direct Hindi movies and dual-audio collections.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-hdmovie2",
        "name": "HDMovie2",
        "description": "High resolution Hindi movies & web series.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-moviebox",
        "name": "MovieBox",
        "description": "Hindi, Dual-Audio & HD direct mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-movieblast",
        "name": "MovieBlast",
        "description": "High-bitrate Bollywood & Hindi dubbed releases.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-moviesdrive",
        "name": "MoviesDrive",
        "description": "Ultra fast Google Drive & Cloud Hindi links.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-movies4u",
        "name": "Movies4U",
        "description": "Hindi & multi-audio movies and series.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-netmirror",
        "name": "NetMirror",
        "description": "Fast Hindi & Multi-Audio OTT HLS streams.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-streamflix",
        "name": "StreamFlix",
        "description": "Direct Hindi API streams with high reliability.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      },
      {
        "id": "hindi-nuvio-vegamovies",
        "name": "VegaMovies",
        "description": "Top Hindi & Dual-Audio direct cloud mirrors.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ]
      }
    ]
  },
  {
    "id": "nuvio-michat88-3",
    "name": "Michat88",
    "author": "michat88",
    "description": "Multi language manifest for various sources.",
    "tags": [
      "Hindi",
      "Multi language"
    ],
    "types": [
      "movie",
      "tv"
    ],
    "languages": [
      "hi",
      "en"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/michat88/nuvio-providers/refs/heads/main/manifest.json",
    "plugins": [
      {
        "id": "michat88-1-4khdhub",
        "name": "4khdhub",
        "description": "Auto-generated description for 4khdhub",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-2-animekai",
        "name": "Animekai",
        "description": "Auto-generated description for Animekai",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-3-castle",
        "name": "Castle",
        "description": "Auto-generated description for Castle",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-4-cinevibe",
        "name": "Cinevibe",
        "description": "Auto-generated description for Cinevibe",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-5-dahmermovies",
        "name": "Dahmermovies",
        "description": "Auto-generated description for Dahmermovies",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-6-dvdplay",
        "name": "Dvdplay",
        "description": "Auto-generated description for Dvdplay",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-7-hdhub4u",
        "name": "Hdhub4u",
        "description": "Auto-generated description for Hdhub4u",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-8-hdrezka",
        "name": "Hdrezka",
        "description": "Auto-generated description for Hdrezka",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-11-mapple",
        "name": "Mapple",
        "description": "Auto-generated description for Mapple",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-12-moviebox",
        "name": "Moviebox",
        "description": "Auto-generated description for Moviebox",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-13-moviesmod",
        "name": "Moviesmod",
        "description": "Auto-generated description for Moviesmod",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-14-myflixerextractor",
        "name": "Myflixer-extractor",
        "description": "Auto-generated description for Myflixer-extractor",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-15-netmirror",
        "name": "Netmirror",
        "description": "Auto-generated description for Netmirror",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-16-showbox",
        "name": "Showbox",
        "description": "Auto-generated description for Showbox",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-17-streamflix",
        "name": "Streamflix",
        "description": "Auto-generated description for Streamflix",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-18-uhdmovies",
        "name": "Uhdmovies",
        "description": "Auto-generated description for Uhdmovies",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-19-videasy",
        "name": "Videasy",
        "description": "Auto-generated description for Videasy",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-20-vidlink",
        "name": "Vidlink",
        "description": "Auto-generated description for Vidlink",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-21-vidnestanime",
        "name": "Vidnest-anime",
        "description": "Auto-generated description for Vidnest-anime",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-22-vidnest",
        "name": "Vidnest",
        "description": "Auto-generated description for Vidnest",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-23-vidrock",
        "name": "Vidrock",
        "description": "Auto-generated description for Vidrock",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-24-vidsrc",
        "name": "Vidsrc",
        "description": "Auto-generated description for Vidsrc",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-25-vixsrc",
        "name": "Vixsrc",
        "description": "Auto-generated description for Vixsrc",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-26-watch32",
        "name": "Watch32",
        "description": "Auto-generated description for Watch32",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-27-xprime",
        "name": "Xprime",
        "description": "Auto-generated description for Xprime",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-28-yflix",
        "name": "Yflix",
        "description": "Auto-generated description for Yflix",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      },
      {
        "id": "michat88-29-adimoviebox",
        "name": "Adimoviebox",
        "description": "Auto-generated description for Adimoviebox",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": ""
      }
    ]
  },
  {
    "id": "nuvio-phisher98-2",
    "name": "Phisher",
    "author": "phisher98",
    "description": "Multi language provider by Phisher.",
    "tags": [
      "Hindi",
      "Multi language"
    ],
    "types": [
      "movie",
      "tv"
    ],
    "languages": [
      "hi",
      "en"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/phisher98/nuvio-providers/refs/heads/main/manifest.json",
    "plugins": [
      {
        "id": "phisher98-0-moviesdrive",
        "name": "MoviesDrive",
        "description": "MoviesDrive streaming with multiple quality options and versions",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.imgur.com/9bGkGMi.png"
      },
      {
        "id": "phisher98-1-hianime",
        "name": "HiAnime",
        "description": "HiAnime Anime Streaming",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://raw.githubusercontent.com/phisher98/TVVVV/refs/heads/main/Icons/hianime.png"
      },
      {
        "id": "phisher98-2-xdmovies",
        "name": "XDMovies",
        "description": "XDMovies Multi-Lang Movies/TVSeries Streaming",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi"
        ],
        "icon": "https://xdmovies.site/assets/logo1.png"
      },
      {
        "id": "phisher98-3-hdhub4u",
        "name": "HDHub4u",
        "description": "Hindi dubbed & Dual-Audio direct links",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=hdhub4u.me.uk&sz=128"
      },
      {
        "id": "phisher98-4-castle",
        "name": "Castle",
        "description": "Hindi, English & Multi-Audio direct OTT mirrors",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ],
        "icon": "https://static.hbayy.com/simple-blog-13/prod/_nuxt/big-logo.DESZ4mBj.png"
      },
      {
        "id": "phisher98-5-vidnest-anime",
        "name": "VidnestAnime",
        "description": "Hindi & Japanese/English anime streaming",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en",
          "ja"
        ],
        "icon": "https://vidnest.fun/favicon.ico"
      },
      {
        "id": "phisher98-6-streamflix",
        "name": "StreamFlix",
        "description": "Hindi & Multi-Audio direct HD streams",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=streamflix.app&sz=128"
      },
      {
        "id": "phisher98-7-moviebox",
        "name": "MovieBox",
        "description": "Hindi & Dual-Audio movies and series",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=moviebox.ph&sz=128"
      }
    ]
  },
  {
    "id": "nuvio-d3adlyrocket-1",
    "name": "NuvioPlugin All-in-One",
    "author": "NuvioPlugin",
    "description": "Multi language premium provider.",
    "tags": [
      "Multi language"
    ],
    "types": [
      "movie",
      "tv"
    ],
    "languages": [
      "en",
      "hi"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json",
    "plugins": [
      {
        "id": "d3adlyrocket-0-hianime",
        "name": "HiAnime",
        "description": "HiAnime - Anime and Asian content streaming",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://raw.githubusercontent.com/phisher98/TVVVV/refs/heads/main/Icons/hianime.png"
      },
      {
        "id": "d3adlyrocket-1-4khdhub",
        "name": "4KHDHub",
        "description": "4KHDHub direct links",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/DZpW6Xfb/4khdhub.png"
      },
      {
        "id": "d3adlyrocket-2-allwish",
        "name": "AllWish",
        "description": "All-Wish TV episodes via All-Wish servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "ja"
        ],
        "icon": "https://i.postimg.cc/WpFW45WQ/allwish.png"
      },
      {
        "id": "d3adlyrocket-3-animekai",
        "name": "AnimeKai",
        "description": "AnimeKai TV episodes via AnimeKai servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/MKJd7fy7/animekai.png"
      },
      {
        "id": "d3adlyrocket-4-animepahe",
        "name": "AnimePahe",
        "description": "Watch anime online free in HD with fast streaming servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "ja"
        ],
        "icon": "https://i.postimg.cc/c4ZBGNNs/animepahe.png"
      },
      {
        "id": "d3adlyrocket-5-animesalt",
        "name": "AnimeSalt",
        "description": "AnimeSalt India",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en",
          "ja"
        ],
        "icon": "https://i.postimg.cc/1X24MYhg/animesalt.png"
      },
      {
        "id": "d3adlyrocket-6-animeworld",
        "name": "AnimeWorld",
        "description": "Watch AnimeWorld India",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en",
          "ja"
        ],
        "icon": "https://i.postimg.cc/wxD6rVKX/animeworld.png"
      },
      {
        "id": "d3adlyrocket-8-allmovieland",
        "name": "AllMovieLand",
        "description": "AllMovieLand streaming provider with multi-language support",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/hhWqkVQs/allmovieland.png"
      },
      {
        "id": "d3adlyrocket-10-castle",
        "name": "Castle",
        "description": "Multi Lang provider",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/0NvGzFyK/castle.png"
      },
      {
        "id": "d3adlyrocket-11-cinemacity",
        "name": "CinemaCity",
        "description": "Multi Language Provider",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/XYjKhS3b/cinemacity.png"
      },
      {
        "id": "d3adlyrocket-12-cinestream",
        "name": "CineStream",
        "description": "Multi Language Provider",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/0NhjWWqT/cinestream.png"
      },
      {
        "id": "d3adlyrocket-13-dahmermovies",
        "name": "Dahmermovies",
        "description": "Auto-generated description for Dahmermovies",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/hGt3dV6Z/dhamermovies.png"
      },
      {
        "id": "d3adlyrocket-15-dooflix",
        "name": "DooFlix",
        "description": "Fast streaming provider with direct TMDB integration",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/59H1DmRk/dooflix.png"
      },
      {
        "id": "d3adlyrocket-17-flixindia",
        "name": "FlixIndia",
        "description": "Streaming provider for FlixIndia",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/4xSPpSbb/onepieceskull.png"
      },
      {
        "id": "d3adlyrocket-18-hdhub4u",
        "name": "HDHub4u",
        "description": "Direct links from HDHub4u with high-speed download",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/mryRTf0R/hdhub4u.png"
      },
      {
        "id": "d3adlyrocket-19-hindmoviez",
        "name": "HindMoviez",
        "description": "HindMoviez - Hindi & English Movies and Series",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/5t55Csm4/hindmoviez.png"
      },
      {
        "id": "d3adlyrocket-20-hdmovie2",
        "name": "HDMovie2",
        "description": "Bollywood & Hindi Dubbed Movies",
        "types": [
          "movie"
        ],
        "languages": [
          "hi",
          "en"
        ],
        "icon": "https://i.postimg.cc/bJnfnzHS/hdmovie2.png"
      },
      {
        "id": "d3adlyrocket-23-moviebox",
        "name": "MovieBox",
        "description": "MovieBox - Hindi, Tamil, Telugu & English Movies/Series",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/TPwkfqHh/moviebox.png"
      },
      {
        "id": "d3adlyrocket-24-movieblast",
        "name": "MovieBlast",
        "description": "MovieBlast - Hindi, Tamil, Telugu & English Movies/Series",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/qqkLSyhN/movieblast.png"
      },
      {
        "id": "d3adlyrocket-25-moviesdrive",
        "name": "MoviesDrive",
        "description": "Movies and TV shows with multiple streaming servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/bwDbhq9q/moviesdrive.png"
      },
      {
        "id": "d3adlyrocket-26-moviesmod",
        "name": "MoviesMod",
        "description": "Movie and TV show streams with multiple quality options",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/YqWDJtWW/moviesmod.png"
      },
      {
        "id": "d3adlyrocket-27-movies4u",
        "name": "Movies4u",
        "description": "Auto-generated description for Movies4u",
        "types": [
          "movie"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/J0QG1QhQ/movies4u.jpg"
      },
      {
        "id": "d3adlyrocket-30-netmirror",
        "name": "Netmirror",
        "description": "Streaming links from Netmirror (Netflix, Prime, Disney etc)",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/L64M3bYV/netmirror.png"
      },
      {
        "id": "d3adlyrocket-32-rgshows",
        "name": "RGShows",
        "description": "Discover and stream your favorite Movies, TV Shows & Anime",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/kXNS9837/rgshows.png"
      },
      {
        "id": "d3adlyrocket-33-showbox",
        "name": "ShowBox",
        "description": "ShowBox streaming with multiple quality versions",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/8c5XGzsx/showbox.png"
      },
      {
        "id": "d3adlyrocket-34-streamflix",
        "name": "Streamflix",
        "description": "Direct links via StreamFlix in Hindi",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/4yVjQjpH/streamflix.png"
      },
      {
        "id": "d3adlyrocket-35-streamflixen",
        "name": "Streamflix-En",
        "description": "Direct links via StreamFlix in English",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/4yVjQjpH/streamflix.png"
      },
      {
        "id": "d3adlyrocket-36-uhdmovies",
        "name": "UHDMovies",
        "description": "UHD Movies streaming with multiple resolution",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/KzDBBdbK/uhdmovies.png"
      },
      {
        "id": "d3adlyrocket-37-vidlink",
        "name": "Vidlink",
        "description": "Vidlink streaming with encrypted TMDB ID",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/wMHSw2Vb/vidlink.png"
      },
      {
        "id": "d3adlyrocket-38-videasy",
        "name": "Videasy",
        "description": "Videasy streaming with encrypted TMDB ID",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/7LHYMtVV/videasy.png"
      },
      {
        "id": "d3adlyrocket-39-vixsrc",
        "name": "Vixsrc",
        "description": "Auto-generated description for Vixsrc",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://i.postimg.cc/tJP8zc5K/vixsrc.png"
      },
      {
        "id": "d3adlyrocket-43-xdmovies",
        "name": "XDMovies",
        "description": "Premium streaming with multiple quality options and servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/4xSPpSbb/onepieceskull.png"
      },
      {
        "id": "d3adlyrocket-44-twoembed",
        "name": "TwoEmbed",
        "description": "Alternative streaming provider with multiple sources",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://i.postimg.cc/4xSPpSbb/onepieceskull.png"
      }
    ]
  },
  {
    "id": "nuvio-yoruix-0",
    "name": "Yoru (Tapframe Mirror)",
    "author": "yoruix",
    "description": "Hindi, Dual-Audio & Anime multi-language provider for Nuvio (HDHub4u, MoviesDrive, Castle, AllMovieLand, VidnestAnime, HiAnime).",
    "tags": [
      "Hindi",
      "Multi language",
      "Anime"
    ],
    "types": [
      "movie",
      "tv"
    ],
    "languages": [
      "hi",
      "en"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
    "plugins": [
      {
        "id": "yoruix-0-4khdhub",
        "name": "4KHDHub",
        "description": "4KHDHub direct links",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=4khdhub.fans&sz=128"
      },
      {
        "id": "yoruix-1-animekai",
        "name": "AnimeKai",
        "description": "AnimeKai TV episodes via AnimeKai servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://animekai.to/assets/uploads/37585a39fe8c8d8fafaa2c7bfbf5374ecac859ea6a0288a6da2c61f5.png"
      },
      {
        "id": "yoruix-2-animepahe",
        "name": "AnimePahe",
        "description": "AnimePahe (Sub/Dub)",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=animepahe.ru&sz=128"
      },
      {
        "id": "yoruix-3-uhdmovies",
        "name": "UHDMovies",
        "description": "UHD Movies streaming with multiple resolution",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=uhdmovies.ink&sz=128"
      },
      {
        "id": "yoruix-4-moviesmod",
        "name": "MoviesMod",
        "description": "Movie and TV show streams from MoviesMod with multiple quality options",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=moviesmod.day&sz=128"
      },
      {
        "id": "yoruix-5-dahmermovies",
        "name": "DahmerMovies",
        "description": "Dahmer Movies streaming service. Use if needed.",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://image.similarpng.com/file/similarpng/very-thumbnail/2021/05/Letter-D-logo-design-template-with-geometric-shape-style-on-transparent-background-PNG.png"
      },
      {
        "id": "yoruix-6-netmirror",
        "name": "NetMirror",
        "description": "Streaming links from netmirror. (No iOS support)",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://net22.cc/favicon.ico"
      },
      {
        "id": "yoruix-7-streamflix",
        "name": "StreamFlix",
        "description": "Direct links via StreamFlix API",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hin"
        ],
        "icon": "https://streamflix.app/assets/images/logo-text-148x72.png"
      },
      {
        "id": "yoruix-8-moviebox",
        "name": "MovieBox",
        "description": "MovieBox streaming with multiple language support",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hin"
        ],
        "icon": "https://moviebox.ph/favicon.ico"
      },
      {
        "id": "yoruix-9-vixsrc",
        "name": "Vixsrc",
        "description": "Vixsrc M3U8 streaming with auto quality",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://vixsrc.to/favicon.ico"
      },
      {
        "id": "yoruix-10-dvdplay",
        "name": "DVDPlay",
        "description": "DVDPlay direct download links",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hin"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=dvdplay.com&sz=128"
      },
      {
        "id": "yoruix-11-yflix",
        "name": "YFlix",
        "description": "YFlix streaming",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://yflix.to/assets/uploads/2f505f3de3c99889c1a72557f3e3714fc0c457b0.png"
      },
      {
        "id": "yoruix-12-videasy",
        "name": "VIDEASY",
        "description": "VideoEasy streaming with multiple servers",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://www.videasy.net/logo.png"
      },
      {
        "id": "yoruix-14-vidlink",
        "name": "Vidlink",
        "description": "Vidlink streaming with encrypted TMDB ID",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://vidlink.pro/favicon.ico"
      },
      {
        "id": "yoruix-15-vidnest",
        "name": "Vidnest",
        "description": "Vidnest streaming with encrypted AES-GCM",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://vidnest.fun/favicon.ico"
      },
      {
        "id": "yoruix-16-vidnestanime",
        "name": "VidnestAnime",
        "description": "Vidnest anime streaming with mappings",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi",
          "ja"
        ],
        "icon": "https://vidnest.fun/favicon.ico"
      },
      {
        "id": "yoruix-17-cinevibe",
        "name": "Cinevibe",
        "description": "Cinevibe (Movies)",
        "types": [
          "movie"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=cinevibe.online&sz=128"
      },
      {
        "id": "yoruix-18-cinemacity",
        "name": "CinemaCity",
        "description": "CinemaCity (Multi-Language)",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=cinema-city.pl&sz=128"
      },
      {
        "id": "yoruix-19-castle",
        "name": "Castle",
        "description": "Multi Lang provider",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://static.hbayy.com/simple-blog-13/prod/_nuxt/big-logo.DESZ4mBj.png"
      },
      {
        "id": "yoruix-20-showbox",
        "name": "ShowBox",
        "description": "ShowBox streaming with multiple quality",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en"
        ],
        "icon": "https://raw.githubusercontent.com/tapframe/nuvio-providers/main/Assets/Logo-2.png"
      },
      {
        "id": "yoruix-21-hdhub4u",
        "name": "HDHub4u",
        "description": "Direct links from HDHub4u",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hin"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=hdhub4u.me.uk&sz=128"
      },
      {
        "id": "yoruix-22-allmovieland",
        "name": "AllMovieLand",
        "description": "AllMovieLand with multi-language support",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=allmovieland.cc&sz=128"
      },
      {
        "id": "yoruix-23-dooflix",
        "name": "DooFlix",
        "description": "Fast streaming with direct TMDB integration",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "en",
          "hi"
        ],
        "icon": "https://www.google.com/s2/favicons?domain=dooflix.org&sz=128"
      },
      {
        "id": "yoruix-24-movieblast",
        "name": "MovieBlast",
        "description": "Direct links via MovieBlast API with multi-language support",
        "types": [
          "movie",
          "tv"
        ],
        "languages": [
          "hi",
          "en"
        ],
        "icon": "https://raw.githubusercontent.com/phisher98/TVVVV/refs/heads/main/Icons/movieblast.png"
      }
    ]
  },
  {
    "id": "nuvio-anime-d3adlyrocket",
    "name": "Anime-Nuvio",
    "author": "D3adlyRocket",
    "description": "Dedicated anime Nuvio repository featuring Hindi dubbed, Dual-Audio & English Sub scrapers (AllWish, AnikotoTV, AnimeKai, AnimeSalt, AnimeWorld, AnimePahe).",
    "tags": [
      "Anime",
      "Hindi",
      "English",
      "Dual Audio"
    ],
    "types": [
      "movie",
      "tv",
      "anime"
    ],
    "languages": [
      "hi",
      "en",
      "ja"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/D3adlyRocket/Anime-Nuvio/refs/heads/main/manifest.json",
    "plugins": [
      {
        "id": "allwish",
        "name": "All-Wish",
        "description": "Multi-mirror anime streaming in English Sub/Dub and Japanese.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en", "ja"],
        "icon": "https://i.postimg.cc/WpFW45WQ/allwish.png"
      },
      {
        "id": "anikototv",
        "name": "AnikotoTV",
        "description": "Fast direct HLS anime scraper with Sub & Dub options.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en", "ja"],
        "icon": "https://i.postimg.cc/JhL3HBR4/anikototv.png"
      },
      {
        "id": "animekai",
        "name": "AnimeKai",
        "description": "High-speed HD anime streams with softsub & dub support.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en"],
        "icon": "https://i.postimg.cc/MKJd7fy7/animekai.png"
      },
      {
        "id": "animesalt",
        "name": "AnimeSalt",
        "description": "Hindi dubbed, English & Dual-Audio anime episodes and movies.",
        "types": ["movie", "tv", "anime"],
        "languages": ["hi", "en", "ja"],
        "icon": "https://i.postimg.cc/1X24MYhg/animesalt.png"
      },
      {
        "id": "animeworld",
        "name": "AnimeWorld",
        "description": "Hindi dubbed & multi-audio anime series and movies.",
        "types": ["movie", "tv", "anime"],
        "languages": ["hi", "en", "ja"],
        "icon": "https://i.postimg.cc/wxD6rVKX/animeworld.png"
      },
      {
        "id": "animepahe",
        "name": "AnimePahe",
        "description": "Compact fast-loading MP4/HLS anime streams.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en", "ja"],
        "icon": "https://i.postimg.cc/c4ZBGNNs/animepahe.png"
      }
    ]
  },
  {
    "id": "nuvio-tapframe",
    "name": "Tapframe Nuvio",
    "author": "tapframe",
    "description": "Upstream Nuvio repository with HiAnime, Kurage, AniZone, AnimePahe, VidnestAnime plus Hindi & 4K movie/series scrapers.",
    "tags": [
      "Anime",
      "Hindi",
      "English"
    ],
    "types": [
      "movie",
      "tv",
      "anime"
    ],
    "languages": [
      "en",
      "hi",
      "ja"
    ],
    "manifestUrl": "https://raw.githubusercontent.com/tapframe/nuvio-providers/main/manifest.json",
    "plugins": [
      {
        "id": "hianime",
        "name": "HiAnime",
        "description": "HD anime Sub & Dub HLS streams from HiAnime.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en"],
        "icon": "https://www.google.com/s2/favicons?domain=hianime.to&sz=128"
      },
      {
        "id": "kurage",
        "name": "Kurage",
        "description": "Fast direct anime streaming scraper.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en"],
        "icon": "https://kurage.live/favicon.ico"
      },
      {
        "id": "anizone",
        "name": "AniZone",
        "description": "High-bitrate anime HLS & multi-sub mirrors.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en"],
        "icon": "https://anizone.to/favicon.ico"
      },
      {
        "id": "animepahe",
        "name": "AnimePahe",
        "description": "Fast lightweight anime mirrors.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en"],
        "icon": "https://www.google.com/s2/favicons?domain=animepahe.ru&sz=128"
      },
      {
        "id": "vidnest-anime",
        "name": "VidnestAnime",
        "description": "Hindi, English & Japanese anime streams via Vidnest.",
        "types": ["movie", "tv", "anime"],
        "languages": ["en", "hi", "ja"],
        "icon": "https://vidnest.fun/favicon.ico"
      },
      {
        "id": "hdhub4u",
        "name": "HDHub4u",
        "description": "Hindi & Dual-Audio direct links.",
        "types": ["movie", "tv"],
        "languages": ["en", "hin"]
      },
      {
        "id": "moviesdrive",
        "name": "MoviesDrive",
        "description": "Hindi & Dual-Audio multi-resolution streams.",
        "types": ["movie", "tv"],
        "languages": ["en", "hin"]
      },
      {
        "id": "castle",
        "name": "Castle",
        "description": "Hindi & English OTT direct mirrors.",
        "types": ["movie", "tv"],
        "languages": ["en", "hi"]
      }
    ]
  }
];

export const STREMIO_ADDONS_NET_DIRECTORY: StremioNetDirectoryAddon[] = [
  {
    "id": "stremionet-plaviohd",
    "slug": "plaviohd",
    "name": "PlavioHD",
    "manifestUrl": "https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json",
    "description": "Built for Plavio Media — works with Plavio and any other app that supports Stremio addons. HD movies, series and live sports over direct HTTPS, no torrents.",
    "logo": "https://hd.plavio.site/logo.svg",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-hdhub",
    "slug": "hdhub",
    "name": "HdHub",
    "manifestUrl": "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
    "description": "Watch Hindi, Dual-Audio & multi-language movies and series from HdHub.",
    "logo": "http://hdhub.thevolecitor.qzz.io/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-bollywood-p2p-featured",
    "slug": "bollywood-streams-p2p",
    "name": "Bollywood Streams (Hindi P2P)",
    "manifestUrl": "https://bollywood-streams.onrender.com/manifest.json",
    "description": "Hindi, Punjabi & South Indian dubbed movie and series P2P torrent streams.",
    "logo": "https://raw.githubusercontent.com/inzamamraj-netizen/bollywood-streams/main/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-bollywood-streams",
    "slug": "bollywood-streams",
    "name": "Bollywood Streams",
    "manifestUrl": "https://bollywood-streams.onrender.com/manifest.json",
    "description": "Browse Hindi, Punjabi & South Indian dubbed movies (popular, top rated, new, by genre) and stream them via public torrents.",
    "logo": "https://raw.githubusercontent.com/inzamamraj-netizen/bollywood-streams/main/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-bharat-binge",
    "slug": "bharat-binge",
    "name": "Bharat Binge",
    "manifestUrl": "https://bharat-binge.semi-column.workers.dev/manifest.json",
    "description": "Discover Indian content - Top 10 charts from Netflix, Prime Video, ZEE5, JioHotstar + Hindi, Tamil, Telugu & more regional catalogs",
    "logo": "https://bharat-binge.semi-column.workers.dev/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-desiflix",
    "slug": "desiflix",
    "name": "DesiFlix (Hindi Movies & Series)",
    "manifestUrl": "https://manifest.desitvhub.eu.org/manifest.json",
    "description": "Indian serials, Bollywood movies and Hindi web series over direct HTTPS MP4 up to 4K.",
    "logo": "https://manifest.desitvhub.eu.org/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-raghav-sources",
    "slug": "raghav-sources",
    "name": "Raghav Sources (Anime & Multi)",
    "manifestUrl": "https://raghav-sources.freedomgamingyt-c35.workers.dev/manifest.json",
    "description": "Direct HLS anime & series sources (Re:ANIME, AniLight, AniKoto, AniSuge, MegaPlay).",
    "logo": "https://raghav-sources.freedomgamingyt-c35.workers.dev/logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-cncverse-bridge",
    "slug": "cncverse-bridge",
    "name": "CNCVerse Bridge (Hindi & Multi)",
    "manifestUrl": "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
    "description": "Indian OTT, Hindi & multi-audio HLS streams via configured CNCVerse Bridge profile.",
    "logo": "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Bridge/refs/heads/main/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-stremthru-torz-p2p",
    "slug": "stremthru-torz-p2p",
    "name": "StremThru Torz (P2P)",
    "manifestUrl": "https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json",
    "description": "Fast crowdsourced P2P torrent streams across movies, series, and anime.",
    "logo": "https://emojiapi.dev/api/v1/sparkles/256.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-filtorrent-featured",
    "slug": "filtorrent-p2p",
    "name": "Filtorrent (Multi-Index P2P)",
    "manifestUrl": "https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json",
    "description": "High-volume multi-indexer P2P torrent stream aggregator for movies and series.",
    "logo": "https://ce8c71dcef3b-filtorrent.baby-beamup.club/logo.svg",
    "category": "Streams"
  },
  {
    "id": "stremionet-ratings-aggregator",
    "slug": "ratings-aggregator",
    "name": "🎯 Ratings Aggregator",
    "manifestUrl": "https://rating-aggregator.elfhosted.com/manifest.json",
    "description": "Tired of tab-hopping? Get all your essential movie and series ratings in one place! Aggregates scores from IMDb, TMDb, Metacritic (critic & user), Common Sense Media, and CringeMDB (parent-safe tags). Streamline your wat",
    "logo": "https://emojicdn.elk.sh/%F0%9F%8E%AF?style=google",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-ai-search",
    "slug": "ai-search",
    "name": "AI Search",
    "manifestUrl": "https://stremio.tomz.dev/aisearch/manifest.json",
    "description": "AI-powered movie and series recommendations",
    "logo": "https://stremio.tomz.dev/aisearch/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-aiometadata-elfhosted",
    "slug": "aiometadata-elfhosted",
    "name": "AIO Metadata",
    "manifestUrl": "https://aiometadata.elfhosted.com/manifest.json",
    "description": "A metadata addon for power users. AIOMetadata uses TMDB, TVDB, TVMaze, MyAnimeList, IMDB and Fanart.tv to provide accurate data for movies, series, and anime. You choose the source.",
    "logo": "https://aiometadata.elfhosted.com/logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-aio-subtitle-pro",
    "slug": "aio-subtitle-pro",
    "name": "AIO Subtitle PRO",
    "manifestUrl": "https://api.aiosubtitle.org/stremio/manifest.json",
    "description": "Subtitle addon using OpenSubtitles PRO, OpenAI for context-aware subtitle translations, Bilingual and SDH support. Visit https://aiosubtitle.org to easily download subtitles.",
    "logo": "https://api.aiosubtitle.org/assets/logo.webp",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-aiolists",
    "slug": "aiolists",
    "name": "AIOLists",
    "manifestUrl": "https://aiolists.elfhosted.com/manifest.json",
    "description": "Manage all your lists in one place.",
    "logo": "https://i.imgur.com/DigFuAQ.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-aiostreams",
    "slug": "aiostreams",
    "name": "AIOStreams",
    "manifestUrl": "https://aiostreams.elfhosted.com/stremio/manifest.json",
    "description": "AIOStreams brings your Stremio addons, debrid services and Usenet together into one list, filtered, sorted and formatted your way, and plays it in Stremio or in its own apps for every screen.",
    "logo": "https://raw.githubusercontent.com/Viren070/AIOStreams/refs/heads/main/packages/frontend/public/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-cricfy-sports",
    "slug": "cricfy-sports",
    "name": "CricFy Sports",
    "manifestUrl": "https://cricfy-stremio-addon.vercel.app/manifest.json",
    "description": "Live TV, Cricket, Sports, FanCode, SonyLIV, JioHotstar, Sky Sports & Worldwide IPTV channels via CricFy.",
    "logo": "https://cricfy-stremio-addon.vercel.app/favicon.ico",
    "category": "Live TV & Sports"
  },
  {
    "id": "stremionet-anime-catalogs",
    "slug": "anime-catalogs",
    "name": "Anime Catalogs",
    "manifestUrl": "https://1fe84bc728af-stremio-anime-catalogs.baby-beamup.club/manifest.json",
    "description": "Stremio catalogs for anime from: MyAnimeList, AniDB, AniList, Kitsu, aniSearch, LiveChart.me, Notify.Moe. Also supports filtering by dubbed and optional setting to use Rating Posters from RPDB.",
    "logo": "https://1fe84bc728af-stremio-anime-catalogs.baby-beamup.club/addon-logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-anime-kitsu",
    "slug": "anime-kitsu",
    "name": "Anime Kitsu",
    "manifestUrl": "https://anime-kitsu.strem.fun/manifest.json",
    "description": "Unofficial Kitsu.io anime catalog addon",
    "logo": "https://i.imgur.com/7N6XGoO.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-animee",
    "slug": "animee",
    "name": "Animee",
    "manifestUrl": "https://animee.stravo.site/local/manifest.json",
    "description": "Stream anime movies and tv-series from all around the world",
    "logo": "https://cdn.stravo.site/7/img/logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-animeo",
    "slug": "animeo",
    "name": "animeo",
    "manifestUrl": "https://7a625ac658ec-animeo.baby-beamup.club/manifest.json",
    "description": "Track your anime progress with anilist while using stremio.",
    "logo": "https://raw.githubusercontent.com/Jenrykster/animeo/main/logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-animestream",
    "slug": "animestream",
    "name": "AnimeStream",
    "manifestUrl": "https://animestream-addon.keypop3750.workers.dev/manifest.json",
    "description": "All your favorite Anime series and movies with filtering by genre, seasonal releases, currently airing and ratings.",
    "logo": "https://raw.githubusercontent.com/Zen0-99/animestream-addon/master/public/logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-nyaa-scraper-stremio",
    "slug": "nyaa-scraper-stremio",
    "name": "AniScraper",
    "manifestUrl": "https://c5541ffce7d3-aniscraper.baby-beamup.club/manifest.json",
    "description": "Stream anime directly from Nyaa, AnimeTosho, AniRena, or TsukiHime. Configure a debrid service for instant streaming. Visit /configure to set up.",
    "logo": "https://raw.githubusercontent.com/vanomarb/ani-scraper-stremio-addon/refs/heads/main/assets/aniscraper-logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-streamio-auto-subs",
    "slug": "streamio-auto-subs",
    "name": "Auto",
    "manifestUrl": "https://streamio.auto-subs.com/1d33f2ea06c94470074ceb8b/manifest.json",
    "description": "Stremio Subtitles Addon: AI translation of any movie or series into 30+ languages, timing untouched, no ads in subtitles. Works on Stremio, Kodi and Nuvio.",
    "logo": "https://auto-subs.com/assets/logo.png?v=2",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-bingecat-ai-search-catalog-manager",
    "slug": "bingecat-ai-search-catalog-manager",
    "name": "Bingecat AI Assistant",
    "manifestUrl": "https://bingecat.com/stremio/manifest.json",
    "description": "AI-powered movie and series catalogs from Bingecat. Log in to configure your personal addon before installation.",
    "logo": "https://bingecat.com/static/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-cartoon-network",
    "slug": "cartoon-network",
    "name": "Cartoon Network",
    "manifestUrl": "https://e1fc7808b5de-stremio-cartoon-network.baby-beamup.club/manifest.json",
    "description": "The Cartoon Network Stremio Addon lets you stream a wide range of Cartoon Network shows directly within Stremio. It’s a community-made, unofficial addon.",
    "logo": "https://raw.githubusercontent.com/johnchrisdc/stremio-cartoon-network/refs/heads/main/potato-inc.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-cncverse-bridge-streams",
    "slug": "cncverse-bridge",
    "name": "CNCVerse Bridge",
    "manifestUrl": "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
    "description": "Indian OTT, Hindi & multi-audio HLS streams via CNCVerse Bridge.",
    "logo": "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Bridge/refs/heads/main/logo.png",
    "category": "Hindi & Regional"
  },
  {
    "id": "stremionet-comet",
    "slug": "comet",
    "name": "Comet",
    "manifestUrl": "https://comet.elfhosted.com/manifest.json",
    "description": "Stremio&#x27;s fastest torrent/debrid search add-on.",
    "logo": "https://i.imgur.com/jmVoVMu.jpeg",
    "category": "Streams"
  },
  {
    "id": "stremionet-cometnet-elfhosted",
    "slug": "cometnet-elfhosted",
    "name": "CometNet",
    "manifestUrl": "https://cometnet.elfhosted.com/manifest.json",
    "description": "Stremio&#x27;s fastest torrent/debrid search add-on.",
    "logo": "https://raw.githubusercontent.com/g0ldyy/comet/refs/heads/main/comet/assets/icon.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-content-deep-dive-companion",
    "slug": "content-deep-dive-companion",
    "name": "Content Deep Dive Companion",
    "manifestUrl": "https://stremio-content-deepdive-addon-dc8f7b513289.herokuapp.com/manifest.json",
    "description": "A comprehensive companion addon that provides detailed content information, cast details, reviews, and production insights for movies and series.",
    "logo": "https://stremio-content-deepdive-addon-dc8f7b513289.herokuapp.com/DeepDiveLogo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-debrid-search",
    "slug": "debrid-search",
    "name": "Debrid Search",
    "manifestUrl": "https://68d69db7dc40-debrid-search.baby-beamup.club/manifest.json",
    "description": "Stremio Addon to search downloads and torrents in your Debrid cloud",
    "logo": "https://img.icons8.com/fluency/256/search-in-cloud.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-filtorrent",
    "slug": "filtorrent",
    "name": "Filtorrent",
    "manifestUrl": "https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json",
    "description": "Merges Torrentio + TorrentsDB, then shapes the stream list: a must-match hard filter, a preferred soft sort, and an ordered sort priority. Layered cards with resolution badge. Works for movies and series/anime. Open Conf",
    "logo": "https://ce8c71dcef3b-filtorrent.baby-beamup.club/logo.svg",
    "category": "Anime"
  },
  {
    "id": "stremionet-flix-streams",
    "slug": "flix-streams",
    "name": "Flix",
    "manifestUrl": "https://flixnest.app/flix-streams/manifest.json",
    "description": "Movies, series, anime, live TV, sports, 4K/REMUX sources, media libraries, and built-in subtitles in one Stremio addon.",
    "logo": "https://flixnest.app/flix-streams/static/icon.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-gtsubs",
    "slug": "gtsubs",
    "name": "GTSubs",
    "manifestUrl": "https://gtsubs.strem.top/manifest.json",
    "description": "Auto-translate subtitles using Google Translate",
    "logo": "https://raw.githubusercontent.com/nexusdiscord/tv-logo/master/gt.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-hianime-streams",
    "slug": "hianime-streams",
    "name": "HiAnime Streams",
    "manifestUrl": "https://streamio-hianime.onrender.com/manifest.json",
    "description": "Stream your anime from the AniWatch API",
    "logo": "https://hianime.to/favicon.ico",
    "category": "Anime"
  },
  {
    "id": "stremionet-horror",
    "slug": "horror",
    "name": "Horror",
    "manifestUrl": "https://horror.debrid.in/manifest.json",
    "description": "Every kind of scary, sorted. Build your own horror shelf from 20 subgenres (slasher, folk horror, giallo and more), seven decades from the 60s on, 20 franchises, horror on 12 streaming services and 17 special rows like T",
    "logo": "https://horror.debrid.in/static/horror-icon.svg?v=1.118.14",
    "category": "Streams"
  },
  {
    "id": "stremionet-hyper",
    "slug": "hyper",
    "name": "Hyper",
    "manifestUrl": "https://hyper.stravo.site/local/manifest.json",
    "description": "Provides fast streams for movies and tv-series",
    "logo": "https://cdn.stravo.site/5/img/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-imdb-catalogs",
    "slug": "imdb-catalogs",
    "name": "IMDB Catalogs",
    "manifestUrl": "https://1fe84bc728af-imdb-catalogs.baby-beamup.club/manifest.json",
    "description": "IMDB Movie and Series lists. Supports optional settings to use Rating Posters from RPDB.",
    "logo": "https://londonfeministfilmfestival.files.wordpress.com/2017/05/imdb-logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-imdb-ratings",
    "slug": "imdb-ratings",
    "name": "IMDb Ratings",
    "manifestUrl": "https://imdbratings.kgenovz.com/manifest.json",
    "description": "Shows IMDb ratings for movies and individual TV episodes with a completely configurable format. Works with anime.",
    "logo": "https://raw.githubusercontent.com/kgenovz/stremio-ratings-v3/main/logo.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-intell-debridsearch",
    "slug": "intell-debridsearch",
    "name": "Intelligent Debrid Search",
    "manifestUrl": "https://intell-debridsearch.nepiraw.com/manifest.json",
    "description": "A smarter Stremio add-on to search downloads and torrents in your Debrid cloud.",
    "logo": "https://img.icons8.com/fluency/256/search-in-cloud.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-jackettio",
    "slug": "jackettio",
    "name": "Jackettio",
    "manifestUrl": "https://jackettio.elfhosted.com/manifest.json",
    "description": "Stremio addon that resolve streams using Jackett and Debrid. It seamlessly integrates with private trackers.",
    "logo": "",
    "category": "Streams"
  },
  {
    "id": "stremionet-knightcrawler-elfhosted",
    "slug": "knightcrawler-elfhosted",
    "name": "KnightCrawler",
    "manifestUrl": "https://knightcrawler.elfhosted.com/manifest.json",
    "description": "KnightCrawler Community: torrent streams provided by popular trackers and DMM hashes",
    "logo": "https://elfhosted.com/images/logo.svg",
    "category": "Streams"
  },
  {
    "id": "stremionet-marvel",
    "slug": "marvel",
    "name": "Marvel",
    "manifestUrl": "https://addon-marvel.gonp.deno.net/manifest.json",
    "description": "Watch the entire Marvel catalog! MCU and X-Men (chronologically organized), Movies, Series, and Animations!",
    "logo": "https://raw.githubusercontent.com/joaogonp/addon-marvel/main/public/assets/icon.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-marvel2",
    "slug": "marvel2",
    "name": "Marvel",
    "manifestUrl": "https://h-gate.site/marvel/manifest.json",
    "description": "Marvel in one place — every Marvel film and series, from the MCU saga (Iron Man to Avengers and beyond) to the Netflix Defenders, X-Men, Spider-Man, animated classics and more. Browse Marvel Movies and Marvel Series sepa",
    "logo": "https://h-gate.site/marvel-logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-mediafusion-elfhosted",
    "slug": "mediafusion-elfhosted",
    "name": "MediaFusion",
    "manifestUrl": "https://mediafusion.elfhosted.com/manifest.json",
    "description": "MediaFusion — universal torrent & debrid streaming addon for Stremio",
    "logo": "https://raw.githubusercontent.com/mhdzumair/MediaFusion/main/resources/images/mediafusion_logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-meteor-midnightignite",
    "slug": "meteor-midnightignite",
    "name": "Meteor",
    "manifestUrl": "https://meteorfortheweebs.midnightignite.me/stremio/manifest.json",
    "description": "Conservative, franchise-aware torrent matching.",
    "logo": "https://meteorfortheweebs.midnightignite.me/logo.png?v=2118cbc8c8589771",
    "category": "Streams"
  },
  {
    "id": "stremionet-more-like-this",
    "slug": "more-like-this",
    "name": "More Like This",
    "manifestUrl": "https://bbab4a35b833-more-like-this.baby-beamup.club/manifest.json",
    "description": "Shows recommendations from various sources",
    "logo": "https://i.imgur.com/DHKJ7dT.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-mytrakt-sync-elfhosted",
    "slug": "mytrakt-sync-elfhosted",
    "name": "MyTrakt Sync",
    "manifestUrl": "https://mytrakt.elfhosted.com/manifest.json",
    "description": "Access your Trakt.tv watchlists, collections, custom lists, trending content and calendars directly in Stremio. Seamlessly browse your personal movie and TV show catalogs with genre filtering and search capabilities, Ful",
    "logo": "https://mytrakt.elfhosted.com/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-nickelodeon",
    "slug": "nickelodeon",
    "name": "Nickelodeon",
    "manifestUrl": "https://e1fc7808b5de-stremio-nickelodeon.baby-beamup.club/manifest.json",
    "description": "The Nickelodeon Stremio Addon brings your favorite Nickelodeon movies and series right to your screen.",
    "logo": "https://i.ibb.co/tPNK3nsC/potatonic.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-nuvio-streams",
    "slug": "nuvio-streams",
    "name": "Nuvio Streams",
    "manifestUrl": "https://nuviostreams.hayd.uk/manifest.json",
    "description": "Fast direct HTTP multi-language streams for movies & series without torrenting.",
    "logo": "https://styles.redditmedia.com/t5_fvvpco/styles/profileIcon_c8ye4t9j6x2g1.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-webstreamr-mbg",
    "slug": "webstreamrmbg",
    "name": "WebStreamrMBG",
    "manifestUrl": "https://87d6a6ef6b58-webstreamrmbg.baby-beamup.club/manifest.json",
    "description": "Direct HTTPS web streams for movies & TV series across multiple languages.",
    "category": "Streams"
  },
  {
    "id": "stremionet-omnicatalogs",
    "slug": "omnicatalogs",
    "name": "OmniCatalogs",
    "manifestUrl": "https://5cfe2edf73d5-omnicatalogs.baby-beamup.club/manifest.json",
    "description": "Every streaming platform&#x27;s catalog in one addon. Discover what&#x27;s popular, trending, and new on Netflix, Disney+, HBO Max, Prime Video, and many more — organized by country and language, with translated cover ar",
    "logo": "https://5cfe2edf73d5-omnicatalogs.baby-beamup.club/static/logo-256.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-one-pace-addon",
    "slug": "one-pace-addon",
    "name": "One Pace Addon",
    "manifestUrl": "https://fedew04.github.io/OnePaceStremio/manifest.json",
    "description": "OFFICIAL One Pace addon for Stremio (https://onepace.net/). Go to Discover -&gt; Series -&gt; One Pace to watch.",
    "logo": "https://i.pinimg.com/originals/4c/46/ee/4c46ee47e0710a6d928454f68fc4ee17.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-opensubtitles-pro",
    "slug": "opensubtitles-pro",
    "name": "opensubtitles PRO",
    "manifestUrl": "https://opensubtitlesv3-pro.dexter21767.com/manifest.json",
    "description": "ad-free and spam-free subtitles addon",
    "logo": "https://i.imgur.com/cGc1DXB.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-opensubtitles-v3",
    "slug": "opensubtitles-v3",
    "name": "OpenSubtitles v3",
    "manifestUrl": "https://opensubtitles-v3.strem.io/manifest.json",
    "description": "OpenSubtitles v3 Addon for Stremio",
    "logo": "http://www.strem.io/images/addons/opensubtitles-logo.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-orion",
    "slug": "orion",
    "name": "Orion",
    "manifestUrl": "https://5a0d1888fa64-orion.baby-beamup.club/manifest.json",
    "description": "Orion Stremio Addon, allows Orion-indexed torrent, usenet and hoster links to be played on Stremio. Cached links can be played with RealDebrid, AllDebrid, Debrid-Link, Premiumize or Offcloud. Torrents can be streamed wit",
    "logo": "https://orionoid.com/web/images/logo/logo256.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-peerflix",
    "slug": "peerflix",
    "name": "Peerflix",
    "manifestUrl": "https://peerflix.mov/manifest.json",
    "description": "Peerflix proporciona los mejores enlaces en español e inglés de películas y series de TV en Stremio. Para configurar proveedores de chache, RealDebrid/Premiumize/AllDebrid/DebridLink/Offcloud/Put.io/Torbox visita https:/",
    "logo": "https://peerflix.mov/static/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-penguplay",
    "slug": "penguplay",
    "name": "PenguPlay",
    "manifestUrl": "https://pengu.uk/manifest.json",
    "description": "Stream movies and series in Stremio with configurable provider and quality filters.",
    "logo": "https://pengu.uk/penguplay-icon.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-pipe",
    "slug": "pipe",
    "name": "Pipe",
    "manifestUrl": "https://pipe.boringways.workers.dev/manifest.json",
    "description": "All your streams in one pipe.",
    "logo": "https://pipe.boringways.workers.dev/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-plexio",
    "slug": "plexio",
    "name": "Plexio",
    "manifestUrl": "https://plexio.stream/manifest.json",
    "description": "Play movies and series from plex.tv.",
    "logo": "",
    "category": "Streams"
  },
  {
    "id": "stremionet-ratings",
    "slug": "ratings",
    "name": "Ratings",
    "manifestUrl": "https://72059fbbd1e5-stremio-addon-ratings.baby-beamup.club/manifest.json",
    "description": "Display Scores & Age Ratings at the top of your streams in Stremio. Now completely free for everyone — display up to 8 Scores & 3 Age Ratings, Vote Counts, Color Markers, and Overall Rating. Please configure before insta",
    "logo": "http://72059fbbd1e5-stremio-addon-ratings.baby-beamup.club/configure/img/logo.jpg",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-torrentsdb",
    "slug": "torrentsdb",
    "name": "Reddit",
    "manifestUrl": "https://torrentsdb.com/manifest.json",
    "description": "Provides torrent streams from scraped torrent providers. Currently supports YTS(+), EZTV(+), 1337x(+), TorrentCSV(+), 1lou(+), Nyaa(+), Sk-CzTorrent(+), 1TamilBlasters(+), LimeTorrent(+), 1TamilMV(+), RARGB(+), Knaben(+)",
    "logo": "https://torrentsdb.com/icon.svg",
    "category": "Streams"
  },
  {
    "id": "stremionet-rotten-tomatoes",
    "slug": "rotten-tomatoes",
    "name": "Rotten Tomatoes",
    "manifestUrl": "https://7a82163c306e-rottentomatoes.baby-beamup.club/manifest.json",
    "description": "Certified Fresh Movies to Stream at Home and Best TV Shows.",
    "logo": "https://upload.wikimedia.org/wikipedia/commons/4/45/Rotten_Tomatoes_alternative_logo.svg",
    "category": "Streams"
  },
  {
    "id": "stremionet-rpdb-catalogs",
    "slug": "rpdb-catalogs",
    "name": "RPDB Catalogs",
    "manifestUrl": "https://1fe84bc728af-rpdb.baby-beamup.club/manifest.json",
    "description": "Catalogs to accurately track new / popular / best releases, and add ratings from all popular rating websites to posters. Based on the RatingPosterDB API.",
    "logo": "https://1fe84bc728af-rpdb.baby-beamup.club/addon-logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-scyllapick",
    "slug": "scyllapick",
    "name": "ScyllaPick",
    "manifestUrl": "https://scyllapick.onrender.com/manifest.json",
    "description": "Merges and ranks streams from your other add-ons and tags them with one bingeGroup so auto-next keeps working.",
    "logo": "https://files.catbox.moe/jde10o.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-showbox",
    "slug": "showbox",
    "name": "Showbox",
    "manifestUrl": "https://showbox.codiv.dpdns.org/manifest.json",
    "description": "Watch movies & series from Showbox in 4K, 1080P, 720P, 480P. Direct HTTP streams, no torrent or debrid needed.",
    "logo": "https://showbox-addon.onrender.com/favicon.svg",
    "category": "Streams"
  },
  {
    "id": "stremionet-sootio",
    "slug": "sootio",
    "name": "Sootio",
    "manifestUrl": "https://sootio.elfhosted.com/manifest.json",
    "description": "Your ultimate debrid companion. Sootio intelligently searches your debrid services for cached torrents, using a smart, tiered scoring system to prioritize the highest quality streams first.",
    "logo": "data:image/svg+xml,%3Csvg xmlns=&#x27;http://www.w3.org/2000/svg&#x27; viewBox=&#x27;0 0 100 100&#x27;%3E%3Cdefs%3E%3ClinearGradient id=&#x27;grad&#x27; x1=&#x27;0%25&#x27; y1=&#x27;0%25&#x27; x2=&#x27;100%25&#x27; y2=&#x27;100%25&#x27;%3E%3Cstop offset=&#x27;0%25&#x27; style=&#x27;stop-color:%2364ffda;stop-opacity:1&#x27; /%3E%3Cstop offset=&#x27;100%25&#x27; style=&#x27;stop-color:%2300A7B5;stop-opacity:1&#x27; /%3E%3C/linearGradient%3E%3C/defs%3E%3Cpath fill=&#x27;url(%23grad)&#x27; d=&#x27;M50,5 C74.85,5 95,25.15 95,50 C95,74.85 74.85,95 50,95 C35,95 22.33,87.6 15,76 C25,85 40,85 50,80 C60,75 65,65 65,50 C65,35 55,25 40,25 C25,25 15,40 15,50 C15,55 16,60 18,64 C8.5,58 5,45 5,50 C5,25.15 25.15,5 50,5 Z&#x27;/%3E%3C/svg%3E",
    "category": "Streams"
  },
  {
    "id": "stremionet-star-wars-universe",
    "slug": "star-wars-universe",
    "name": "Star Wars Universe",
    "manifestUrl": "https://addon-star-wars-u9e3.onrender.com/manifest.json",
    "description": "Explore the Star Wars Universe by sagas, series, eras, and more!",
    "logo": "https://www.freeiconspng.com/uploads/logo-star-wars-png-4.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-stravo",
    "slug": "stravo",
    "name": "Stravo",
    "manifestUrl": "https://stravo.site/local/manifest.json",
    "description": "For movies and your favorite TV shows - with subtitles",
    "logo": "https://cdn.stravo.site/1/img/logo.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-stravo-ii",
    "slug": "stravo-ii",
    "name": "Stravo II",
    "manifestUrl": "https://v2.stravo.site/local/manifest.json",
    "description": "Collections and streams of movies, tv series with audio dub of your choice",
    "logo": "https://cdn.stravo.site/2/img/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-streailer-trailer-provider",
    "slug": "streailer-trailer-provider",
    "name": "Streailer",
    "manifestUrl": "https://streailer.elfhosted.com/manifest.json",
    "description": "Trailer provider with multi-language support. TMDB → YouTube fallback → TMDB en-US. Season recaps for TV series.",
    "logo": "https://i.imgur.com/F7dxBVt.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-streaming-catalogs",
    "slug": "streaming-catalogs",
    "name": "Streaming Catalogs",
    "manifestUrl": "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
    "description": "Trending movies and series on Netflix, HBO Max, Disney+, Apple TV+ and more. Configure to choose your favourite services.",
    "logo": "https://play-lh.googleusercontent.com/TBRwjS_qfJCSj1m7zZB93FnpJM5fSpMA_wUlFDLxWAb45T9RmwBvQd5cWR5viJJOhkI",
    "category": "Streams"
  },
  {
    "id": "stremionet-streaming-catalogs-plus",
    "slug": "streaming-catalogs-plus",
    "name": "Streaming Catalogs Plus",
    "manifestUrl": "https://scplus.duckdns.org/manifest.json",
    "description": "Streaming Catalog Plus organizes general movies and series by platform (Netflix, Disney+, Prime Video, HBO Max, SkyShowtime and Crunchyroll), excluding kids content and adding initial-letter subcategories, region, langua",
    "logo": "https://scplus.duckdns.org/assets/scplus-stremio-neon-nova-5111.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-streamx",
    "slug": "streamx",
    "name": "StreamX",
    "manifestUrl": "https://streamx.electron.al/manifest.json",
    "description": "UPDATE! Recreate with install name + salt and enable For you for a stable URL and personalized catalog. High-quality, filtered torrents from public indexers.",
    "logo": "https://streamx.electron.al/logo",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-stremboxd",
    "slug": "stremboxd",
    "name": "Stremboxd",
    "manifestUrl": "https://api.stremboxd.com/manifest.json",
    "description": "Letterboxd for Stremio: popular films, Top 250, watchlist, custom lists, genre & decade filters, and search. Configure at https://stremboxd.com. Everything here stays free. Supporting pays the hosting and adds automatic ",
    "logo": "https://api.stremboxd.com/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-stremio-community-subtitles",
    "slug": "stremio-community-subtitles",
    "name": "Stremio Community Subtitles",
    "manifestUrl": "https://stremio-community-subtitles.top/manifest.json",
    "description": "Community-driven subtitle addon for Stremio with user accounts and uploading.",
    "logo": "https://stremio-community-subtitles.top/static/logo.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-stremio-liked",
    "slug": "stremio-liked",
    "name": "Stremio Liked",
    "manifestUrl": "https://likes.stremio.com/addons/liked/manifest.json",
    "description": "Official Stremio liked movies / series catalogs for your account",
    "logo": "https://likes.stremio.com/images/liked.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-stremio-stats",
    "slug": "stremio-stats",
    "name": "Stremio Stats",
    "manifestUrl": "https://stremiostats.stream/manifest.json",
    "description": "How many movies you’ve watched on Stremio, how many hours, your favourite genres, directors, days and times, and the list of all of them. Open \"Configure\" for the full dashboard.",
    "logo": "https://stremiostats.stream/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-stremio-status",
    "slug": "stremio-status",
    "name": "Stremio Status",
    "manifestUrl": "https://addon.stremio-status.com/manifest.json",
    "description": "Shows health status of stremio addons & services",
    "logo": "https://addon.stremio-status.com/static/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-stremthru-list",
    "slug": "stremthru-list",
    "name": "StremThru List",
    "manifestUrl": "https://stremthru.13377001.xyz/stremio/list/manifest.json",
    "description": "Stremio Addon for accessing Lists",
    "logo": "https://emojiapi.dev/api/v1/sparkles/256.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-stremthru-torz",
    "slug": "stremthru-torz",
    "name": "StremThru Torz (P2P)",
    "manifestUrl": "https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json",
    "description": "Stremio Addon to access crowdsourced Torz P2P streams",
    "logo": "https://emojiapi.dev/api/v1/sparkles/256.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-subdl-subtitles",
    "slug": "subdl-subtitles",
    "name": "SubDL Subtitles",
    "manifestUrl": "https://subdl.strem.top/manifest.json",
    "description": "Unofficial addon for getting subtitles from SubDL.com",
    "logo": "https://raw.githubusercontent.com/nexusdiscord/tv-logo/master/download.jpg",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-submaker-elfhosted",
    "slug": "submaker-elfhosted",
    "name": "SubMaker",
    "manifestUrl": "https://submaker.elfhosted.com/addon/bedadbea77057c6e79adb38710386e3d/manifest.json",
    "description": "Configuration Error: Session token not found or expired. Please reconfigure the addon to continue using it.",
    "logo": "https://submaker.elfhosted.com/logo.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-subsense",
    "slug": "subsense",
    "name": "SubSense",
    "manifestUrl": "https://subsense.nepiraw.com/manifest.json",
    "description": "Subtitle aggregator that fetches subtitles in your selected languages from multiple sources including OpenSubtitles, SubDL, SubSource, AnimeTosho and more.",
    "logo": "https://i.imgur.com/FaDbQAp.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-subsource-subtitles",
    "slug": "subsource-subtitles",
    "name": "SubSource Subtitles",
    "manifestUrl": "https://subsource.strem.top/manifest.json",
    "description": "Unofficial addon for getting subtitles from SubSource.net",
    "logo": "https://raw.githubusercontent.com/nexusdiscord/tv-logo/master/ss.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-subtito",
    "slug": "subtito",
    "name": "Subtito",
    "manifestUrl": "https://subtito.com/manifest.json",
    "description": "AI translated subtitles in your language. Works with your own OpenRouter key.",
    "logo": "https://subtito.com/icons/web-app-manifest-512x512.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-syncribullet",
    "slug": "syncribullet",
    "name": "syncribullet",
    "manifestUrl": "https://56bca7d190fc-syncribullet.baby-beamup.club/manifest.json",
    "description": "App that mixes your syncs",
    "logo": "https://github.com/aliyss/syncribullet/blob/master/public/android-chrome-192x192.png?raw=true",
    "category": "Streams"
  },
  {
    "id": "stremionet-the-movie-database-addon",
    "slug": "the-movie-database-addon",
    "name": "The Movie Database Addon",
    "manifestUrl": "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/manifest.json",
    "description": "Stremio addon that provides rich metadata for movies and TV shows from TMDB, featuring customizable catalogs, multi-language support, favorites lists, watchlist, ratings, and IMDb integration. Current settings: Language:",
    "logo": "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-thepiratebay-catalog",
    "slug": "thepiratebay-catalog",
    "name": "ThePirateBay Catalog",
    "manifestUrl": "https://5db836ec3ef8-thepiratebay-ctl.baby-beamup.club/manifest.json",
    "description": "Addon providing a catalog and search from The Pirate Bay.",
    "logo": "https://images-wixmp-ed30a86b8c4ca887773594c2.wixmp.com/i/02b4826d-e6a0-4129-8486-38b601edaa03/dcs8pfz-9e7d00ac-d2f7-4ff2-88cb-8466d383a96a.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-tmdb-collections",
    "slug": "tmdb-collections",
    "name": "TMDB Collections",
    "manifestUrl": "https://61ab9c85a149-tmdb-collections.baby-beamup.club/manifest.json",
    "description": "Addon lets you explore TMDB Collections, which are essentially grouped movie series. Discover collections featuring newly released movies or browse catalogs of popular and top-rated collections. You can filter by genre o",
    "logo": "https://github.com/youchi1/tmdb-collections/raw/main/Images/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-toast-translator-elfhosted",
    "slug": "toast-translator-elfhosted",
    "name": "Toast Translator",
    "manifestUrl": "https://toast-translator.elfhosted.com/manifest.json",
    "description": "Translator for catalog addons!",
    "logo": "https://i.imgur.com/1904KDj.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-top-streaming",
    "slug": "top-streaming",
    "name": "TOP Streaming",
    "manifestUrl": "https://top-streaming.stream/manifest.json",
    "description": "Top 10 charts from 48 streaming platforms in 92 countries, refreshed every night, plus Letterboxd, MyAnimeList, Ranker, Shudder, IMDb and Simkl lists, a new list, director and actor every day or week, and your own lists.",
    "logo": "https://top-streaming.stream/logo.png?v=11fe8e0aed",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-torrent-catalogs",
    "slug": "torrent-catalogs",
    "name": "Torrent Catalogs",
    "manifestUrl": "https://torrent-catalogs.strem.fun/manifest.json",
    "description": "Provides catalogs for movies/series/anime based on top seeded torrents. Requires Kitsu addon for anime.",
    "logo": "https://i.ibb.co/w4BnkC9/GwxAcDV.png",
    "category": "Anime"
  },
  {
    "id": "stremionet-torrentclaw-addon",
    "slug": "torrentclaw-addon",
    "name": "TorrentClaw",
    "manifestUrl": "https://torrentclaw.com/api/stremio/manifest.json",
    "description": "One addon instead of eight: streams, TMDB metadata, subtitles, anime IDs and debrid — all in one. Replaces Torrentio + Cinemeta + OpenSubtitles + Anime Kitsu. 30+ sources, every result AI-verified against the real file (",
    "logo": "https://torrentclaw.com/icon-512.png",
    "category": "Subtitles"
  },
  {
    "id": "stremionet-torrentio",
    "slug": "torrentio",
    "name": "Torrentio (Hindi, Anime & Multi)",
    "manifestUrl": "https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl,nyaasi,tokyotosho,anidex|language=hindi|sort=seeders/manifest.json",
    "description": "Hindi, Dual-Audio & multi-resolution torrent streams for movies, series and anime (YTS, EZTV, 1337x, TPB, NyaaSi, TokyoTosho, AniDex).",
    "logo": "https://torrentio.strem.fun/images/logo_v1.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-voteit",
    "slug": "voteit",
    "name": "VoteIt",
    "manifestUrl": "https://voteit.co.uk/VOTEIT/manifest.json",
    "description": "Pick what to watch together. Everyone votes on their phone, and the winners appear as a row on your Stremio home screen. Tap Configure to start or join a group.",
    "logo": "https://voteit.co.uk/voteit-icon-512.png",
    "category": "Streams"
  },
  {
    "id": "stremionet-watch-next",
    "slug": "watch-next",
    "name": "Watch Next",
    "manifestUrl": "https://099757617587-watch-next.baby-beamup.club/manifest.json",
    "description": "Shows similar movies and series right below what you’re currently watching using TMDb recommendations.",
    "logo": "https://myth-115.github.io/Dummy1/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-watchly",
    "slug": "watchly",
    "name": "Watchly",
    "manifestUrl": "https://watchly.elfhosted.com/manifest.json",
    "description": "Movie and series recommendations based on your Stremio library.",
    "logo": "https://raw.githubusercontent.com/TimilsinaBimal/Watchly/refs/heads/main/app/static/logo.png",
    "category": "Catalogs"
  },
  {
    "id": "stremionet-youtubio-elfhosted",
    "slug": "youtubio-elfhosted",
    "name": "YouTubio",
    "manifestUrl": "https://youtubio.elfhosted.com/%7B%7D/manifest.json",
    "description": "Watch YouTube videos, subscriptions, watch later, and history in Stremio.",
    "logo": "https://github.com/xXCrash2BomberXx/YouTubio/blob/v0.14.7/icon.png?raw=true",
    "category": "Streams"
  },
  {
    "id": "stremionet-ytztvio",
    "slug": "ytztvio",
    "name": "Ytztvio",
    "manifestUrl": "https://ytztvio.galacticcapsule.workers.dev/manifest.json",
    "description": "Stremio Wrapper for YTS and EZTV Torrents",
    "logo": "https://yts.lt/assets/images/website/logo-YTS.svg",
    "category": "Streams"
  },
  {
    "id": "stremionet-flix-music",
    "slug": "flix-music",
    "name": "Flix-Music",
    "manifestUrl": "/api/flix-music/manifest.json",
    "description": "Global music charts, trending tracks, direct Audius MP3 & 320kbps audio streams with optional Last.fm scrobble sync.",
    "logo": "https://raw.githubusercontent.com/Thsandorh/Flix-music/main/icon.png",
    "category": "Music"
  }
];

export interface PdfAlternativeEntry {
  num: number;
  name: string;
  url: string;
  kind: 'builtin' | 'stremio' | 'bridge' | 'reference';
  category: 'Streaming App' | 'Scraper & Indexer' | 'Debrid & P2P' | 'Media Server' | 'Live TV & IPTV';
  manifestUrl?: string;
  bridgeType?: 'prowlarr' | 'jackett' | 'jellyfin' | 'plex' | 'emby' | 'orion' | 'xtream';
}

export const STREAMING_ALTERNATIVES_DIRECTORY: PdfAlternativeEntry[] = [
  { num: 1, name: 'Vega', url: 'https://vega-app.in', kind: 'reference', category: 'Streaming App' },
  { num: 2, name: 'SkyStream', url: 'https://github.com/akashdh11/skystream', kind: 'reference', category: 'Streaming App' },
  { num: 3, name: 'Hikari', url: 'https://github.com/codegeasse1/hikari', kind: 'reference', category: 'Streaming App' },
  { num: 4, name: 'Syncler', url: 'https://syncler.net', kind: 'reference', category: 'Streaming App' },
  { num: 5, name: 'Weyd', url: 'https://weyd.app', kind: 'reference', category: 'Streaming App' },
  { num: 6, name: 'Stremize', url: 'https://stremize.com', kind: 'reference', category: 'Streaming App' },
  { num: 7, name: 'Debrid Stream', url: 'https://debridstream.com', kind: 'reference', category: 'Debrid & P2P' },
  { num: 8, name: 'VyseTV', url: 'https://vysetv.cc', kind: 'reference', category: 'Streaming App' },
  { num: 9, name: 'Sora', url: 'https://github.com/cranci1/Sora', kind: 'reference', category: 'Streaming App' },
  { num: 10, name: 'Omni', url: 'https://omni.stkc.win', kind: 'reference', category: 'Streaming App' },
  { num: 11, name: 'StremioX', url: 'https://github.com/yvdjee/stremiox', kind: 'reference', category: 'Streaming App' },
  { num: 12, name: 'Prowlarr', url: 'https://prowlarr.com', kind: 'bridge', bridgeType: 'prowlarr', category: 'Scraper & Indexer' },
  { num: 13, name: 'Jackett', url: 'https://github.com/Jackett/Jackett', kind: 'bridge', bridgeType: 'jackett', manifestUrl: 'https://jackettio.elfhosted.com/manifest.json', category: 'Scraper & Indexer' },
  { num: 14, name: 'Zilean', url: 'https://github.com/iPromKnight/zilean', kind: 'builtin', category: 'Scraper & Indexer' },
  { num: 15, name: 'Riven', url: 'https://github.com/rivenmedia/riven', kind: 'reference', category: 'Debrid & P2P' },
  { num: 16, name: 'SchröDrive', url: 'https://github.com/moderniselife/SchroDrive', kind: 'reference', category: 'Debrid & P2P' },
  { num: 17, name: 'Debrid Media Manager (DMM)', url: 'https://debridmediamanager.com', kind: 'builtin', category: 'Debrid & P2P' },
  { num: 18, name: 'WebTorrent Desktop', url: 'https://webtorrent.io/desktop', kind: 'builtin', category: 'Debrid & P2P' },
  { num: 19, name: 'LeonFlix', url: 'https://leonflixtv.cfd', kind: 'reference', category: 'Streaming App' },
  { num: 20, name: 'Popcorn Time', url: 'https://popcorntime.app', kind: 'builtin', category: 'Streaming App' },
  { num: 21, name: 'ARVIO', url: 'https://github.com/ProdigyV21/ARVIO', kind: 'reference', category: 'Streaming App' },
  { num: 22, name: 'STRMR', url: 'https://github.com/strmrdev', kind: 'reference', category: 'Streaming App' },
  { num: 23, name: 'Cove Ninja', url: 'https://alternativeto.net/software/stremio/?p=3', kind: 'reference', category: 'Streaming App' },
  { num: 24, name: 'Cinaura', url: 'https://cinaura.tv/alternatives/stremio', kind: 'reference', category: 'Streaming App' },
  { num: 25, name: 'Magnolia', url: 'https://alternativeto.net/software/stremio/?p=3', kind: 'reference', category: 'Streaming App' },
  { num: 26, name: 'Jellyfin', url: 'https://jellyfin.org/downloads', kind: 'bridge', bridgeType: 'jellyfin', category: 'Media Server' },
  { num: 27, name: 'Plex', url: 'https://www.plex.tv/media-server-downloads', kind: 'bridge', bridgeType: 'plex', category: 'Media Server' },
  { num: 28, name: 'Emby', url: 'https://emby.media/download', kind: 'bridge', bridgeType: 'emby', category: 'Media Server' },
  { num: 29, name: 'Kyoo', url: 'https://alternativeto.net/software/stremio/?p=3', kind: 'reference', category: 'Media Server' },
  { num: 30, name: 'Oblecto', url: 'https://alternativeto.net/software/stremio/?p=3', kind: 'reference', category: 'Media Server' },
  { num: 31, name: 'Orion', url: 'https://stremio.orionoid.com', kind: 'stremio', manifestUrl: 'https://5a0d1888fa64-orion.baby-beamup.club/manifest.json', bridgeType: 'orion', category: 'Scraper & Indexer' },
  { num: 32, name: 'Annatar', url: 'https://annatar.elfhosted.com', kind: 'reference', category: 'Scraper & Indexer' },
  { num: 33, name: 'WuPlay', url: 'https://github.com/wuplayapp/wuplay-releases', kind: 'reference', category: 'Streaming App' },
  { num: 34, name: 'DodoStream', url: 'https://github.com/DodoraApp/DodoStream', kind: 'reference', category: 'Streaming App' },
  { num: 35, name: 'Plavio', url: 'https://github.com/PlavioMedia/Plavio', kind: 'stremio', manifestUrl: 'https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json', category: 'Streaming App' },
  { num: 36, name: 'Fusion (iOS/macOS/tvOS)', url: 'https://itsrenoria.github.io/fusion-starter-kit', kind: 'reference', category: 'Streaming App' },
  { num: 37, name: 'OpenFlix', url: 'https://github.com/nobaross/OpenFlix', kind: 'reference', category: 'Media Server' },
  { num: 39, name: 'Rapidbay', url: 'https://github.com/hauxir/rapidbay', kind: 'reference', category: 'Debrid & P2P' },
  { num: 40, name: 'PseudoTV Live', url: 'https://github.com/PseudoTV/PseudoTV_Live', kind: 'reference', category: 'Live TV & IPTV' },
  { num: 41, name: 'OSMC (Open Source Media Center)', url: 'https://osmc.tv', kind: 'reference', category: 'Media Server' },
  { num: 42, name: 'Universal Media Server', url: 'https://www.universalmediaserver.com', kind: 'reference', category: 'Media Server' },
  { num: 43, name: 'TiviMate', url: 'https://tivimate.com', kind: 'bridge', bridgeType: 'xtream', category: 'Live TV & IPTV' },
  { num: 44, name: 'IPTV Smarters Pro', url: 'https://www.iptvsmarters.com', kind: 'bridge', bridgeType: 'xtream', category: 'Live TV & IPTV' },
  { num: 45, name: 'MediaPortal', url: 'https://www.team-mediaportal.com', kind: 'reference', category: 'Media Server' },
  { num: 46, name: 'Orion (Orionoid)', url: 'https://orionoid.com', kind: 'bridge', bridgeType: 'orion', manifestUrl: 'https://5a0d1888fa64-orion.baby-beamup.club/manifest.json', category: 'Scraper & Indexer' },
];

