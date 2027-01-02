export type ColourwayId = 'amber' | 'midnight' | 'crimson' | 'lime' | 'ocean' | 'mono';

export interface Colourway {
  id: ColourwayId;
  label: string;
  swatch: string;
  accentDark: string;
  accentLight: string;
  accentInkDark: string;
  accentInkLight: string;
  glowDark: string;
  glowLight: string;
  softDark: string;
  softLight: string;
  iconBg: string;
  iconDisc: string;
  iconWave: string;
  note: string;
}

export const COLOURWAYS: Colourway[] = [
  {
    id: 'amber',
    label: 'Amber',
    swatch: '#EFA73A',
    accentDark: '#EFA73A',
    accentLight: '#9C5B00',
    accentInkDark: '#1D1512',
    accentInkLight: '#FFFDF8',
    glowDark: 'rgba(239, 167, 58, 0.28)',
    glowLight: 'rgba(156, 91, 0, 0.18)',
    softDark: 'rgba(239, 167, 58, 0.15)',
    softLight: 'rgba(156, 91, 0, 0.11)',
    iconBg: '#EFA73A',
    iconDisc: '#1D1512',
    iconWave: '#FFF3DC',
    note: 'Signature warm vinyl gold',
  },
  {
    id: 'midnight',
    label: 'Midnight',
    swatch: '#7C93FF',
    accentDark: '#829BFF',
    accentLight: '#3B56CC',
    accentInkDark: '#0D1229',
    accentInkLight: '#F4F6FF',
    glowDark: 'rgba(130, 155, 255, 0.26)',
    glowLight: 'rgba(59, 86, 204, 0.16)',
    softDark: 'rgba(130, 155, 255, 0.16)',
    softLight: 'rgba(59, 86, 204, 0.11)',
    iconBg: '#1D2548',
    iconDisc: '#829BFF',
    iconWave: '#EEF2FF',
    note: 'Deep indigo night deck',
  },
  {
    id: 'crimson',
    label: 'Crimson',
    swatch: '#F06363',
    accentDark: '#F26B6B',
    accentLight: '#C63838',
    accentInkDark: '#1F0C0C',
    accentInkLight: '#FFF5F5',
    glowDark: 'rgba(242, 107, 107, 0.24)',
    glowLight: 'rgba(198, 56, 56, 0.16)',
    softDark: 'rgba(242, 107, 107, 0.16)',
    softLight: 'rgba(198, 56, 56, 0.11)',
    iconBg: '#D44747',
    iconDisc: '#220E0E',
    iconWave: '#FFF0EC',
    note: 'Warm velvet lacquer',
  },
  {
    id: 'lime',
    label: 'Lime',
    swatch: '#A7E254',
    accentDark: '#A7E254',
    accentLight: '#3B660C',
    accentInkDark: '#141E09',
    accentInkLight: '#F6FFE8',
    glowDark: 'rgba(167, 226, 84, 0.22)',
    glowLight: 'rgba(76, 122, 20, 0.16)',
    softDark: 'rgba(167, 226, 84, 0.14)',
    softLight: 'rgba(76, 122, 20, 0.1)',
    iconBg: '#A7E254',
    iconDisc: '#141E09',
    iconWave: '#F8FFE8',
    note: 'Studio phosphor green',
  },
  {
    id: 'ocean',
    label: 'Ocean',
    swatch: '#38C6D9',
    accentDark: '#38C6D9',
    accentLight: '#0B6675',
    accentInkDark: '#071D22',
    accentInkLight: '#ECFCFF',
    glowDark: 'rgba(56, 198, 217, 0.24)',
    glowLight: 'rgba(15, 122, 140, 0.16)',
    softDark: 'rgba(56, 198, 217, 0.15)',
    softLight: 'rgba(15, 122, 140, 0.11)',
    iconBg: '#123A44',
    iconDisc: '#38C6D9',
    iconWave: '#EBFCFF',
    note: 'Glass aqua current',
  },
  {
    id: 'mono',
    label: 'Mono',
    swatch: '#D9D3C7',
    accentDark: '#ECE6DA',
    accentLight: '#2A2521',
    accentInkDark: '#141210',
    accentInkLight: '#F8F4EC',
    glowDark: 'rgba(236, 230, 218, 0.16)',
    glowLight: 'rgba(42, 37, 33, 0.12)',
    softDark: 'rgba(236, 230, 218, 0.12)',
    softLight: 'rgba(42, 37, 33, 0.08)',
    iconBg: '#23201E',
    iconDisc: '#EFEAE0',
    iconWave: '#141210',
    note: 'Brushed monochrome ink',
  },
];

