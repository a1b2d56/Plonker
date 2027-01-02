import React, { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { AnimatePresence, motion } from 'framer-motion';
import {
  ChevronLeft,
  ChevronRight,
  Globe,
  Maximize2,
  Pause,
  Play,
  SkipBack,
  SkipForward,
  Smartphone,
  Tv,
  Watch,
  X,
} from 'lucide-react';
import { SCREENSHOTS, type ScreenshotItem } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';
import { PlonkerLogo } from './PlonkerLogo';
import { SpotlightCard } from './SpotlightCard';

type EcoTab = 'phone' | 'tv' | 'wear' | 'web';

const TABS: { id: EcoTab; label: string; icon: React.FC<{ className?: string }> }[] = [
  { id: 'phone', label: 'Android Phone', icon: Smartphone },
  { id: 'tv', label: 'Android TV', icon: Tv },
  { id: 'wear', label: 'Wear OS', icon: Watch },
  { id: 'web', label: 'Web & Extension', icon: Globe },
];

interface EcosystemSectionProps {
  wearSizeMb: string;
}

export const EcosystemSection: React.FC<EcosystemSectionProps> = ({ wearSizeMb }) => {
  const { dur } = useTheme();
  const [tab, setTab] = useState<EcoTab>('phone');
  const [shotIdx, setShotIdx] = useState(0);
  const [lightboxIdx, setLightboxIdx] = useState<number | null>(null);
  const [watchPlaying, setWatchPlaying] = useState(true);

  const activeShot: ScreenshotItem = SCREENSHOTS[shotIdx];

  useEffect(() => {
    if (lightboxIdx === null) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setLightboxIdx(null);
      else if (e.key === 'ArrowLeft')
        setLightboxIdx((i) => (i === null ? 0 : (i - 1 + SCREENSHOTS.length) % SCREENSHOTS.length));
      else if (e.key === 'ArrowRight')
        setLightboxIdx((i) => (i === null ? 0 : (i + 1) % SCREENSHOTS.length));
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [lightboxIdx]);

  return (
    <section id="ecosystem" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-32">
      <div className="mx-auto max-w-[1180px]">
        <div className="mb-10 flex flex-col justify-between gap-6 lg:flex-row lg:items-end">
          <div className="min-w-0">
            <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
              <Globe className="h-3.5 w-3.5" />
              Four-Screen Ecosystem
            </div>
            <h2 className="font-display max-w-[600px] text-[clamp(2rem,3.6vw,3.1rem)] font-bold leading-[1.04] tracking-[-0.03em] text-[var(--ink)]">
              One open-source codebase. Phone, TV, watch, and browser.
            </h2>
          </div>

          {/* Platform Tabs */}
          <div className="flex shrink-0 flex-wrap gap-1 rounded-full border border-[var(--border)] bg-[var(--bg-card)] p-1.5 lg:flex-nowrap">
            {TABS.map((t) => {
              const Icon = t.icon;
              const active = tab === t.id;
              return (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => setTab(t.id)}
                  className={`relative inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-3 py-2 text-[12.5px] font-semibold transition ${
                    active ? 'text-[var(--accent-ink)]' : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                  }`}
                >
                  {active && (
                    <motion.span
                      layoutId="ecosystem-tab-pill"
                      transition={{ type: 'spring', stiffness: 360, damping: 30 }}
                      className="absolute inset-0 rounded-full"
                      style={{ background: 'var(--accent)' }}
                    />
                  )}
                  <Icon className="relative z-10 h-3.5 w-3.5" />
                  <span className="relative z-10">{t.label}</span>
                </button>
              );
            })}
          </div>
        </div>

        <SpotlightCard className="p-6 sm:p-8 lg:p-10">
          <AnimatePresence mode="wait">
            {tab === 'phone' && (
              <motion.div
                key="eco-phone"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28) }}
                className="grid items-center gap-8 lg:grid-cols-[0.82fr_1.18fr]"
              >
                {/* Big active phone frame */}
                <div className="flex flex-col items-center">
                  <button
                    type="button"
                    onClick={() => setLightboxIdx(shotIdx)}
                    className="group relative w-full max-w-[270px] overflow-hidden rounded-[36px] border border-[var(--border-strong)] bg-black shadow-2xl"
                    aria-label={`Zoom ${activeShot.title}`}
                  >
                    <AnimatePresence mode="wait">
                      <motion.img
                        key={activeShot.id}
                        src={activeShot.src}
                        alt={activeShot.title}
                        initial={{ opacity: 0, scale: 1.03 }}
                        animate={{ opacity: 1, scale: 1 }}
                        exit={{ opacity: 0, scale: 0.98 }}
                        transition={{ duration: 0.26 }}
                        className="block aspect-[9/19.5] w-full object-cover object-top"
                      />
                    </AnimatePresence>
                    <span className="absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded-full bg-black/60 text-white opacity-0 backdrop-blur-md transition group-hover:opacity-100">
                      <Maximize2 className="h-3.5 w-3.5" />
                    </span>
                  </button>
                </div>

                {/* Details + Instant Thumbnail Grid */}
                <div className="flex flex-col gap-6">
                  <div>
                    <span className="font-mono-tech rounded-full bg-[var(--accent-soft)] px-2.5 py-0.5 text-[10.5px] font-semibold uppercase tracking-wider text-[var(--accent)]">
                      {activeShot.tag} · {shotIdx + 1} / {SCREENSHOTS.length}
                    </span>
                    <h3 className="font-display mt-3 text-[28px] font-bold tracking-tight text-[var(--ink)]">
                      {activeShot.title}
                    </h3>
                    <p className="mt-2 max-w-[540px] text-[15px] leading-relaxed text-[var(--ink-2)]">
                      {activeShot.caption}
                    </p>
                  </div>

                  {/* Preloaded Thumbnail Strip */}
                  <div className="grid grid-cols-3 gap-2.5 sm:grid-cols-5">
                    {SCREENSHOTS.map((shot, i) => {
                      const active = i === shotIdx;
                      return (
                        <button
                          key={shot.id}
                          type="button"
                          onClick={() => setShotIdx(i)}
                          className={`group relative overflow-hidden rounded-xl border-2 transition ${
                            active
                              ? 'border-[var(--accent)] scale-[1.03]'
                              : 'border-[var(--border)] opacity-65 hover:opacity-100'
                          }`}
                        >
                          <img
                            src={shot.src}
                            alt={shot.title}
                            loading="eager"
                            decoding="async"
                            className="aspect-[9/16] w-full object-cover object-top"
                          />
                        </button>
                      );
                    })}
                  </div>

                  <div className="flex flex-wrap items-center gap-3">
                    <button
                      type="button"
                      onClick={() => setLightboxIdx(shotIdx)}
                      className="inline-flex items-center gap-2 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-4 py-2 text-[13px] font-semibold text-[var(--ink)] transition hover:bg-[var(--surface-hover)]"
                    >
                      <Maximize2 className="h-3.5 w-3.5" /> Inspect Fullscreen
                    </button>
                    <span className="font-mono-tech text-[11.5px] text-[var(--muted)]">
                      app/ · Android 12–17 (minSdk 31)
                    </span>
                  </div>
                </div>
              </motion.div>
            )}

            {tab === 'tv' && (
              <motion.div
                key="eco-tv"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28) }}
                className="grid items-center gap-8 lg:grid-cols-[1.2fr_0.8fr]"
              >
                {/* Animated Living-Room TV Mockup */}
                <div className="relative overflow-hidden rounded-3xl border-4 border-[#27221f] bg-[#0b0908] p-5 shadow-2xl sm:p-8">
                  <div
                    className="pointer-events-none absolute -right-12 -top-12 h-64 w-64 rounded-full blur-[70px]"
                    style={{ background: 'var(--accent-glow)' }}
                  />
                  <div className="relative z-10 flex items-center justify-between text-[12px] text-[var(--muted)]">
                    <div className="flex items-center gap-2">
                      <PlonkerLogo size={22} />
                      <span className="font-display font-bold text-white">Plonker TV</span>
                    </div>
                    <span className="font-mono-tech rounded-full border border-white/10 bg-white/5 px-2.5 py-0.5 text-[10.5px]">
                      120 Hz · Spatial Audio
                    </span>
                  </div>

                  <div className="relative z-10 mt-6 grid items-center gap-6 sm:grid-cols-[132px_1fr]">
                    <div className="flex aspect-square w-full items-center justify-center rounded-2xl border border-white/15 bg-gradient-to-br from-amber-500/30 via-stone-900 to-black p-4">
                      <PlonkerLogo size={68} spin />
                    </div>
                    <div>
                      <div className="font-mono-tech text-[10.5px] uppercase tracking-widest text-[var(--accent)]">
                        Now Playing · Living Room
                      </div>
                      <div className="font-display mt-1 text-[26px] font-bold text-white">
                        Full-screen synced lyrics
                      </div>
                      <p className="mt-2 text-[13.5px] text-white/65">
                        Remote-first Compose-for-TV interface with QR-code sign-in and automatic
                        display refresh-rate switching.
                      </p>
                      <div className="mt-4 h-1.5 w-full overflow-hidden rounded-full bg-white/15">
                        <motion.div
                          animate={{ width: ['18%', '82%', '18%'] }}
                          transition={{ duration: dur(10), repeat: Infinity, ease: 'linear' }}
                          className="h-full rounded-full"
                          style={{ background: 'var(--accent)' }}
                        />
                      </div>
                    </div>
                  </div>
                </div>

                <div>
                  <span className="font-mono-tech rounded-full bg-[var(--accent-soft)] px-2.5 py-0.5 text-[10.5px] font-semibold uppercase tracking-wider text-[var(--accent)]">
                    tv/ · Google TV &amp; Android TV
                  </span>
                  <h3 className="font-display mt-3 text-[28px] font-bold tracking-tight text-[var(--ink)]">
                    Built for the couch &amp; remote.
                  </h3>
                  <ul className="mt-4 space-y-2.5 text-[14.5px] text-[var(--ink-2)]">
                    <li>• D-pad friendly Home, Library, Search &amp; Settings</li>
                    <li>• Instant QR-code sign-in without typing passwords</li>
                    <li>• Full-screen synced lyrics, Sleep timer &amp; explicit badges</li>
                    <li>• Splits for arm64, armeabi-v7a, x86_64 &amp; Universal</li>
                  </ul>
                </div>
              </motion.div>
            )}

            {tab === 'wear' && (
              <motion.div
                key="eco-wear"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28) }}
                className="grid items-center gap-8 lg:grid-cols-2"
              >
                {/* Circular Watch Hardware Preview */}
                <div className="flex justify-center py-4">
                  <div className="relative flex h-[280px] w-[280px] items-center justify-center rounded-full border-[10px] border-[#262220] bg-[#0a0908] shadow-2xl">
                    {/* Rotating Bezel Progress Ring */}
                    <svg viewBox="0 0 260 260" className="absolute inset-0 h-full w-full -rotate-90">
                      <circle
                        cx="130"
                        cy="130"
                        r="116"
                        fill="none"
                        stroke="rgba(255,255,255,0.1)"
                        strokeWidth="6"
                      />
                      <motion.circle
                        cx="130"
                        cy="130"
                        r="116"
                        fill="none"
                        stroke="var(--accent)"
                        strokeWidth="6"
                        strokeLinecap="round"
                        strokeDasharray="729"
                        animate={{
                          strokeDashoffset: watchPlaying ? [520, 120, 520] : 380,
                        }}
                        transition={{ duration: dur(9), repeat: Infinity, ease: 'easeInOut' }}
                      />
                    </svg>

                    <div className="relative z-10 flex flex-col items-center gap-3 text-center">
                      <PlonkerLogo size={42} spin={watchPlaying} />
                      <div>
                        <div className="font-display text-[17px] font-bold text-white">
                          Watch Speaker
                        </div>
                        <div className="font-mono-tech text-[10.5px] text-white/60">
                          Crown volume · AOD
                        </div>
                      </div>
                      <div className="flex items-center gap-3">
                        <SkipBack className="h-4 w-4 text-white/70" />
                        <button
                          type="button"
                          onClick={() => setWatchPlaying((v) => !v)}
                          aria-label={watchPlaying ? 'Pause watch preview' : 'Play watch preview'}
                          className="flex h-10 w-10 items-center justify-center rounded-full text-black transition active:scale-95"
                          style={{ background: 'var(--accent)' }}
                        >
                          {watchPlaying ? (
                            <Pause className="h-4 w-4 fill-current" />
                          ) : (
                            <Play className="ml-0.5 h-4 w-4 fill-current" />
                          )}
                        </button>
                        <SkipForward className="h-4 w-4 text-white/70" />
                      </div>
                    </div>
                  </div>
                </div>

                <div>
                  <span className="font-mono-tech rounded-full bg-[var(--accent-soft)] px-2.5 py-0.5 text-[10.5px] font-semibold uppercase tracking-wider text-[var(--accent)]">
                    wearos/ · Just {wearSizeMb} MB
                  </span>
                  <h3 className="font-display mt-3 text-[28px] font-bold tracking-tight text-[var(--ink)]">
                    A remote — and a receiver on your wrist.
                  </h3>
                  <p className="mt-3 text-[15px] leading-relaxed text-[var(--ink-2)]">
                    Control your phone’s queue with crown or bezel volume, Love tracks, pick outputs,
                    or stream directly to <strong className="text-[var(--ink)]">This Watch</strong>{' '}
                    over the Wearable Data Layer without needing a separate login on the watch.
                  </p>
                  <p className="mt-3 text-[13px] text-[var(--muted)]">
                    Requires matching flavor and signing key between phone and watch builds (both
                    published together on GitHub Releases).
                  </p>
                </div>
              </motion.div>
            )}

            {tab === 'web' && (
              <motion.div
                key="eco-web"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28) }}
                className="grid items-center gap-8 lg:grid-cols-[1.15fr_0.85fr]"
              >
                {/* Browser Frame Mockup */}
                <div className="overflow-hidden rounded-2xl border border-[var(--border-strong)] bg-[#0f0c0b] shadow-2xl">
                  <div className="flex items-center gap-2 border-b border-white/10 bg-white/5 px-4 py-2.5">
                    <span className="h-2.5 w-2.5 rounded-full bg-rose-400/70" />
                    <span className="h-2.5 w-2.5 rounded-full bg-amber-400/70" />
                    <span className="h-2.5 w-2.5 rounded-full bg-emerald-400/70" />
                    <span className="font-mono-tech ml-3 rounded-full bg-black/40 px-3 py-0.5 text-[10.5px] text-white/60">
                      plonker-web · MV3 extension connected
                    </span>
                  </div>
                  <div className="grid gap-4 p-6 sm:grid-cols-[140px_1fr]">
                    <div className="space-y-2 text-[12px] text-white/60">
                      <div className="flex items-center gap-2 pb-2 font-display font-bold text-white">
                        <PlonkerLogo size={20} /> Plonker Web
                      </div>
                      <div className="rounded-lg bg-white/10 px-2.5 py-1.5 text-white">Listen Now</div>
                      <div className="px-2.5 py-1">Search</div>
                      <div className="px-2.5 py-1">Library</div>
                      <div className="px-2.5 py-1 text-[var(--accent)]">Extension ✓</div>
                    </div>
                    <div className="space-y-3">
                      <div className="rounded-xl border border-white/10 bg-gradient-to-br from-[var(--accent-soft)] to-transparent p-4">
                        <div className="font-mono-tech text-[10px] uppercase text-[var(--accent)]">
                          Chromium &amp; Firefox
                        </div>
                        <div className="font-display mt-1 text-[19px] font-bold text-white">
                          Direct + Page Relay transport
                        </div>
                      </div>
                      <div className="grid grid-cols-3 gap-2">
                        {['React 19', 'Vite + TW4', 'WXT MV3'].map((chip) => (
                          <div
                            key={chip}
                            className="font-mono-tech rounded-lg border border-white/10 bg-white/5 px-2 py-2 text-center text-[10.5px] text-white/75"
                          >
                            {chip}
                          </div>
                        ))}
                      </div>
                    </div>
                  </div>
                </div>

                <div>
                  <span className="font-mono-tech rounded-full bg-[var(--accent-soft)] px-2.5 py-0.5 text-[10.5px] font-semibold uppercase tracking-wider text-[var(--accent)]">
                    web/ · Player + Extension
                  </span>
                  <h3 className="font-display mt-3 text-[28px] font-bold tracking-tight text-[var(--ink)]">
                    Stream on desktop with a tiny companion extension.
                  </h3>
                  <p className="mt-3 text-[15px] leading-relaxed text-[var(--ink-2)]">
                    Built with Vite, React 19, TypeScript, Tailwind CSS v4, and a Manifest V3
                    extension for Chrome, Edge, Brave, and Firefox — wired directly into the same
                    Listen Together party backend.
                  </p>
                </div>
              </motion.div>
            )}
          </AnimatePresence>
        </SpotlightCard>
      </div>

      {/* Fullscreen Lightbox rendered via Portal above sticky navbar */}
      {typeof document !== 'undefined' &&
        createPortal(
          <AnimatePresence>
            {lightboxIdx !== null && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                exit={{ opacity: 0 }}
                onClick={() => setLightboxIdx(null)}
                role="dialog"
                aria-modal="true"
                aria-label={SCREENSHOTS[lightboxIdx].title}
                className="fixed inset-0 z-[120] flex items-center justify-center bg-black/90 p-4 backdrop-blur-xl"
              >
                <button
                  type="button"
                  aria-label="Close preview"
                  onClick={() => setLightboxIdx(null)}
                  className="absolute right-5 top-5 z-10 flex h-11 w-11 items-center justify-center rounded-full border border-white/25 bg-white/15 text-white transition hover:bg-white/25"
                >
                  <X className="h-5 w-5" />
                </button>

                <button
                  type="button"
                  aria-label="Previous screenshot"
                  onClick={(e) => {
                    e.stopPropagation();
                    setLightboxIdx((i) =>
                      i === null ? 0 : (i - 1 + SCREENSHOTS.length) % SCREENSHOTS.length,
                    );
                  }}
                  className="absolute left-4 z-10 flex h-11 w-11 items-center justify-center rounded-full border border-white/25 bg-white/15 text-white transition hover:bg-white/25"
                >
                  <ChevronLeft className="h-5 w-5" />
                </button>

                <motion.div
                  key={lightboxIdx}
                  initial={{ opacity: 0, scale: 0.94 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.94 }}
                  onClick={(e) => e.stopPropagation()}
                  className="flex max-h-[90vh] flex-col items-center gap-3 px-12"
                >
                  <img
                    src={SCREENSHOTS[lightboxIdx].src}
                    alt={SCREENSHOTS[lightboxIdx].title}
                    className="max-h-[76vh] w-auto rounded-[28px] border border-white/15 shadow-2xl"
                  />
                  <div className="text-center text-white">
                    <div className="font-display text-[17px] font-bold">
                      {SCREENSHOTS[lightboxIdx].title}
                    </div>
                    <div className="text-[13px] text-white/70">
                      {SCREENSHOTS[lightboxIdx].caption}
                    </div>
                  </div>
                </motion.div>

                <button
                  type="button"
                  aria-label="Next screenshot"
                  onClick={(e) => {
                    e.stopPropagation();
                    setLightboxIdx((i) => (i === null ? 0 : (i + 1) % SCREENSHOTS.length));
                  }}
                  className="absolute right-4 z-10 flex h-11 w-11 items-center justify-center rounded-full border border-white/25 bg-white/15 text-white transition hover:bg-white/25"
                >
                  <ChevronRight className="h-5 w-5" />
                </button>
              </motion.div>
            )}
          </AnimatePresence>,
          document.body,
        )}
    </section>
  );
};
