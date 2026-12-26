import React, { useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import {
  Check,
  Cloud,
  Download,
  Gauge,
  Heart,
  Library,
  Palette,
  RefreshCw,
  Server,
  Sparkles,
  Users,
} from 'lucide-react';
import { COLOURWAYS, DOCS_PRIVACY } from '../data/plonkerData';
import { useTheme, type MotionSpeed } from '../context/ThemeContext';
import { PlonkerLogo } from './PlonkerLogo';
import { SpotlightCard } from './SpotlightCard';

const WIDGET_STYLES = ['Up Next', 'Classic', 'Turntable', 'Controls'] as const;
const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function makeCode() {
  return Array.from({ length: 6 }, () => CODE_CHARS[Math.floor(Math.random() * CODE_CHARS.length)]).join('');
}

export const WhatsNewBento: React.FC = () => {
  const { colourwayId, setColourwayId, colourway, motionSpeed, setMotionSpeed, ambientOn, toggleAmbient, dur } = useTheme();
  const [widgetStyle, setWidgetStyle] = useState<(typeof WIDGET_STYLES)[number]>('Up Next');
  const [roomCode, setRoomCode] = useState('PLNK42');
  const [scrambling, setScrambling] = useState(false);
  const [dlProgress, setDlProgress] = useState(64);
  const [lyricTick, setLyricTick] = useState(0);

  const MINI_LYRICS = [
    ['The needle turns in silence', 'Streetlights blur to gold'],
    ['Waves echo down the hallway', 'Every note still holds'],
    ['Carry the warmth till morning', 'Spin the vinyl slow'],
  ];

  // Live micro-ticks for widgets
  useEffect(() => {
    const id = window.setInterval(() => {
      setDlProgress((p) => (p >= 98 ? 22 : p + 6));
    }, 1100);
    const id2 = window.setInterval(() => {
      setLyricTick((t) => (t + 1) % MINI_LYRICS.length);
    }, 2800);
    return () => {
      clearInterval(id);
      clearInterval(id2);
    };
  }, []);

  const shuffleRoom = () => {
    if (scrambling) return;
    setScrambling(true);
    let ticks = 0;
    const id = window.setInterval(() => {
      setRoomCode(makeCode());
      ticks += 1;
      if (ticks >= 7) {
        clearInterval(id);
        setScrambling(false);
      }
    }, 55);
  };

  const SPEEDS: MotionSpeed[] = [0.5, 1, 1.5, 2];

  return (
    <section id="whats-new" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-32">
      <div className="mx-auto max-w-[1180px]">
        <div className="mb-12 flex flex-col justify-between gap-4 md:flex-row md:items-end">
          <div>
            <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
              <Sparkles className="h-3.5 w-3.5" />
              New in v1.4 &amp; Signature Details
            </div>
            <h2 className="font-display max-w-[660px] text-[clamp(2rem,4vw,3.35rem)] font-bold leading-[1.04] tracking-[-0.03em] text-[var(--ink)]">
              Widgets, colourways, parties, and control in every corner.
            </h2>
          </div>
          <span className="font-mono-tech inline-flex w-fit items-center gap-1.5 rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-3.5 py-1.5 text-[12px] text-[var(--ink-2)]">
            Released Dec 25, 2026
          </span>
        </div>

        {/* BENTO GRID */}
        <div className="grid gap-5 md:grid-cols-6">
          {/* 1. Home Screen Widgets (4 cols) */}
          <SpotlightCard hoverLift className="flex flex-col justify-between p-6 sm:p-8 md:col-span-4">
            <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
              <div>
                <span className="font-mono-tech rounded-full bg-[var(--accent-soft)] px-2.5 py-0.5 text-[10.5px] font-semibold uppercase tracking-wider text-[var(--accent)]">
                  Home Screen
                </span>
                <h3 className="font-display mt-2.5 text-[24px] font-bold tracking-tight text-[var(--ink)]">
                  Live widgets built for your launcher.
                </h3>
                <p className="mt-1.5 max-w-[460px] text-[14px] text-[var(--ink-2)]">
                  Follow live lyrics, track your active download queue, jump into pinned playlists,
                  or pick between four 2×2 and 4×2 player styles.
                </p>
              </div>
              <div className="flex flex-wrap gap-1 rounded-full border border-[var(--border)] bg-[var(--bg-elev)] p-1">
                {WIDGET_STYLES.map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setWidgetStyle(st)}
                    className={`rounded-full px-3 py-1 text-[11.5px] font-semibold transition ${
                      widgetStyle === st
                        ? 'bg-[var(--accent)] text-[var(--accent-ink)]'
                        : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                    }`}
                  >
                    {st}
                  </button>
                ))}
              </div>
            </div>

            <div className="grid gap-3.5 sm:grid-cols-3">
              {/* Live Lyrics Widget */}
              <div className="flex flex-col justify-between rounded-2xl border border-[var(--border-strong)] bg-[var(--bg-elev)] p-4">
                <div className="font-mono-tech flex items-center justify-between text-[10px] uppercase tracking-wider text-[var(--muted)]">
                  <span>Live Lyrics</span>
                  <span className="h-1.5 w-1.5 rounded-full bg-[var(--accent)]" />
                </div>
                <div className="my-4 min-h-[54px]">
                  <motion.div
                    key={lyricTick}
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ duration: 0.35 }}
                  >
                    <div className="font-display text-[15px] font-bold leading-snug text-[var(--ink)]">
                      {MINI_LYRICS[lyricTick][0]}
                    </div>
                    <div className="mt-1 text-[12px] text-[var(--muted)]">
                      {MINI_LYRICS[lyricTick][1]}
                    </div>
                  </motion.div>
                </div>
                <div className="font-mono-tech text-[10px] text-[var(--accent)]">
                  Synced · offset aware
                </div>
              </div>

              {/* Download Queue Widget */}
              <div className="flex flex-col justify-between rounded-2xl border border-[var(--border-strong)] bg-[var(--bg-elev)] p-4">
                <div className="font-mono-tech flex items-center justify-between text-[10px] uppercase tracking-wider text-[var(--muted)]">
                  <span>Downloads</span>
                  <Download className="h-3.5 w-3.5 text-[var(--accent)]" />
                </div>
                <div className="my-3">
                  <div className="text-[13.5px] font-semibold text-[var(--ink)]">
                    Midnight Tape.flac
                  </div>
                  <div className="font-mono-tech mt-0.5 text-[11px] text-[var(--muted)]">
                    3 queued · multi-part
                  </div>
                  <div className="mt-3 h-2 overflow-hidden rounded-full bg-[var(--surface-hover)]">
                    <motion.div
                      animate={{ width: `${dlProgress}%` }}
                      transition={{ duration: 0.55, ease: 'easeOut' }}
                      className="h-full rounded-full"
                      style={{ background: 'var(--accent)' }}
                    />
                  </div>
                </div>
                <div className="font-mono-tech text-[10px] text-[var(--ink-2)]">
                  {dlProgress}% · tagged FLAC
                </div>
              </div>

              {/* Library Shortcuts + Active Player Style */}
              <div className="flex flex-col justify-between rounded-2xl border border-[var(--border-strong)] bg-[var(--bg-elev)] p-4">
                <div className="font-mono-tech flex items-center justify-between text-[10px] uppercase tracking-wider text-[var(--muted)]">
                  <span>{widgetStyle}</span>
                  <Library className="h-3.5 w-3.5 text-[var(--accent)]" />
                </div>

                {widgetStyle === 'Turntable' ? (
                  <div className="my-2 flex items-center gap-3">
                    <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full border-2 border-[var(--border-strong)] bg-black/70">
                      <PlonkerLogo size={26} spin />
                    </div>
                    <div className="min-w-0">
                      <div className="truncate text-[13px] font-semibold text-[var(--ink)]">
                        Late Analog
                      </div>
                      <div className="font-mono-tech text-[10px] text-[var(--muted)]">
                        33 RPM vinyl view
                      </div>
                    </div>
                  </div>
                ) : (
                  <div className="my-2 grid grid-cols-2 gap-1.5 text-[11px] font-medium">
                    <div className="flex items-center gap-1 rounded-lg bg-[var(--surface-soft)] px-2 py-1.5 text-[var(--ink-2)]">
                      <Heart className="h-3 w-3 text-[var(--accent)]" /> Liked
                    </div>
                    <div className="flex items-center gap-1 rounded-lg bg-[var(--surface-soft)] px-2 py-1.5 text-[var(--ink-2)]">
                      <Download className="h-3 w-3 text-[var(--accent)]" /> Offline
                    </div>
                    <div className="col-span-2 rounded-lg bg-[var(--accent-soft)] px-2 py-1.5 text-[var(--ink)]">
                      {widgetStyle === 'Up Next'
                        ? 'Next: Amber Horizon · 3:18'
                        : widgetStyle === 'Controls'
                        ? '◀  ⏸  ▶  Repeat: All'
                        : 'Classic 4×2 player deck'}
                    </div>
                  </div>
                )}

                <div className="font-mono-tech text-[10px] text-[var(--muted)]">
                  Pinned playlists first
                </div>
              </div>
            </div>
          </SpotlightCard>

          {/* 2. Six Icon Colourways (2 cols) */}
          <SpotlightCard hoverLift delay={0.06} className="flex flex-col justify-between p-6 md:col-span-2">
            <div>
              <div className="flex items-center justify-between">
                <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                  <Palette className="h-3.5 w-3.5" /> 6 Colourways
                </span>
                <span className="font-mono-tech text-[10.5px] text-[var(--muted)]">
                  Live theme
                </span>
              </div>
              <h3 className="font-display mt-2.5 text-[21px] font-bold tracking-tight text-[var(--ink)]">
                Try every icon colourway.
              </h3>
              <p className="mt-1 text-[13px] text-[var(--ink-2)]">
                Tap a swatch to re-skin both the app icon and this entire site.
              </p>
            </div>

            <div className="my-5 flex items-center gap-4">
              <motion.div
                key={colourwayId}
                initial={{ rotate: -25, scale: 0.85 }}
                animate={{ rotate: 0, scale: 1 }}
                transition={{ type: 'spring', stiffness: 320, damping: 20 }}
                className="rounded-2xl shadow-lg"
              >
                <PlonkerLogo size={64} />
              </motion.div>
              <div>
                <div className="font-display text-[17px] font-bold text-[var(--ink)]">
                  {colourway.label}
                </div>
                <div className="text-[12px] text-[var(--muted)]">{colourway.note}</div>
              </div>
            </div>

            <div className="grid grid-cols-6 gap-2">
              {COLOURWAYS.map((c) => {
                const active = c.id === colourwayId;
                return (
                  <button
                    key={c.id}
                    type="button"
                    onClick={() => setColourwayId(c.id)}
                    aria-label={`Apply ${c.label} colourway`}
                    title={c.label}
                    className={`relative flex aspect-square items-center justify-center rounded-full border-2 transition hover:scale-110 ${
                      active ? 'border-[var(--ink)] scale-105' : 'border-transparent'
                    }`}
                    style={{ background: c.swatch }}
                  >
                    {active && <Check className="h-3.5 w-3.5 text-black/80" />}
                  </button>
                );
              })}
            </div>
          </SpotlightCard>

          {/* 3. Listen Together Party Server (3 cols) */}
          <SpotlightCard hoverLift delay={0.08} className="flex flex-col justify-between p-6 sm:p-7 md:col-span-3">
            <div className="flex items-start justify-between gap-4">
              <div>
                <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                  <Users className="h-3.5 w-3.5" /> Listen Together
                </span>
                <h3 className="font-display mt-2 text-[22px] font-bold tracking-tight text-[var(--ink)]">
                  Six-character room codes, synced to the millisecond.
                </h3>
              </div>
              {/* Glowing acoustic orb echoing listen-together.jpg */}
              <div className="relative flex h-12 w-12 shrink-0 items-center justify-center">
                <span
                  className="absolute inset-0 rounded-full blur-md"
                  style={{ background: 'var(--accent)', opacity: 0.45 }}
                />
                <span
                  className="relative h-9 w-9 rounded-full border border-white/25"
                  style={{
                    background:
                      'radial-gradient(circle at 35% 30%, var(--accent), rgba(16,12,10,0.9) 75%)',
                  }}
                />
              </div>
            </div>

            <div className="my-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] px-4 py-3.5">
              <div>
                <div className="font-mono-tech text-[10px] uppercase tracking-widest text-[var(--muted)]">
                  Party Code
                </div>
                <div className="font-mono-tech text-[26px] font-bold tracking-[0.22em] text-[var(--ink)]">
                  {roomCode}
                </div>
              </div>
              <button
                type="button"
                onClick={shuffleRoom}
                className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-3.5 py-2 text-[12px] font-semibold text-[var(--ink)] transition hover:bg-[var(--surface-hover)]"
              >
                <RefreshCw className={`h-3.5 w-3.5 ${scrambling ? 'animate-spin' : ''}`} />
                New Code
              </button>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 text-[12px]">
              <div className="flex items-center gap-2">
                <div className="flex -space-x-2">
                  {['A', 'R', 'K', 'M', 'S'].map((initial, i) => (
                    <span
                      key={initial}
                      className="flex h-7 w-7 items-center justify-center rounded-full border-2 border-[var(--bg-card)] text-[10.5px] font-bold"
                      style={{
                        background: i === 0 ? 'var(--accent)' : 'var(--surface-hover)',
                        color: i === 0 ? 'var(--accent-ink)' : 'var(--ink)',
                      }}
                    >
                      {initial}
                    </span>
                  ))}
                </div>
                <span className="text-[var(--ink-2)]">Up to 5 listeners</span>
              </div>
              <span className="font-mono-tech rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-2.5 py-1 text-[11px] text-[var(--accent)]">
                Go + Docker · NTP sync
              </span>
            </div>
          </SpotlightCard>

          {/* 4. Animation Speed & Motion Control (3 cols) */}
          <SpotlightCard hoverLift delay={0.12} className="flex flex-col justify-between p-6 sm:p-7 md:col-span-3">
            <div>
              <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                <Gauge className="h-3.5 w-3.5" /> Appearance · Motion
              </span>
              <h3 className="font-display mt-2 text-[22px] font-bold tracking-tight text-[var(--ink)]">
                Tune the animation speed yourself.
              </h3>
              <p className="mt-1.5 text-[13.5px] leading-relaxed text-[var(--ink-2)]">
                Just like Plonker v1.4’s <span className="text-[var(--ink)] font-medium">Settings → Appearance</span>,
                change how snappy every spring, marquee, and radar loop runs on this page.
              </p>
            </div>

            <div className="my-5 flex flex-col gap-3">
              <div className="grid grid-cols-4 gap-1.5 rounded-full border border-[var(--border)] bg-[var(--bg-elev)] p-1.5">
                {SPEEDS.map((sp) => {
                  const active = motionSpeed === sp;
                  return (
                    <button
                      key={sp}
                      type="button"
                      onClick={() => setMotionSpeed(sp)}
                      className={`relative rounded-full py-2 font-mono-tech text-[12.5px] font-bold transition ${
                        active ? 'text-[var(--accent-ink)]' : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                      }`}
                    >
                      {active && (
                        <motion.span
                          layoutId="speed-knob-pill"
                          transition={{ type: 'spring', stiffness: 380, damping: 28 }}
                          className="absolute inset-0 rounded-full"
                          style={{ background: 'var(--accent)' }}
                        />
                      )}
                      <span className="relative z-10">{sp}×</span>
                    </button>
                  );
                })}
              </div>

              <div className="flex items-center justify-between rounded-2xl border border-[var(--border)] bg-[var(--surface-soft)] px-4 py-2.5">
                <span className="text-[13px] font-medium text-[var(--ink-2)]">
                  Ambient Floating Motes
                </span>
                <button
                  type="button"
                  onClick={toggleAmbient}
                  className={`rounded-full px-3 py-1 font-mono-tech text-[11px] font-bold transition ${
                    ambientOn
                      ? 'bg-[var(--accent)] text-[var(--accent-ink)]'
                      : 'bg-[var(--surface-hover)] text-[var(--muted)]'
                  }`}
                >
                  {ambientOn ? 'ON' : 'OFF'}
                </button>
              </div>
            </div>

            <p className="font-mono-tech text-[11px] text-[var(--muted)]">
              Respects OS reduce-motion automatically
            </p>
          </SpotlightCard>

          {/* 5. Replay '26 (2 cols) */}
          <SpotlightCard hoverLift delay={0.14} className="group flex flex-col justify-between p-6 md:col-span-2">
            <div>
              <span className="font-mono-tech text-[11px] uppercase tracking-wider text-[var(--accent)]">
                Replay ’26
              </span>
              <h3 className="font-display mt-2 text-[20px] font-bold tracking-tight text-[var(--ink)]">
                Your whole year in shareable cards.
              </h3>
            </div>
            <div className="relative mt-4 aspect-[4/3] overflow-hidden rounded-2xl border border-[var(--border-strong)] bg-black">
              <img
                src="./images/screens/replay.jpg"
                alt="Plonker Replay 26 screen"
                className="h-full w-full object-cover object-center transition duration-500 group-hover:scale-105"
              />
              <div className="absolute inset-x-3 top-3 flex gap-1">
                {[100, 100, 62, 0, 0].map((w, i) => (
                  <div key={i} className="h-[2.5px] flex-1 overflow-hidden rounded-full bg-white/30">
                    <div className="h-full rounded-full bg-white" style={{ width: `${w}%` }} />
                  </div>
                ))}
              </div>
            </div>
          </SpotlightCard>

          {/* 6. Flow & Personal Media Servers (4 cols) */}
          <SpotlightCard hoverLift delay={0.16} className="flex flex-col justify-between p-6 sm:p-8 md:col-span-4">
            <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
              <div>
                <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                  <Server className="h-3.5 w-3.5" /> Sources &amp; Flow
                </span>
                <h3 className="font-display mt-2 text-[24px] font-bold tracking-tight text-[var(--ink)]">
                  One library across YouTube, Tidal, and your home server.
                </h3>
                <p className="mt-2 max-w-[540px] text-[14px] leading-relaxed text-[var(--ink-2)]">
                  Connect Jellyfin, Navidrome / Subsonic, WebDAV, or SMB for lossless FLAC
                  streaming. Sync Spotify &amp; Tidal libraries or tune endless
                  {' '}<strong className="text-[var(--ink)]">Flow</strong> mixes.
                </p>
                <p id="google-drive" className="mt-3 max-w-[540px] scroll-mt-24 text-[14px] leading-relaxed text-[var(--ink-2)]">
                  Google Drive backup is off by default. If you enable it, Plonker saves settings
                  and listening history in its own hidden folder. It cannot access other Drive files.
                  {' '}<a href={`${DOCS_PRIVACY}#google-drive`} className="text-[var(--accent)] underline">Backup privacy details</a>
                </p>
              </div>
            </div>

            <div className="mt-6 grid grid-cols-2 gap-2.5 sm:grid-cols-4">
              {[
                { label: 'Jellyfin', sub: 'Lossless FLAC', icon: Server },
                { label: 'Navidrome', sub: 'Subsonic API', icon: Server },
                { label: 'Tidal & Spotify', sub: 'Library Sync', icon: Sparkles },
                { label: 'Google Drive', sub: 'Replay Backup', icon: Cloud },
              ].map((item) => {
                const Icon = item.icon;
                return (
                  <motion.div
                    key={item.label}
                    whileHover={{ y: -3 }}
                    transition={{ duration: dur(0.2) }}
                    className="rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-3.5"
                  >
                    <Icon className="mb-2 h-4 w-4 text-[var(--accent)]" />
                    <div className="text-[13.5px] font-semibold text-[var(--ink)]">{item.label}</div>
                    <div className="font-mono-tech text-[10.5px] text-[var(--muted)]">{item.sub}</div>
                  </motion.div>
                );
              })}
            </div>
          </SpotlightCard>
        </div>
      </div>
    </section>
  );
};