export const REPO_URL = 'https://github.com/a1b2d56/Plonker';
export const RELEASES_PAGE = `${REPO_URL}/releases/latest`;
export const DOCS_PRIVACY = './privacy.html';
export const DOCS_TERMS = './terms.html';
export const LICENSE_URL = `${REPO_URL}/blob/main/LICENSE`;

export interface ScreenshotItem {
  id: string;
  src: string;
  title: string;
  caption: string;
  tag: string;
}

export const SCREENSHOTS: ScreenshotItem[] = [
  {
    id: 'player',
    src: './images/screens/player.jpg',
    title: 'Now Playing & Best Part',
    caption: 'Dynamic album-art backdrop with animated canvas, Best Part chorus jump chip, and liquid glass transport.',
    tag: 'Player',
  },
  {
    id: 'home',
    src: './images/screens/home.jpg',
    title: 'Listen Now & Replay ’26',
    caption: 'Personalized Top Picks, Recents, category mood chips, and floating glass navigation pill.',
    tag: 'Home',
  },
  {
    id: 'lyrics-translated',
    src: './images/screens/lyrics-translated.jpg',
    title: 'Translated Word-Synced Lyrics',
    caption: 'Follow syllable-accurate original lyrics paired line-by-line with live translations in one view.',
    tag: 'Lyrics',
  },
  {
    id: 'lyrics-romanized',
    src: './images/screens/lyrics-romanized.jpg',
    title: 'Romanized Pronunciation',
    caption: 'Turn on both Romanize and Translate together so each gets its own clean line with word-level timing.',
    tag: 'Lyrics',
  },
  {
    id: 'equaliser',
    src: './images/screens/equaliser.jpg',
    title: '7-Band EQ & AutoEQ',
    caption: 'Dynamic or manual shaping before audio leaves Plonker, with headphone-specific AutoEQ correction curves.',
    tag: 'Audio Lab',
  },
  {
    id: 'spatial-fx',
    src: './images/screens/spatial-fx.jpg',
    title: '8D Spatial Radar & Reverb',
    caption: 'Circular stereo rotation with Chill, Balanced, and Extreme modes, speed in Hz, depth, and room reverb.',
    tag: 'Audio Lab',
  },
  {
    id: 'listen-together',
    src: './images/screens/listen-together.jpg',
    title: 'Listen Together Rooms',
    caption: 'Real-time Go party server with six-character room codes, NTP millisecond sync, and optional self-hosting.',
    tag: 'Social',
  },
  {
    id: 'library',
    src: './images/screens/library.jpg',
    title: 'Library & Listening Stats',
    caption: 'Unified YouTube Music, local files, Jellyfin, and Navidrome collections alongside your live listening card.',
    tag: 'Library',
  },
  {
    id: 'replay',
    src: './images/screens/replay.jpg',
    title: 'Replay ’26 Year Story',
    caption: 'Calendar-year summary with monthly milestones, listening personality, audio clip previews, and share cards.',
    tag: 'Replay',
  },
];

export interface ApkAssetInfo {
  url: string;
  sizeMb: string;
  fileName: string;
}

export type PlatformKey = 'phone' | 'tv' | 'wear';
export type AbiKey = 'arm64-v8a' | 'universal' | 'armeabi-v7a' | 'x86_64';

