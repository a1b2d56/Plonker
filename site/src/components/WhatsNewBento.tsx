import React, { useEffect, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import {
  Bookmark,
  Check,
  Cloud,
  Download,
  FileText,
  Gauge,
  Heart,
  Library,
  Palette,
  RefreshCw,
  Repeat,
  Server,
  Sparkles,
  Users,
} from 'lucide-react';
import { COLOURWAYS, DOCS_PRIVACY } from '../data/plonkerData';
import { useTheme, type MotionSpeed } from '../context/ThemeContext';
import { PlonkerLogo } from './PlonkerLogo';
import { SpotlightCard } from './SpotlightCard';

interface WhatsNewBentoProps {
  releaseTag: string;
}

const WIDGET_STYLES = ['Karaoke', 'Up Next', 'Classic', 'Turntable', 'Controls'] as const;
const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

const LOOP_SECTIONS = [
  { id: 'verse', label: 'A · Verse', startPct: 16, endPct: 44, range: '0:38 – 1:14' },
  { id: 'chorus', label: 'A-B · Chorus', startPct: 42, endPct: 72, range: '1:12 – 1:44' },
  { id: 'solo', label: 'B · Bridge', startPct: 68, endPct: 90, range: '2:04 – 2:38' },
] as const;

function makeCode() {
  return Array.from({ length: 6 }, () => CODE_CHARS[Math.floor(Math.random() * CODE_CHARS.length)]).join('');
}

export const WhatsNewBento: React.FC<WhatsNewBentoProps> = ({ releaseTag }) => {
  const { colourwayId, setColourwayId, colourway, motionSpeed, setMotionSpeed, ambientOn, toggleAmbient, dur } = useTheme();
  const [widgetStyle, setWidgetStyle] = useState<(typeof WIDGET_STYLES)[number]>('Karaoke');
  const [roomCode, setRoomCode] = useState('PLNK42');
  const [scrambling, setScrambling] = useState(false);
  const [dlProgress, setDlProgress] = useState(64);
  const [lyricTick, setLyricTick] = useState(0);
  const [wordStep, setWordStep] = useState(2);
  const [loopId, setLoopId] = useState<(typeof LOOP_SECTIONS)[number]['id']>('chorus');
  const [bpm, setBpm] = useState(120);
  const tapTimesRef = useRef<number[]>([]);
  const [offlineTab, setOfflineTab] = useState<'lyrics' | 'playlists' | 'filters'>('lyrics');

  const MINI_LYRICS = [
    ['The', 'needle', 'turns', 'in', 'silence'],
    ['Waves', 'echo', 'down', 'the', 'hallway'],
    ['Spin', 'the', 'midnight', 'vinyl', 'slow'],
  ];

  // Live micro-ticks for widgets
  useEffect(() => {
    const id = window.setInterval(() => {
      setDlProgress((p) => (p >= 98 ? 22 : p + 6));
    }, 1100);
    const id2 = window.setInterval(() => {
      setWordStep((w) => {
        if (w >= 4) {
          setLyricTick((t) => (t + 1) % MINI_LYRICS.length);
          return 0;
        }
        return w + 1;
      });
    }, 620);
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

  const handleTapTempo = () => {
    const now = performance.now();
    const recent = tapTimesRef.current.filter((t) => now - t < 2500);
    recent.push(now);
    tapTimesRef.current = recent.slice(-4);
    if (recent.length >= 2) {
      const diffs = recent.slice(1).map((t, i) => t - recent[i]);
      const avgMs = diffs.reduce((a, b) => a + b, 0) / diffs.length;
      const nextBpm = Math.max(70, Math.min(180, Math.round(60000 / avgMs)));
      setBpm(nextBpm);
    }
  };

  const activeLoop = LOOP_SECTIONS.find((s) => s.id === loopId) ?? LOOP_SECTIONS[1];
  const SPEEDS: MotionSpeed[] = [0.5, 1, 1.5, 2];

  return (
    <section id="whats-new" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-32">
      <div className="mx-auto max-w-[1180px]">
        <div className="mb-12 flex flex-col justify-between gap-4 md:flex-row md:items-end">
          <div>
            <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
              <Sparkles className="h-3.5 w-3.5" />
              New in {releaseTag} &amp; Signature Details
            </div>
            <h2 className="font-display max-w-[680px] text-[clamp(2rem,4vw,3.35rem)] font-bold leading-[1.04] tracking-[-0.03em] text-[var(--ink)]">
              Bookmarks, Karaoke widgets, lossless matching, and finer control.
            </h2>
          </div>
          <span className="font-mono-tech inline-flex w-fit items-center gap-1.5 rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-3.5 py-1.5 text-[12px] text-[var(--ink-2)]">
            Released Jan 1, 2027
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
                  Karaoke &amp; expandable player widgets.
                </h3>
                <p className="mt-1.5 max-w-[460px] text-[14px] text-[var(--ink-2)]">
                  Highlight words as they’re sung with the new Karaoke widget, expand player
                  widgets vertically, or jump into downloads and pinned playlists.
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
              {/* Karaoke Word-Synced Widget */}
              <div className="flex flex-col justify-between rounded-2xl border border-[var(--border-strong)] bg-[var(--bg-elev)] p-4">
                <div className="font-mono-tech flex items-center justify-between text-[10px] uppercase tracking-wider text-[var(--muted)]">
                  <span>Karaoke</span>
                  <span className="h-1.5 w-1.5 rounded-full bg-[var(--accent)]" />
                </div>
                <div className="my-4 min-h-[54px]">
                  <motion.div
                    key={lyricTick}
                    initial={{ opacity: 0, y: 6 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ duration: 0.3 }}
                    className="font-display flex flex-wrap gap-x-1.5 text-[16px] font-bold leading-snug"
                  >
                    {MINI_LYRICS[lyricTick].map((word, wi) => (
                      <span
                        key={`${word}-${wi}`}
                        style={{
                          color: wi <= wordStep ? 'var(--accent)' : 'var(--ink-2)',
                          transition: 'color 0.2s ease',
                        }}
                      >
                        {word}
                      </span>
                    ))}
                  </motion.div>
                </div>
                <div className="font-mono-tech text-[10px] text-[var(--accent)]">
                  Word-by-word · offset aware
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
                    Lossless · multi-part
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
                  {dlProgress}% · FLAC · Atmos · AAC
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
                      {widgetStyle === 'Karaoke'
                        ? 'Expandable lyric & player lines'
                        : widgetStyle === 'Up Next'
                        ? 'Next: Amber Horizon · 3:18'
                        : widgetStyle === 'Controls'
                        ? '◀  ⏸  ▶  Repeat: All'
                        : 'Classic 4×2 expandable deck'}
                    </div>
                  </div>
                )}

                <div className="font-mono-tech text-[10px] text-[var(--muted)]">
                  Grows vertically · Pinned first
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

          {/* 3. Bookmarks, A-B Repeat & BPM Speed (3 cols) */}
          <SpotlightCard hoverLift delay={0.08} className="flex flex-col justify-between p-6 sm:p-7 md:col-span-3">
            <div>
              <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                <Bookmark className="h-3.5 w-3.5" /> Player &amp; Queue · {releaseTag}
              </span>
              <h3 className="font-display mt-2 text-[22px] font-bold tracking-tight text-[var(--ink)]">
                A-B loops, bookmarks, and BPM speed control.
              </h3>
              <p className="mt-1.5 text-[13.5px] leading-relaxed text-[var(--ink-2)]">
                Save positions, loop A-B sections, set speed in BPM by tapping four times, search
                your queue, and stop playback after a set number of songs.
              </p>
            </div>

            <div className="my-5 space-y-3 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap gap-1.5">
                  {LOOP_SECTIONS.map((sec) => {
                    const active = sec.id === loopId;
                    return (
                      <button
                        key={sec.id}
                        type="button"
                        onClick={() => setLoopId(sec.id)}
                        className={`rounded-full border px-2.5 py-1 font-mono-tech text-[11px] font-semibold transition ${
                          active
                            ? 'border-[var(--accent)] bg-[var(--accent)] text-[var(--accent-ink)]'
                            : 'border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink-2)] hover:text-[var(--ink)]'
                        }`}
                      >
                        {sec.label}
                      </button>
                    );
                  })}
                </div>
                <span className="font-mono-tech text-[11px] text-[var(--accent)]">
                  {activeLoop.range}
                </span>
              </div>

              <div className="relative h-2.5 w-full overflow-hidden rounded-full bg-[var(--surface-hover)]">
                <motion.div
                  animate={{
                    left: `${activeLoop.startPct}%`,
                    width: `${activeLoop.endPct - activeLoop.startPct}%`,
                  }}
                  transition={{ type: 'spring', stiffness: 280, damping: 26 }}
                  className="absolute inset-y-0 rounded-full"
                  style={{ background: 'var(--accent)' }}
                />
              </div>

              <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleTapTempo}
                    className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-3 py-1 text-[11.5px] font-semibold text-[var(--ink)] transition active:scale-95 hover:bg-[var(--surface-hover)]"
                  >
                    <Repeat className="h-3 w-3 text-[var(--accent)]" />
                    Tap BPM (4×)
                  </button>
                  <span className="font-mono-tech text-[12px] font-bold text-[var(--accent)]">
                    {bpm} BPM · {(bpm / 120).toFixed(2)}×
                  </span>
                </div>
                <span className="font-mono-tech text-[10.5px] text-[var(--muted)]">
                  Queue Search · Play Next
                </span>
              </div>
            </div>

            <p className="font-mono-tech text-[11px] text-[var(--muted)]">
              Duplicate cleanup with undo · Pause &amp; resume song countdowns
            </p>
          </SpotlightCard>

          {/* 4. Animation Speed, Inter & Display Control (3 cols) */}
          <SpotlightCard hoverLift delay={0.1} className="flex flex-col justify-between p-6 sm:p-7 md:col-span-3">
            <div>
              <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                <Gauge className="h-3.5 w-3.5" /> Appearance · Motion &amp; Type
              </span>
              <h3 className="font-display mt-2 text-[22px] font-bold tracking-tight text-[var(--ink)]">
                Tune animation speed and scale independently.
              </h3>
              <p className="mt-1.5 text-[13.5px] leading-relaxed text-[var(--ink-2)]">
                Just like Plonker’s <span className="text-[var(--ink)] font-medium">Settings → Appearance</span>,
                pick spring speed, adjust text and display size separately, and customize per-swipe actions.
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
              Unified Inter variable font across phone, TV &amp; Wear OS
            </p>
          </SpotlightCard>

          {/* 5. Listen Together Party Server (3 cols) */}
          <SpotlightCard hoverLift delay={0.12} className="flex flex-col justify-between p-6 sm:p-7 md:col-span-3">
            <div className="flex items-start justify-between gap-4">
              <div>
                <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                  <Users className="h-3.5 w-3.5" /> Listen Together
                </span>
                <h3 className="font-display mt-2 text-[22px] font-bold tracking-tight text-[var(--ink)]">
                  Six-character room codes, synced to the millisecond.
                </h3>
              </div>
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

          {/* 6. Offline Libraries, CSV/M3U & Local Lyrics (3 cols) */}
          <SpotlightCard hoverLift delay={0.14} className="flex flex-col justify-between p-6 sm:p-7 md:col-span-3">
            <div>
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                  <FileText className="h-3.5 w-3.5" /> Offline &amp; Playlists
                </span>
                <div className="flex gap-1 rounded-full border border-[var(--border)] bg-[var(--bg-elev)] p-0.5">
                  {([
                    { id: 'lyrics', label: 'Local Lyrics' },
                    { id: 'playlists', label: 'CSV / M3U' },
                    { id: 'filters', label: 'Downloads' },
                  ] as const).map((t) => (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => setOfflineTab(t.id)}
                      className={`rounded-full px-2.5 py-1 text-[10.5px] font-semibold transition ${
                        offlineTab === t.id
                          ? 'bg-[var(--accent)] text-[var(--accent-ink)]'
                          : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                      }`}
                    >
                      {t.label}
                    </button>
                  ))}
                </div>
              </div>

              <h3 className="font-display mt-2.5 text-[22px] font-bold tracking-tight text-[var(--ink)]">
                {offlineTab === 'lyrics'
                  ? 'Six local subtitle & lyric formats.'
                  : offlineTab === 'playlists'
                  ? 'Move playlists across apps in seconds.'
                  : 'Format filters and tuned video cache.'}
              </h3>
            </div>

            <div className="my-5 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-4">
              {offlineTab === 'lyrics' && (
                <div className="space-y-3">
                  <div className="flex flex-wrap gap-1.5">
                    {['LRC', 'TTML', 'YRC', 'QRC', 'SRT', 'WebVTT', 'Embedded Tags'].map((fmt) => (
                      <span
                        key={fmt}
                        className="font-mono-tech rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-2.5 py-1 text-[11px] font-semibold text-[var(--ink)]"
                      >
                        {fmt}
                      </span>
                    ))}
                  </div>
                  <p className="text-[12.5px] text-[var(--ink-2)]">
                    Reads embedded tags and matching lyric files beside local songs even with online
                    lyrics providers turned off.
                  </p>
                </div>
              )}

              {offlineTab === 'playlists' && (
                <div className="space-y-3">
                  <div className="flex flex-wrap gap-1.5">
                    {['LastWave CSV', 'Spotify CSV', 'Standard M3U', 'Save / Share'].map((item) => (
                      <span
                        key={item}
                        className="font-mono-tech rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-2.5 py-1 text-[11px] font-semibold text-[var(--ink)]"
                      >
                        {item}
                      </span>
                    ))}
                  </div>
                  <p className="text-[12.5px] text-[var(--ink-2)]">
                    Import or export playlists straight from Library, rename or delete imports, and
                    remove individual duplicate entries.
                  </p>
                </div>
              )}

              {offlineTab === 'filters' && (
                <div className="space-y-3">
                  <div className="flex flex-wrap gap-1.5">
                    {['Lossless', 'Dolby Atmos', 'AAC', 'Opus', 'Folder Queue'].map((item) => (
                      <span
                        key={item}
                        className="font-mono-tech rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-2.5 py-1 text-[11px] font-semibold text-[var(--ink)]"
                      >
                        {item}
                      </span>
                    ))}
                  </div>
                  <p className="text-[12.5px] text-[var(--ink-2)]">
                    Filter downloaded songs by saved codec, skip lyric lookups on downloads, or cap
                    music video cache between 256 MB and 2 GB.
                  </p>
                </div>
              )}
            </div>

            <p className="font-mono-tech text-[11px] text-[var(--muted)]">
              Offline folders, Song Info play stats &amp; Android Auto device playlists
            </p>
          </SpotlightCard>

          {/* 7. Replay '26 (2 cols) */}
          <SpotlightCard hoverLift delay={0.16} className="group flex flex-col justify-between p-6 md:col-span-2">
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

          {/* 8. Lossless & Hi-Res, Day-Part Mixes & Home Servers (4 cols) */}
          <SpotlightCard hoverLift delay={0.18} className="flex flex-col justify-between p-6 sm:p-8 md:col-span-4">
            <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
              <div>
                <span className="font-mono-tech inline-flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--accent)]">
                  <Server className="h-3.5 w-3.5" /> Lossless, Sources &amp; Flow
                </span>
                <h3 className="font-display mt-2 text-[24px] font-bold tracking-tight text-[var(--ink)]">
                  Lossless matching, day-part mixes, and your home servers.
                </h3>
                <p className="mt-2 max-w-[560px] text-[14px] leading-relaxed text-[var(--ink-2)]">
                  <strong className="text-[var(--ink)]">Settings → Sources → Lossless &amp; Hi-Res</strong>{' '}
                  unites Tidal, Monochrome, Qobuz, and NetEase with mirror testers and fast parallel
                  Addons search, alongside time-of-day Home mixes, Jellyfin, and Navidrome / Subsonic.
                </p>
                <p id="google-drive" className="mt-3 max-w-[560px] scroll-mt-24 text-[14px] leading-relaxed text-[var(--ink-2)]">
                  Google Drive backup is off by default. If you enable it, Plonker saves settings
                  and listening history in its own hidden folder. It cannot access other Drive files.
                  {' '}<a href={`${DOCS_PRIVACY}#google-drive`} className="text-[var(--accent)] underline">Backup privacy details</a>
                </p>
              </div>
            </div>

            <div className="mt-6 grid grid-cols-2 gap-2.5 sm:grid-cols-4">
              {[
                { label: 'Lossless & Hi-Res', sub: 'Tidal · Qobuz · NetEase', icon: Sparkles },
                { label: 'Day-Part Mixes', sub: 'Morning to Late Night', icon: Library },
                { label: 'Home Servers', sub: 'Jellyfin · Navidrome · SMB', icon: Server },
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
