import React, { useRef, useState } from 'react';
import {
  motion,
  useMotionValue,
  useScroll,
  useSpring,
  useTransform,
} from 'framer-motion';
import {
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  Download,
  Headphones,
  Layers,
  Sparkles,
  Tv,
  Watch,
} from 'lucide-react';
import { GithubIcon } from './GithubIcon';
import { REPO_URL, type ApkAssetInfo } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';
import { MagneticButton } from './MagneticButton';

interface HeroProps {
  releaseTag: string;
  arm64Asset: ApkAssetInfo;
  onJumpToPlatform: (p: 'phone' | 'tv' | 'wear') => void;
}

const DECK_SCREENS = [
  {
    src: './images/screens/home.jpg',
    label: 'Listen Now',
    sub: 'Replay ’26 & Top Picks',
  },
  {
    src: './images/screens/player.jpg',
    label: 'Now Playing',
    sub: 'Best Part & Glass Controls',
  },
  {
    src: './images/screens/lyrics-translated.jpg',
    label: 'Synced Lyrics',
    sub: 'Translation & Word Timing',
  },
];

export const Hero: React.FC<HeroProps> = ({ releaseTag, arm64Asset, onJumpToPlatform }) => {
  const { dur } = useTheme();
  const sectionRef = useRef<HTMLElement | null>(null);
  const [activeIdx, setActiveIdx] = useState(1);

  // Scroll-linked parallax & groove spin
  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start start', 'end start'],
  });
  const vinylRotate = useTransform(scrollYProgress, [0, 1], [0, 95]);
  const deckY = useTransform(scrollYProgress, [0, 1], [0, 64]);
  const copyY = useTransform(scrollYProgress, [0, 1], [0, -28]);

  // Mouse-tracking 3D tilt for phone deck
  const mx = useMotionValue(0);
  const my = useMotionValue(0);
  const rotY = useSpring(useTransform(mx, [-0.5, 0.5], [-10, 10]), { stiffness: 180, damping: 24 });
  const rotX = useSpring(useTransform(my, [-0.5, 0.5], [8, -8]), { stiffness: 180, damping: 24 });

  const handleMouseMove = (e: React.MouseEvent<HTMLDivElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    mx.set((e.clientX - rect.left) / rect.width - 0.5);
    my.set((e.clientY - rect.top) / rect.height - 0.5);
  };
  const handleMouseLeave = () => {
    mx.set(0);
    my.set(0);
  };

  const prev = () => setActiveIdx((i) => (i - 1 + DECK_SCREENS.length) % DECK_SCREENS.length);
  const next = () => setActiveIdx((i) => (i + 1) % DECK_SCREENS.length);

  const getSlot = (idx: number) => {
    const diff = (idx - activeIdx + DECK_SCREENS.length) % DECK_SCREENS.length;
    if (diff === 0) return 'center';
    if (diff === 1) return 'right';
    return 'left';
  };

  return (
    <section
      id="top"
      ref={sectionRef}
      className="groove-grid relative overflow-x-clip px-5 pb-20 pt-28 sm:px-8 sm:pt-32 lg:px-12 lg:pb-28 lg:pt-36"
    >
      {/* Subtle rotating vinyl groove SVG halo behind the right column */}
      <motion.svg
        style={{ rotate: vinylRotate }}
        viewBox="0 0 600 600"
        aria-hidden="true"
        className="pointer-events-none absolute -right-40 top-6 hidden h-[680px] w-[680px] opacity-30 lg:block"
      >
        {[120, 160, 200, 238, 272].map((r, i) => (
          <circle
            key={r}
            cx="300"
            cy="300"
            r={r}
            fill="none"
            stroke="var(--accent)"
            strokeWidth={i % 2 === 0 ? 1.2 : 0.6}
            strokeDasharray={i === 2 ? '16 12' : i === 4 ? '6 18' : undefined}
            opacity={0.45 - i * 0.06}
          />
        ))}
      </motion.svg>

      <div className="relative z-10 mx-auto grid max-w-[1180px] items-center gap-14 lg:grid-cols-[1.08fr_0.92fr] lg:gap-10">
        {/* Headline and downloads */}
        <motion.div style={{ y: copyY }} className="flex flex-col items-start">
          {/* Announcement badge */}
          <motion.a
            href="#whats-new"
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: dur(0.5), ease: [0.22, 1, 0.36, 1] }}
            className="group mb-7 inline-flex items-center gap-2.5 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] py-1.5 pl-1.5 pr-4 text-[13px] font-medium text-[var(--ink-2)] backdrop-blur-md transition hover:border-[var(--accent)] hover:text-[var(--ink)]"
          >
            <span
              className="font-mono-tech inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-semibold"
              style={{ background: 'var(--accent)', color: 'var(--accent-ink)' }}
            >
              <Sparkles className="h-3 w-3" />
              {releaseTag}
            </span>
            <span>Bookmarks, Karaoke widget &amp; Lossless matching</span>
            <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />
          </motion.a>

          <motion.h1
            initial={{ opacity: 0, y: 22 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: dur(0.62), delay: 0.06, ease: [0.22, 1, 0.36, 1] }}
            className="font-display text-[clamp(2.25rem,11.55vw,2.85rem)] font-bold leading-[0.98] tracking-[-0.035em] text-[var(--ink)] sm:text-[clamp(2.85rem,7.4vw_-_1rem,5.15rem)]"
          >
            Sound,{' '}
            <span
              className="font-serif-accent font-normal italic tracking-[-0.01em]"
              style={{ color: 'var(--accent)' }}
            >
              finely tuned
            </span>
            <br />
            for every screen.
          </motion.h1>

          <motion.p
            initial={{ opacity: 0, y: 18 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: dur(0.58), delay: 0.14, ease: [0.22, 1, 0.36, 1] }}
            className="mt-6 max-w-[540px] text-[16.5px] leading-[1.65] text-[var(--ink-2)] sm:text-[17.5px]"
          >
            Plonker is a free, open-source YouTube Music client for Android with liquid glass
            controls, 7-band AutoEQ &amp; JamesDSP, 8D spatial audio, dual-line synced lyrics, and
            real-time Listen Together rooms — plus Android TV, Wear OS, and Web companions.
          </motion.p>

          {/* CTA Buttons */}
          <motion.div
            initial={{ opacity: 0, y: 18 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: dur(0.58), delay: 0.22, ease: [0.22, 1, 0.36, 1] }}
            className="mt-8 flex flex-wrap items-center gap-3.5"
          >
            <MagneticButton
              href={arm64Asset.url}
              className="plonker-btn-primary group inline-flex items-center gap-2.5 rounded-full px-6 py-3.5 text-[15px] font-semibold transition"
              ariaLabel={`Download ${arm64Asset.fileName}`}
            >
              <Download className="h-4.5 w-4.5 transition-transform group-hover:-translate-y-0.5" />
              <span>Download APK</span>
              <span className="font-mono-tech rounded-full bg-black/15 px-2 py-0.5 text-[11px] font-medium">
                {arm64Asset.sizeMb} MB
              </span>
            </MagneticButton>

            <MagneticButton
              href={REPO_URL}
              target="_blank"
              rel="noreferrer"
              strength={0.14}
              className="inline-flex items-center gap-2 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-5 py-3.5 text-[15px] font-medium text-[var(--ink)] backdrop-blur-md transition hover:bg-[var(--surface-hover)]"
            >
              <GithubIcon className="h-4.5 w-4.5" />
              <span>Source Code</span>
            </MagneticButton>
          </motion.div>

          {/* Honest metadata + companion quick-jumps */}
          <motion.div
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: dur(0.55), delay: 0.3, ease: [0.22, 1, 0.36, 1] }}
            className="mt-7 flex flex-col gap-3"
          >
            <p className="font-mono-tech text-[12px] text-[var(--muted)]">
              {releaseTag} · Android 12+ · arm64-v8a · GNU GPL-3.0 · Zero ads
            </p>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => onJumpToPlatform('tv')}
                className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-3 py-1 text-[12px] font-medium text-[var(--ink-2)] transition hover:border-[var(--accent)] hover:text-[var(--ink)]"
              >
                <Tv className="h-3.5 w-3.5 text-[var(--accent)]" />
                Android TV
              </button>
              <button
                type="button"
                onClick={() => onJumpToPlatform('wear')}
                className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-3 py-1 text-[12px] font-medium text-[var(--ink-2)] transition hover:border-[var(--accent)] hover:text-[var(--ink)]"
              >
                <Watch className="h-3.5 w-3.5 text-[var(--accent)]" />
                Wear OS
              </button>
              <a
                href="#ecosystem"
                className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-3 py-1 text-[12px] font-medium text-[var(--ink-2)] transition hover:border-[var(--accent)] hover:text-[var(--ink)]"
              >
                <Layers className="h-3.5 w-3.5 text-[var(--accent)]" />
                Web &amp; Extension
              </a>
            </div>
          </motion.div>
        </motion.div>

        {/* RIGHT: Interactive 3D Tilted Phone Deck */}
        <motion.div
          style={{ y: deckY, perspective: 1200 }}
          onMouseMove={handleMouseMove}
          onMouseLeave={handleMouseLeave}
          initial={{ opacity: 0, scale: 0.92, y: 24 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          transition={{ duration: dur(0.75), delay: 0.14, ease: [0.22, 1, 0.36, 1] }}
          className="relative flex flex-col items-center justify-center"
        >
          {/* Glow orb behind phone stack */}
          <div
            aria-hidden="true"
            className="pointer-events-none absolute h-[340px] w-[340px] rounded-full blur-[90px] sm:h-[420px] sm:w-[420px]"
            style={{ background: 'var(--accent-glow)' }}
          />

          {/* Interactive 3D Stage */}
          <motion.div
            style={{ rotateX: rotX, rotateY: rotY, transformStyle: 'preserve-3d' }}
            className="relative h-[505px] w-full max-w-[440px] sm:h-[555px]"
          >
            {DECK_SCREENS.map((screen, idx) => {
              const slot = getSlot(idx);
              const isCenter = slot === 'center';
              const targetX = slot === 'left' ? -104 : slot === 'right' ? 104 : 0;
              const targetY = isCenter ? 0 : 28;
              const targetRot = slot === 'left' ? -11 : slot === 'right' ? 11 : 0;
              const targetScale = isCenter ? 1 : 0.84;
              const zIndex = isCenter ? 30 : slot === 'left' ? 15 : 16;

              return (
                <motion.button
                  key={screen.src}
                  type="button"
                  onClick={() => setActiveIdx(idx)}
                  aria-label={`Preview ${screen.label}`}
                  initial={false}
                  animate={{
                    x: targetX,
                    y: targetY,
                    rotate: targetRot,
                    scale: targetScale,
                    opacity: isCenter ? 1 : 0.68,
                  }}
                  whileHover={{
                    scale: isCenter ? 1.02 : 0.9,
                    opacity: 1,
                    y: isCenter ? -4 : 16,
                  }}
                  transition={{ type: 'spring', stiffness: 280, damping: 26 }}
                  style={{ zIndex }}
                  className="absolute left-1/2 top-2 -ml-[114px] w-[228px] cursor-pointer overflow-hidden rounded-[34px] border-2 bg-[#0d0c0b] shadow-2xl sm:-ml-[124px] sm:w-[248px]"
                >
                  <div
                    className="pointer-events-none absolute inset-0 rounded-[32px] ring-1 ring-inset ring-white/20"
                    style={{
                      borderColor: isCenter ? 'var(--accent)' : 'var(--border-strong)',
                    }}
                  />
                  <img
                    src={screen.src}
                    alt={screen.label}
                    width={1080}
                    height={2400}
                    className="block aspect-[9/19.5] w-full object-cover object-top"
                  />
                </motion.button>
              );
            })}

            {/* Floating acoustic pill chips around the phone stack */}
            <motion.div
              className="float-gentle pointer-events-none absolute -left-2 bottom-16 z-40 hidden items-center gap-2 rounded-2xl border border-[var(--border-strong)] px-3.5 py-2 backdrop-blur-xl sm:flex"
              style={{ background: 'var(--bg-glass)', boxShadow: 'var(--shadow-card)' }}
            >
              <span className="flex h-6 items-end gap-[2.5px]">
                {[0.9, 1.3, 0.75, 1.1].map((d, i) => (
                  <span
                    key={i}
                    className="eq-mini-bar w-[3px] rounded-full"
                    style={{
                      height: '16px',
                      background: 'var(--accent)',
                      ['--bar-dur' as string]: `${d}s`,
                      animationDelay: `${i * 0.12}s`,
                    }}
                  />
                ))}
              </span>
              <div className="text-left leading-tight">
                <div className="font-mono-tech text-[10px] uppercase tracking-wider text-[var(--muted)]">
                  Audio Lab
                </div>
                <div className="text-[12px] font-semibold text-[var(--ink)]">7-Band AutoEQ</div>
              </div>
            </motion.div>

            <motion.div
              className="float-gentle pointer-events-none absolute -right-1 top-12 z-40 hidden items-center gap-2 rounded-2xl border border-[var(--border-strong)] px-3.5 py-2 backdrop-blur-xl sm:flex"
              style={{
                background: 'var(--bg-glass)',
                boxShadow: 'var(--shadow-card)',
                animationDelay: '-2.2s',
              }}
            >
              <Headphones className="h-4 w-4 text-[var(--accent)]" />
              <div className="text-left leading-tight">
                <div className="font-mono-tech text-[10px] uppercase tracking-wider text-[var(--muted)]">
                  Spatial FX
                </div>
                <div className="text-[12px] font-semibold text-[var(--ink)]">8D · 0.08 Hz</div>
              </div>
            </motion.div>
          </motion.div>

          {/* Deck Controls */}
          <div className="mt-6 flex items-center gap-3 rounded-full border border-[var(--border)] bg-[var(--bg-card)] px-2.5 py-1.5 backdrop-blur-md">
            <button
              type="button"
              onClick={prev}
              aria-label="Previous screen"
              className="flex h-7 w-7 items-center justify-center rounded-full text-[var(--ink-2)] transition hover:bg-[var(--surface-hover)] hover:text-[var(--ink)]"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <div className="min-w-[155px] text-center">
              <div className="text-[12.5px] font-semibold text-[var(--ink)]">
                {DECK_SCREENS[activeIdx].label}
              </div>
              <div className="font-mono-tech text-[10.5px] text-[var(--muted)]">
                {DECK_SCREENS[activeIdx].sub}
              </div>
            </div>
            <button
              type="button"
              onClick={next}
              aria-label="Next screen"
              className="flex h-7 w-7 items-center justify-center rounded-full text-[var(--ink-2)] transition hover:bg-[var(--surface-hover)] hover:text-[var(--ink)]"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        </motion.div>
      </div>
    </section>
  );
};