// Switch the whole download picker together. During a partial upload, keep
// the last complete release so phone and watch packages always match.
export function releaseFromAssets(tag: string, assets: { name: string; size: number }[]) {
  if (!/^v\d+(?:\.\d+)+$/.test(tag)) throw new Error('Unexpected release tag');
  const version = tag.slice(1);
  const apk = (fileName: string): ApkAssetInfo => {
    const asset = assets.find((a) => a.name === fileName);
    if (!asset || !Number.isSafeInteger(asset.size) || asset.size <= 0) {
      throw new Error(`Missing APK: ${fileName}`);
    }
    return {
      url: `${REPO_URL}/releases/download/${tag}/${fileName}`,
      sizeMb: (asset.size / 1048576).toFixed(1),
      fileName,
    };
  };

  const builds = (prefix: string): Record<AbiKey, ApkAssetInfo> => ({
    'arm64-v8a': apk(`${prefix}-${version}_arm64-v8a.apk`),
    universal: apk(`${prefix}-${version}.apk`),
    'armeabi-v7a': apk(`${prefix}-${version}_armeabi-v7a.apk`),
    x86_64: apk(`${prefix}-${version}_x86_64.apk`),
  });

  return {
    tag,
    phone: builds('Plonker'),
    tv: builds('PlonkerTV'),
    wear: apk(`PlonkerWear-${version}.apk`),
  };
}

export const SEEDED_RELEASE = releaseFromAssets('v1.5', [
  { name: 'Plonker-1.5.apk', size: 78843781 },
  { name: 'Plonker-1.5_arm64-v8a.apk', size: 35057112 },
  { name: 'Plonker-1.5_armeabi-v7a.apk', size: 33664990 },
  { name: 'Plonker-1.5_x86_64.apk', size: 37201871 },
  { name: 'PlonkerTV-1.5.apk', size: 76188949 },
  { name: 'PlonkerTV-1.5_arm64-v8a.apk', size: 34977563 },
  { name: 'PlonkerTV-1.5_armeabi-v7a.apk', size: 33762681 },
  { name: 'PlonkerTV-1.5_x86_64.apk', size: 36971548 },
  { name: 'PlonkerWear-1.5.apk', size: 2470888 },
]);

export const EQ_BANDS = ['60 Hz', '150 Hz', '400 Hz', '1 kHz', '2.4 kHz', '6 kHz', '14 kHz'];
export const EQ_FREQS = [60, 150, 400, 1000, 2400, 6000, 14000];

export const EQ_PRESETS: Record<string, number[]> = {
  Rock: [4, 2.5, -1, -1.5, 1, 3, 3.5],
  Flat: [0, 0, 0, 0, 0, 0, 0],
  'Bass Boost': [6, 4.5, 1.5, 0, -0.5, 0.5, 1],
  Vocal: [-2, -1, 1.5, 4, 3.5, 1, -1],
  Studio: [1, 0.5, -0.5, 0, 1, 1.5, 2],
  'Late Night': [3, 1.5, -1, -2, -1.5, 1, 2],
};

export const AUTOEQ_PROFILES: Record<string, { label: string; curve: number[]; hint: string }> = {
  none: { label: 'Bypassed', curve: [0, 0, 0, 0, 0, 0, 0], hint: 'No headphone curve applied' },
  xm5: { label: 'Sony WH-1000XM5', curve: [-3.5, -2.5, 0.5, 1, 2.5, 1.5, 2], hint: 'Tames mid-bass warmth, opens treble air' },
  hd600: { label: 'Sennheiser HD 600', curve: [3.5, 1.5, 0, -0.5, -1, 0.5, 1.5], hint: 'Extends sub-bass beneath neutral reference' },
  app2: { label: 'AirPods Pro 2', curve: [1.5, 0.5, -0.5, 0.5, -1, 1.5, 1], hint: 'Refines upper-mid presence and sparkle' },
  blessing3: { label: 'Moondrop Blessing 3', curve: [2.5, 1, 0, -0.5, -1, 0.5, 1], hint: 'Adds subtle planar-like low-end weight' },
};

