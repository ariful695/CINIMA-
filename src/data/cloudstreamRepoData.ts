export interface RawCloudStreamPlugin {
  name: string;
  featured?: boolean;
  disabled?: boolean;
}

export interface RawCloudStreamRepo {
  id: string;
  name: string;
  icon?: string;
  iconBg?: string;
  badge?: string;
  tags?: string[];
  shortcodes?: string[];
  directInstall: string;
  webpage?: string;
  community?: string;
  description?: string;
  plugins: RawCloudStreamPlugin[];
}

export const CLOUDSTREAM_DIRECTORY_REPOS: RawCloudStreamRepo[] = [
  {
    "id": "phisher",
    "name": "Phisher Repo",
    "icon": "🎬",
    "iconBg": "rgba(251,191,36,0.15)",
    "badge": "Hindi, Bengali & English",
    "tags": [
      "hindi",
      "bengali",
      "english",
      "multilang"
    ],
    "shortcodes": [
      "phisherrepo",
      "864"
    ],
    "directInstall": "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json",
    "webpage": "https://github.com/phisher98/cloudstream-extensions-phisher",
    "community": "https://discord.gg/",
    "description": "Hindi, English, Dual-Audio Hindi+ and Bengali (BanglaPlex) streaming plugins.",
    "plugins": [
      {
        "name": "AllMovieLand"
      },
      {
        "name": "AllWish"
      },
      {
        "name": "Anichi"
      },
      {
        "name": "Animeav1"
      },
      {
        "name": "AnimeCloud"
      },
      {
        "name": "AnimeDekho"
      },
      {
        "name": "AnimeKai"
      },
      {
        "name": "AnimekHor"
      },
      {
        "name": "Animenosub"
      },
      {
        "name": "AnimePahe"
      },
      {
        "name": "Animesalt"
      },
      {
        "name": "AnimeWorld"
      },
      {
        "name": "Animexin"
      },
      {
        "name": "Animez"
      },
      {
        "name": "AniWatch"
      },
      {
        "name": "BanglaPlex"
      },
      {
        "name": "Cinemacity"
      },
      {
        "name": "Desicinemas"
      },
      {
        "name": "Donghuastream"
      },
      {
        "name": "DoraBash"
      },
      {
        "name": "DudeFilms"
      },
      {
        "name": "Fibwatch"
      },
      {
        "name": "Filmycab"
      },
      {
        "name": "Filmyfiy"
      },
      {
        "name": "Fivemovierulz"
      },
      {
        "name": "FourKHDHub"
      },
      {
        "name": "Funmovieslix"
      },
      {
        "name": "Goojara"
      },
      {
        "name": "HDhub4u"
      },
      {
        "name": "HiAnime"
      },
      {
        "name": "Hindmoviez"
      },
      {
        "name": "IPTVPlayer"
      },
      {
        "name": "IStreamFlare"
      },
      {
        "name": "Jellyfin"
      },
      {
        "name": "Kaido"
      },
      {
        "name": "Kickassanime"
      },
      {
        "name": "MovieBlast"
      },
      {
        "name": "MovieBox"
      },
      {
        "name": "Movierulzhd"
      },
      {
        "name": "Movies4u"
      },
      {
        "name": "MPlayer"
      },
      {
        "name": "MultiMovies"
      },
      {
        "name": "NOXX"
      },
      {
        "name": "OnePace"
      },
      {
        "name": "OneTouchTV"
      },
      {
        "name": "PublicSportsIPTV"
      },
      {
        "name": "QuickIPTV"
      },
      {
        "name": "RingZ"
      },
      {
        "name": "ShowBox"
      },
      {
        "name": "ShowFlix"
      },
      {
        "name": "StreamPlay",
        "featured": true
      },
      {
        "name": "StremioAddon"
      },
      {
        "name": "StremioX"
      },
      {
        "name": "SuperStream",
        "featured": true
      },
      {
        "name": "Tennistream"
      },
      {
        "name": "TokusatsuUltimate"
      },
      {
        "name": "TokuZilla"
      },
      {
        "name": "ToonHub"
      },
      {
        "name": "Toonstream"
      },
      {
        "name": "ToonTales"
      },
      {
        "name": "Topcartoons"
      },
      {
        "name": "Topstreamfilm"
      },
      {
        "name": "TorraStream"
      },
      {
        "name": "UHDmovies"
      },
      {
        "name": "Ultima",
        "featured": true
      },
      {
        "name": "UltimaBeta"
      },
      {
        "name": "Watch32"
      },
      {
        "name": "WatchMMAFull"
      },
      {
        "name": "XDMovies"
      },
      {
        "name": "Yflix",
        "featured": true
      },
      {
        "name": "YTS"
      },
      {
        "name": "AllMovieLandProvider"
      },
      {
        "name": "Anikage"
      },
      {
        "name": "AniKoto"
      },
      {
        "name": "Anilight"
      },
      {
        "name": "AnimeDekhoProvider"
      },
      {
        "name": "Animedubhindi"
      },
      {
        "name": "AniPm"
      },
      {
        "name": "AniSnatch"
      },
      {
        "name": "AniVortex"
      },
      {
        "name": "Anizone"
      },
      {
        "name": "Chikianimation"
      },
      {
        "name": "Cinefreak"
      },
      {
        "name": "Comix"
      },
      {
        "name": "GoldenAudiobooks"
      },
      {
        "name": "Gotaku"
      },
      {
        "name": "Hdmovie2"
      },
      {
        "name": "Kartoons"
      },
      {
        "name": "Microtv"
      },
      {
        "name": "MovieBoxProvider"
      },
      {
        "name": "MovieNestBD"
      },
      {
        "name": "MultiMoviesProvider"
      },
      {
        "name": "Piratexplay"
      },
      {
        "name": "Pmsm"
      },
      {
        "name": "Reanime"
      },
      {
        "name": "UHDmoviesProvider"
      },
      {
        "name": "WatchParty"
      },
      {
        "name": "XonProvider"
      },
      {
        "name": "ZDKSerials"
      },
      {
        "name": "Zinkmovies"
      }
    ]
  },
  {
    "id": "megix",
    "name": "Megix Repo",
    "icon": "🇮🇳",
    "iconBg": "rgba(249,115,22,0.15)",
    "badge": "Hindi & English",
    "tags": [
      "hindi",
      "english"
    ],
    "shortcodes": [
      "csx",
      "3670"
    ],
    "directInstall": "https://raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CS.json",
    "webpage": "https://github.com/SaurabhKaperwan/CSX/",
    "description": "Hindi and English content with a great selection of movie and streaming sources.",
    "plugins": [
      {
        "name": "Bollyflix"
      },
      {
        "name": "CineStream",
        "featured": true
      },
      {
        "name": "GDIndex"
      },
      {
        "name": "MoviesDrive"
      },
      {
        "name": "Moviesmod"
      },
      {
        "name": "NetflixMirror"
      },
      {
        "name": "OnlineMoviesHindit"
      },
      {
        "name": "VegaMovies"
      }
    ]
  },
  {
    "id": "cncverse",
    "name": "CNC Verse Repository",
    "icon": "🎵",
    "iconBg": "rgba(139,92,246,0.14)",
    "badge": "Hindi & English",
    "tags": [
      "hindi",
      "english",
      "multilang"
    ],
    "shortcodes": [
      "cncv"
    ],
    "directInstall": "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/refs/heads/builds/CNC.json",
    "webpage": "https://github.com/NivinCNC/CNCVerse-Cloud-Stream-Extension",
    "description": "Hindi, Dual-Audio Hindi+ and English Indian OTT streaming sources.",
    "plugins": [
      {
        "name": "Bilibili"
      },
      {
        "name": "CastleTv"
      },
      {
        "name": "CineTv"
      },
      {
        "name": "CNC Verse"
      },
      {
        "name": "Cricify"
      },
      {
        "name": "DesiSerials"
      },
      {
        "name": "DoFlix"
      },
      {
        "name": "Einthusan"
      },
      {
        "name": "GoldenAudiobook"
      },
      {
        "name": "HDO",
        "disabled": true
      },
      {
        "name": "LibriVoxAudiobook"
      },
      {
        "name": "MovieBox"
      },
      {
        "name": "MovieBoxProviderIN"
      },
      {
        "name": "Moviezwap"
      },
      {
        "name": "Pikashow"
      },
      {
        "name": "RadioIndia"
      },
      {
        "name": "Rtally"
      },
      {
        "name": "SKTech"
      },
      {
        "name": "StreamFlix"
      },
      {
        "name": "SunGo"
      },
      {
        "name": "Watch32"
      },
      {
        "name": "Xon"
      },
      {
        "name": "AniKoto"
      },
      {
        "name": "AnimeSuge"
      },
      {
        "name": "BilibiliProvider"
      },
      {
        "name": "CastleTvProvider"
      },
      {
        "name": "CineDozeProvider"
      },
      {
        "name": "CineTvProvider"
      },
      {
        "name": "CineVoodProvider"
      },
      {
        "name": "ClownIPTVProvider"
      },
      {
        "name": "CNC Verse Mobile"
      },
      {
        "name": "CricifyProvider"
      },
      {
        "name": "DaddyLiveProvider"
      },
      {
        "name": "DesiSerialsProvider"
      },
      {
        "name": "DoFlixProvider"
      },
      {
        "name": "EasyPlayProvider"
      },
      {
        "name": "EinthusanProvider"
      },
      {
        "name": "HDOProvider"
      },
      {
        "name": "JioTVPlusProvider"
      },
      {
        "name": "LivXowProvider"
      },
      {
        "name": "M3UPlaylistPlayerProvider"
      },
      {
        "name": "MLSBDProvider"
      },
      {
        "name": "MovieBoxProvider"
      },
      {
        "name": "MovieLinkBDProvider"
      },
      {
        "name": "MoviePlusProvider"
      },
      {
        "name": "MoviezwapProvider"
      },
      {
        "name": "NTVProvider"
      },
      {
        "name": "PikashowProvider"
      },
      {
        "name": "PlayFyProvider"
      },
      {
        "name": "PlayZTVProvider"
      },
      {
        "name": "PPVProvider"
      },
      {
        "name": "RadioIndiaProvider"
      },
      {
        "name": "SKTechProvider"
      },
      {
        "name": "SonyLIVProvider"
      },
      {
        "name": "SportzxProvider"
      },
      {
        "name": "StreamFlixProvider"
      },
      {
        "name": "SubscriptionManager"
      },
      {
        "name": "VegaMoviesProvider"
      },
      {
        "name": "XonProvider"
      }
    ]
  },
  {
    "id": "netmirror",
    "name": "Netmirror Repo",
    "icon": "🎥",
    "iconBg": "rgba(229,9,20,0.14)",
    "badge": "OTT Mirrors",
    "tags": [
      "hindi",
      "english",
      "multilang"
    ],
    "shortcodes": [
      "Netmirror"
    ],
    "directInstall": "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/refs/heads/builds/Netflix.json",
    "webpage": "https://github.com/Sushan64/NetMirror-Extension/",
    "description": "Provides Netflix, Disney Plus, Hotstar, and Prime Video mirror sources.",
    "plugins": [
      {
        "name": "Netflix"
      },
      {
        "name": "Disney+"
      },
      {
        "name": "Hotstar"
      },
      {
        "name": "Prime Video"
      },
      {
        "name": "Netmirror"
      }
    ]
  },
  {
    "id": "redowan",
    "name": "Redowan's BDIX Repository",
    "icon": "🇧🇩",
    "iconBg": "rgba(0,106,78,0.14)",
    "badge": "Bengali & Hindi",
    "tags": [
      "bengali",
      "hindi",
      "multilang"
    ],
    "shortcodes": [
      "redowan"
    ],
    "directInstall": "https://raw.githubusercontent.com/redowan99/Redowan-CloudStream/master/repo.json",
    "webpage": "https://github.com/redowan99/Redowan-CloudStream/",
    "description": "Bengali, Hindi & Bangladeshi BDIX repository with BanglaPlex, movies, and sports replays.",
    "plugins": [
      {
        "name": "9kMovies"
      },
      {
        "name": "BdixBdipTV"
      },
      {
        "name": "BdixCircleftp"
      },
      {
        "name": "BdixCloudTV"
      },
      {
        "name": "BdixDflix"
      },
      {
        "name": "BdixDhakaFlix"
      },
      {
        "name": "BdixICCFtp"
      },
      {
        "name": "BdixMyMovieBazarTV"
      },
      {
        "name": "BdixRoarZoneTV"
      },
      {
        "name": "EmwBD"
      },
      {
        "name": "FootReplays"
      },
      {
        "name": "FullReplays"
      },
      {
        "name": "FullyMaza"
      },
      {
        "name": "MoviPK"
      },
      {
        "name": "Mp4Moviez"
      },
      {
        "name": "TheMoviesFlix"
      },
      {
        "name": "WatchMoviesPk"
      },
      {
        "name": "BanglaPlex"
      }
    ]
  },
  {
    "id": "cspr",
    "name": "CloudStream Providers",
    "icon": "☁️",
    "iconBg": "rgba(108,99,255,0.15)",
    "badge": "Official",
    "tags": [
      "official",
      "english"
    ],
    "shortcodes": [
      "cspr",
      "0094"
    ],
    "directInstall": "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json",
    "webpage": "https://github.com/recloudstream/extensions",
    "description": "The only official CloudStream repository maintained by the core team.",
    "plugins": [
      {
        "name": "Dailymotion"
      },
      {
        "name": "Invidious",
        "featured": true
      },
      {
        "name": "Twitch"
      }
    ]
  },
  {
    "id": "raghav",
    "name": "Raghav Anime & OTT Repo",
    "icon": "⛩️",
    "iconBg": "rgba(244,63,94,0.16)",
    "badge": "Anime & Hindi",
    "tags": [
      "anime",
      "hindi",
      "english",
      "multilang"
    ],
    "shortcodes": [
      "raghav",
      "raghavanime"
    ],
    "directInstall": "https://raw.githubusercontent.com/KSHITIJ8473/raghav/builds/repo.json",
    "webpage": "https://github.com/KSHITIJ8473/raghav",
    "description": "Dedicated anime and multi-audio CloudStream repository (ReAnime, AniLight, AniKotoAnime, AniSuge, AniChan, Anidap, GoTaku, AnimeWorldIndia).",
    "plugins": [
      { "name": "ReAnime", "featured": true },
      { "name": "AniLight", "featured": true },
      { "name": "AniKotoAnime", "featured": true },
      { "name": "AniSuge", "featured": true },
      { "name": "AniChan" },
      { "name": "Anidap" },
      { "name": "AniHosts" },
      { "name": "AnimeStream" },
      { "name": "AnimeWorldIndia" },
      { "name": "AniPM" },
      { "name": "AniWaves" },
      { "name": "GoTaku" },
      { "name": "NineAnime" },
      { "name": "RaghavAnime" },
      { "name": "RaghavAnimeKitsu" },
      { "name": "RareAnimesIndia" },
      { "name": "HiCine" },
      { "name": "HDHub4u" },
      { "name": "Multimovies" },
      { "name": "TheMoviesFlix" },
      { "name": "VegaMovies" },
      { "name": "Toonix" }
    ]
  },
  {
    "id": "allforu",
    "name": "AllForU Anime & VOD Repo",
    "icon": "🌊",
    "iconBg": "rgba(56,189,248,0.16)",
    "badge": "Anime & Dual Audio",
    "tags": [
      "anime",
      "hindi",
      "english",
      "multilang"
    ],
    "shortcodes": [
      "allforu",
      "all4u"
    ],
    "directInstall": "https://raw.githubusercontent.com/RVRBEAST76/allforu-repo/builds/repo.json",
    "webpage": "https://github.com/RVRBEAST76/allforu-repo",
    "description": "CloudStream anime & OTT pack featuring Re:ANIME, Animetsu, WatchAnimeWorld, AnimeVillage, AniVortex, OHLI24, and MovieBox.",
    "plugins": [
      { "name": "Re:ANIME", "featured": true },
      { "name": "Animetsu", "featured": true },
      { "name": "WatchAnimeWorld", "featured": true },
      { "name": "AnimeVillage", "featured": true },
      { "name": "AniVortex" },
      { "name": "OHLI24" },
      { "name": "AllDubz" },
      { "name": "PiratexPlay" },
      { "name": "MovieBox" },
      { "name": "1Waves" },
      { "name": "AllOtt" },
      { "name": "NoirX" },
      { "name": "HindiDrama" }
    ]
  },
  {
    "id": "desi",
    "name": "Desi Hindi & Anime Repo",
    "icon": "🎬",
    "iconBg": "rgba(249,115,22,0.16)",
    "badge": "Hindi, Bengali & Anime",
    "tags": [
      "anime",
      "hindi",
      "bengali",
      "english"
    ],
    "shortcodes": [
      "desi",
      "desics"
    ],
    "directInstall": "https://raw.githubusercontent.com/Faisal0786/Desi/main/repo.json",
    "webpage": "https://github.com/Faisal0786/Desi",
    "description": "Hindi dubbed & sub anime, Bengali VOD, and Bollywood CloudStream plugins (AnimeDubHindi, AnimeGG, AnimeSky, AnimeVilla, Anizone, JustAnime, Cinedoz).",
    "plugins": [
      { "name": "AnimeDubHindi", "featured": true },
      { "name": "AnimeGG", "featured": true },
      { "name": "Anizone", "featured": true },
      { "name": "JustAnime", "featured": true },
      { "name": "AnimePlay" },
      { "name": "AnimeSky" },
      { "name": "AnimeVilla" },
      { "name": "AniStream" },
      { "name": "FloxAnimeIndia" },
      { "name": "SubDubAnime" },
      { "name": "ToonPlay" },
      { "name": "ToonWorldForAll" },
      { "name": "Cinedoz" },
      { "name": "Joya9" },
      { "name": "4khdHub" },
      { "name": "Hdhub4u" },
      { "name": "HDPlay4u" },
      { "name": "Movies4u" },
      { "name": "MoviesDrive" },
      { "name": "MoviesMod" },
      { "name": "MovieBox" },
      { "name": "vegamovies" }
    ]
  },
  {
    "id": "plaviohd",
    "name": "PlavioHD CloudStream Repo",
    "icon": "⚡",
    "iconBg": "rgba(168,85,247,0.16)",
    "badge": "Anime & HD VOD",
    "tags": [
      "anime",
      "hindi",
      "english"
    ],
    "shortcodes": [
      "plaviohd",
      "plaviocs"
    ],
    "directInstall": "https://raw.githubusercontent.com/kotlinsyd/plaviohd/builds/repo.json",
    "webpage": "https://github.com/kotlinsyd/plaviohd",
    "description": "High-speed HD CloudStream plugins (AniKage, AniZone, ToonWorld4All, 4KHDHub, Castle, NetMirror, MoviesDrive, UHDMovies).",
    "plugins": [
      { "name": "AniKage", "featured": true },
      { "name": "AniZone", "featured": true },
      { "name": "ToonWorld4All" },
      { "name": "4KHDHub" },
      { "name": "Castle" },
      { "name": "Einthusan" },
      { "name": "HDHub4u" },
      { "name": "MovieBox" },
      { "name": "Movies4u" },
      { "name": "MoviesDrive" },
      { "name": "MoviesMod" },
      { "name": "MultiMovies" },
      { "name": "NetMirror" },
      { "name": "SoraStream" },
      { "name": "UHDMovies" },
      { "name": "VegaMovies" }
    ]
  }
];