export const LYRICS_SOURCES = [
  { name: 'LRCLIB', note: 'Open synced lyrics database', badge: 'Synced' },
  { name: 'LastWave Originals', note: 'Synced & romanized provider', badge: 'Word' },
  { name: 'Zarz-LRC', note: 'Community timed lyrics', badge: 'Synced' },
  { name: 'QQ Music', note: 'Direct QRC word timing', badge: 'Word' },
  { name: 'Deezer (PaxSenix)', note: 'Synced lyrics feed', badge: 'Synced' },
  { name: 'NetEase', note: 'Rich word timing & CJK', badge: 'Word' },
];

export const MORE_LYRICS_SOURCES = [
  'Musixmatch', 'Apple Music', 'YouTube Music', 'Genius', 'Kugou', 'Lyricsify',
  'Megalobiz', 'SimpMusic', 'Better Lyrics', 'PaxSenix', 'TTML · SRT · VTT', 'LRC · YRC · QRC',
  'SongRec Match', 'Embedded Tags',
];

export const MARQUEE_ITEMS = [
  'Bookmarks & A-B Loop',
  'BPM Tap-Tempo Speed',
  'Word-Synced Karaoke Widget',
  'Lossless & Hi-Res Matching',
  'CSV & M3U Playlist Import',
  '20 Lyrics Sources + Local Files',
  'Romanize + Translate Together',
  '7-Band AutoEQ & JamesDSP',
  '8D Spatial Audio Radar',
  'ONNX AutoMix Transitions',
  'Listen Together Party Server',
  'Android TV & Wear OS',
];

export interface PipelineNode {
  id: string;
  step: string;
  title: string;
  tech: string;
  detail: string;
}

export const PIPELINE_NODES: PipelineNode[] = [
  {
    id: 'source',
    step: '01',
    title: 'Source Race',
    tech: 'YTM / Tidal / Jellyfin',
    detail: 'Parallel pre-flight stream resolution ranks lossless FLAC ahead of lossy streams, with alternate stream failover when YouTube responds slowly.',
  },
  {
    id: 'decrypt',
    step: '02',
    title: 'Stream Engine',
    tech: 'Loopback AES-128-CTR',
    detail: 'Embedded local loopback proxy handles hybrid CENC decryption cleanly without exposing credentials in saved queues or artwork URLs.',
  },
  {
    id: 'analyze',
    step: '03',
    title: 'AutoMix Core',
    tech: 'C++ / ONNX Quantized',
    detail: '8-bit quantized ONNX beat-tracking and vocal analysis runs on-device in native C++ for seamless DJ-style transitions between tracks.',
  },
  {
    id: 'dsp',
    step: '04',
    title: 'Audio Lab DSP',
    tech: 'JamesDSP + AutoEQ',
    detail: 'Batched JamesDSP processing, 7-band dynamic EQ, AutoEQ headphone curves, 8D circular stereo panning, and room reverb.',
  },
  {
    id: 'output',
    step: '05',
    title: 'Transport',
    tech: 'USB / Cast / Watch',
    detail: 'Hand off straight to bit-perfect USB DAC transport, Google Cast, Android Auto, or the Wear OS Watch Speaker receiver.',
  },
];

export interface ReleaseEntry {
  tag: string;
  name: string;
  date: string;
  summary: string;
  highlights: string[];
  latest?: boolean;
}

export const RELEASE_TIMELINE: ReleaseEntry[] = [
  {
    tag: 'v1.5',
    name: 'Bookmarks, Karaoke & Lossless',
    date: 'Jan 1, 2027',
    latest: true,
    summary: 'Song bookmarks & A-B repeat loops, tap-tempo BPM speed, queue search, Karaoke word widget, CSV/M3U import, offline local lyrics, and Lossless & Hi-Res matching.',
    highlights: [
      'Bookmarks & A-B loop points in the player menu, tap-tempo BPM speed control, and song-count Sleep Timer',
      'New word-by-word Karaoke widget, vertically expandable player widgets & unified Inter variable typography',
      'Queue search with Play next batches, duplicate review with undo & format filters in Downloads (Lossless, Atmos, AAC, Opus)',
      'Lossless & Hi-Res groups Tidal, Monochrome, Qobuz & NetEase with mirror testers and parallel Addons search',
      'CSV/M3U playlist import & export (LastWave & Spotify CSV), time-of-day Home mixes & offline LRC/TTML/YRC/QRC/SRT/WebVTT lyrics',
    ],
  },
  {
    tag: 'v1.4',
    name: 'Live Widgets & Dual Lyrics',
    date: 'Dec 25, 2026',
    summary: 'Home screen widgets for live lyrics, download queue, and library shortcuts, plus simultaneous romanization & translation across 20 sources.',
    highlights: [
      'New Live Lyrics, Download Queue, Library Shortcuts, and Up Next (2×2 / 4×2) widgets',
      '20 lyrics sources including LastWave Originals, Zarz-LRC, Deezer & direct QQ Music',
      'Turn on Romanize and Translate together, each on its own clean line',
      'Animation speed selector (0.5×, 1×, 1.5×, 2×), swipe-back previews & Don’t recommend / Block artist',
      'JamesDSP batch processing, alternate YouTube stream failover & multi-part FLAC/MP4 downloads',
    ],
  },
  {
    tag: 'v1.3',
    name: 'Pluck Icon & JamesDSP',
    date: 'Dec 15, 2026',
    summary: 'Introduced the warm amber icon with six selectable colourways, JamesDSP integration, reworked Android Auto, and song recognition.',
    highlights: [
      'Six alternate icon colourways: Amber, Midnight, Crimson, Lime, Ocean, and Mono',
      'Internal audio song recognition, optional Waveform seek bar & soft 400 ms pause fade',
      'AutoMix pill, Sleep Timer clock, and swipe-right-to-playlist queue actions',
    ],
  },
  {
    tag: 'v1.2',
    name: 'Flow, Media Servers & Replay',
    date: 'Dec 6, 2026',
    summary: 'Launched personalized Flow radio, Jellyfin & Navidrome/Subsonic support, Tidal Hi-Fi failover, and the Replay year story.',
    highlights: [
      'Flow mood tuner (Personal ↔ Adventurous, All-time ↔ Recent) with playlist export',
      'Jellyfin & Navidrome / Subsonic lossless FLAC streaming with credential-safe caching',
      'Best Part chorus jump pill, Replay ’26 story cards & Google Drive history backup',
    ],
  },
  {
    tag: 'v1.1',
    name: 'Audio Lab & In-App Updater',
    date: 'Nov 30, 2026',
    summary: 'Cut APK baseline down to ~39 MB via quantized ONNX models, adding spatial 8D audio, AutoEQ, Bedside Mode, and GitHub updater.',
    highlights: [
      'Native GitHub release checker with background APK download and changelog viewer',
      'Spatial 8D audio, multi-room reverb, AutoEQ PEQ/GraphicEQ import & export',
      'Real-time LLM/DeepL lyric translation & ambient Bedside Mode clock',
    ],
  },
  {
    tag: 'v1.0',
    name: 'Initial Release',
    date: 'Nov 15, 2026',
    summary: 'Born from BitChord with Android 12+ Material You, liquid glass navigation, iOS-grade spring physics, and live Listen Together Go server.',
    highlights: [
      'Android 12–17 ready baseline (minSdk 31, targetSdk 37) with adaptive monochrome icon',
      'Liquid glass blur, real-time refraction & scroll-folding capsule navbar',
      'Deployed Listen Together Go WebSocket server with millisecond NTP clock sync',
    ],
  },
];

export type FaqCategory = 'All' | 'Playback & Audio' | 'Lyrics' | 'Install & Safety' | 'Ecosystem';

export interface FaqItem {
  category: Exclude<FaqCategory, 'All'>;
  q: string;
  a: string;
}

export const FAQ_ITEMS: FaqItem[] = [
  {
    category: 'Install & Safety',
    q: 'Is Plonker free and open source?',
    a: 'Yes. Plonker is completely free with zero ads, released under GNU GPL-3.0. Every line of Kotlin, Compose, C++, Go, and Web source code lives openly on GitHub at a1b2d56/Plonker.',
  },
  {
    category: 'Install & Safety',
    q: 'Which APK file should I download for my phone?',
    a: 'Choose arm64-v8a for most modern Android phones. Pick Universal if you are unsure, armeabi-v7a for older 32-bit hardware, or x86_64 for compatible emulators and Chromebooks.',
  },
  {
    category: 'Install & Safety',
    q: 'Why does Android warn me when installing the APK?',
    a: 'Plonker distributes APKs through GitHub Releases. Android may ask you to allow installs from your browser or file manager. If Play Protect flags the file, cancel the installation and check the source.',
  },
  {
    category: 'Install & Safety',
    q: 'Is Plonker affiliated with YouTube or Google?',
    a: 'No. Plonker is an independent open-source project forked from BitChord and is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.',
  },
  {
    category: 'Playback & Audio',
    q: 'Do I need a special DAC to use the EQ or 8D Audio?',
    a: 'Not at all. The 7-band equalizer, AutoEQ headphone curves, JamesDSP processor, 8D spatial radar, and room reverb run entirely inside Plonker before audio reaches Android’s audio system—so wired headphones, Bluetooth earbuds, and phone speakers all benefit.',
  },
  {
    category: 'Playback & Audio',
    q: 'Can I play my own self-hosted music libraries?',
    a: 'Yes. Under Sources you can connect Jellyfin and Navidrome / Subsonic servers alongside local folders, WebDAV/SMB, Lossless & Hi-Res catalogues (Tidal, Monochrome, Qobuz, NetEase), and CSV/M3U playlist import & export.',
  },
  {
    category: 'Lyrics',
    q: 'Can I show Romanized pronunciation and translation at the same time?',
    a: 'Yes. Toggle both Romanize lyrics and Translate lyrics on together so each gets its own clean line beneath the original synced lyric. Both original and romanized lines follow word and syllable timing alongside local LRC, TTML, YRC, QRC, SRT, and WebVTT files.',
  },
  {
    category: 'Lyrics',
    q: 'Which lyric translation providers are supported?',
    a: 'Plonker supports bringing your own API keys for DeepL, OpenAI, Claude, or Gemini inside Settings to translate lyrics line-by-line right in the player, with full privacy and zero developer middleman.',
  },
  {
    category: 'Ecosystem',
    q: 'How does the Wear OS companion work?',
    a: 'The Wear OS app lets you change the volume with the crown or bezel, see Up Next, like tracks and choose an output. You can also stream music from your phone to the watch speaker.',
  },
  {
    category: 'Ecosystem',
    q: 'Can I host my own Listen Together party server?',
    a: 'Yes! The backend/ folder contains a lightweight, stateless Go WebSocket server with zero database required. Run it with go run . or Docker, then paste your server URL right into Listen Together settings inside the app.',
  },
  {
    category: 'Ecosystem',
    q: 'How does Android update to newer releases?',
    a: 'Plonker includes a built-in GitHub release checker (Settings → Updates) that downloads the matching ABI split APK in the background, shows an in-app changelog, and hands off straight to Android’s package installer.',
  },
  {
    category: 'Ecosystem',
    q: 'What projects is Plonker built on?',
    a: 'Plonker is forked from BitChord (by Kushagra Singh) under GPL-3.0, and thoughtfully builds upon Auris, Mochy-Music, LastWave, ArchiveTune, Echo Music, JamesDSP, AutoEq, Orchard/AutoMix, Mornye, SongRec/Vibra, and NewPipeExtractor.',
  },
];
