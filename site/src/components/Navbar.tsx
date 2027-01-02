import React, { useEffect, useState } from 'react';
import { AnimatePresence, motion, useScroll, useSpring } from 'framer-motion';
import { Download, Menu, Moon, Palette, Sun, X } from 'lucide-react';
import { GithubIcon } from './GithubIcon';
import { COLOURWAYS, REPO_URL } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';
import { PlonkerLogo } from './PlonkerLogo';

const NAV_SECTION_IDS = ['audio-lab', 'lyrics', 'whats-new', 'ecosystem', 'download', 'faq'] as const;

export const Navbar: React.FC<{ releaseTag: string }> = ({ releaseTag }) => {
  const navLinks = [
    { id: 'audio-lab', label: 'Audio Lab' },
    { id: 'lyrics', label: 'Lyrics' },
    { id: 'whats-new', label: releaseTag },
    { id: 'ecosystem', label: 'Ecosystem' },
    { id: 'download', label: 'Download' },
    { id: 'faq', label: 'FAQ' },
  ];
  const { isDark, toggleTheme, colourwayId, setColourwayId, colourway, dur } = useTheme();
  const [activeId, setActiveId] = useState<string>('');
  const [scrolled, setScrolled] = useState(false);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);

  const { scrollYProgress } = useScroll();
  const scaleX = useSpring(scrollYProgress, { stiffness: 200, damping: 32, restDelta: 0.001 });

  useEffect(() => {
    const onScroll = () => {
      setScrolled(window.scrollY > 40);
      const y = window.scrollY + 220;
      let current = '';
      for (const id of NAV_SECTION_IDS) {
        const el = document.getElementById(id);
        if (el && el.offsetTop <= y) current = id;
      }
      setActiveId(current);
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  useEffect(() => {
    const close = (e: MouseEvent) => {
      const target = e.target as HTMLElement;
      if (!target.closest('[data-palette-menu]')) {
        setPaletteOpen(false);
      }
      if (!target.closest('[data-mobile-menu]')) setMobileOpen(false);
    };
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setPaletteOpen(false);
        setMobileOpen(false);
      }
    };
    document.addEventListener('pointerdown', close);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('pointerdown', close);
      document.removeEventListener('keydown', onKey);
    };
  }, []);

  return (
    <>
      <header className="fixed inset-x-0 top-0 z-50 flex justify-center px-3 pt-3 sm:px-6 sm:pt-4">
        <motion.nav
          aria-label="Primary"
          initial={{ y: -24, opacity: 0 }}
          animate={{ y: 0, opacity: 1 }}
          transition={{ duration: dur(0.55), ease: [0.22, 1, 0.36, 1] }}
          className="relative flex w-full max-w-[1160px] items-center justify-between gap-2 overflow-visible rounded-full border px-3 py-2 backdrop-blur-xl sm:px-4"
          style={{
            background: 'var(--nav-bg)',
            borderColor: scrolled ? 'var(--border-strong)' : 'var(--border)',
            boxShadow: scrolled ? 'var(--shadow-card)' : 'none',
            transition: 'border-color 0.3s ease, box-shadow 0.3s ease, background-color 0.4s ease',
          }}
        >
          {/* Left: Brand */}
          <a
            href="#top"
            className="group flex shrink-0 items-center gap-1.5 rounded-full sm:gap-2.5 sm:pr-2"
            aria-label="Plonker home"
          >
            <motion.span
              whileHover={{ rotate: 180 }}
              transition={{ type: 'spring', stiffness: 220, damping: 18 }}
              className="inline-flex"
            >
              <PlonkerLogo size={30} />
            </motion.span>
            <span className="font-display hidden text-[17px] font-bold tracking-tight text-[var(--ink)] min-[360px]:inline">
              Plonker
            </span>
          </a>

          {/* Center: Links with shared layoutId indicator */}
          <div className="hidden items-center gap-0.5 lg:flex">
            {navLinks.map((item) => {
              const isActive = activeId === item.id;
              return (
                <a
                  key={item.id}
                  href={`#${item.id}`}
                  className={`relative whitespace-nowrap rounded-full px-3.5 py-1.5 text-[13px] font-medium transition-colors ${
                    isActive
                      ? 'text-[var(--ink)]'
                      : 'text-[var(--muted)] hover:text-[var(--ink)]'
                  }`}
                >
                  {isActive && (
                    <motion.span
                      layoutId="nav-active-pill"
                      transition={{ type: 'spring', stiffness: 380, damping: 32 }}
                      className="absolute inset-0 -z-10 rounded-full"
                      style={{ background: 'var(--surface-hover)' }}
                    />
                  )}
                  {item.label}
                </a>
              );
            })}
          </div>

          {/* Right: Colourway switcher, Theme, GitHub, CTA */}
          <div className="flex shrink-0 items-center gap-1.5">
            {/* Accent Colourway Popover */}
            <div className="sm:relative" data-palette-menu>
              <button
                type="button"
                onClick={() => setPaletteOpen((v) => !v)}
                aria-expanded={paletteOpen}
                aria-label={`Change colourway (current: ${colourway.label})`}
                className="flex h-8.5 w-8.5 items-center justify-center rounded-full border border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink-2)] transition hover:bg-[var(--surface-hover)] hover:text-[var(--ink)]"
              >
                <span
                  className="h-3.5 w-3.5 rounded-full ring-2 ring-black/20"
                  style={{ background: colourway.swatch }}
                />
              </button>

              <AnimatePresence>
                {paletteOpen && (
                  <motion.div
                    initial={{ opacity: 0, y: 10, scale: 0.94 }}
                    animate={{ opacity: 1, y: 0, scale: 1 }}
                    exit={{ opacity: 0, y: 6, scale: 0.94 }}
                    transition={{ duration: 0.18 }}
                    className="absolute right-2 top-[calc(100%+0.5rem)] w-56 rounded-2xl border border-[var(--border-strong)] p-3 sm:right-0 sm:top-12"
                    style={{ background: 'var(--bg-elev)', boxShadow: 'var(--shadow-lg)' }}
                  >
                    <div className="mb-2 flex items-center gap-1.5 px-1 text-[11px] font-medium uppercase tracking-wider text-[var(--muted)]">
                      <Palette className="h-3.5 w-3.5" />
                      Icon Colourway
                    </div>
                    <div className="grid grid-cols-3 gap-1.5">
                      {COLOURWAYS.map((c) => {
                        const selected = c.id === colourwayId;
                        return (
                          <button
                            key={c.id}
                            type="button"
                            onClick={() => {
                              setColourwayId(c.id);
                              setPaletteOpen(false);
                            }}
                            className={`flex flex-col items-center gap-1 rounded-xl border px-2 py-2 text-[11px] font-medium transition ${
                              selected
                                ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--ink)]'
                                : 'border-transparent bg-[var(--surface-soft)] text-[var(--ink-2)] hover:bg-[var(--surface-hover)]'
                            }`}
                          >
                            <PlonkerLogo size={24} colourwayId={c.id} />
                            <span>{c.label}</span>
                          </button>
                        );
                      })}
                    </div>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            {/* Dark / Light toggle */}
            <button
              type="button"
              onClick={toggleTheme}
              aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
              className="flex h-8.5 w-8.5 items-center justify-center rounded-full border border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink-2)] transition hover:bg-[var(--surface-hover)] hover:text-[var(--ink)]"
            >
              <AnimatePresence mode="wait" initial={false}>
                <motion.span
                  key={isDark ? 'sun' : 'moon'}
                  initial={{ rotate: -60, opacity: 0, scale: 0.7 }}
                  animate={{ rotate: 0, opacity: 1, scale: 1 }}
                  exit={{ rotate: 60, opacity: 0, scale: 0.7 }}
                  transition={{ duration: 0.2 }}
                  className="inline-flex"
                >
                  {isDark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
                </motion.span>
              </AnimatePresence>
            </button>

            <a
              href={REPO_URL}
              target="_blank"
              rel="noreferrer"
              aria-label="Plonker on GitHub"
              className="hidden h-8.5 w-8.5 items-center justify-center rounded-full border border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink-2)] transition hover:bg-[var(--surface-hover)] hover:text-[var(--ink)] sm:flex"
            >
              <GithubIcon className="h-4 w-4" />
            </a>

            <a
              href="#download"
              className="inline-flex items-center gap-1.5 rounded-full px-3.5 py-2 text-[13px] font-semibold transition hover:brightness-110 active:scale-95"
              style={{ background: 'var(--accent)', color: 'var(--accent-ink)' }}
            >
              <Download className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Get {releaseTag}</span>
              <span className="sm:hidden">APK</span>
            </a>

            <button
              type="button"
              onClick={() => setMobileOpen((v) => !v)}
              aria-expanded={mobileOpen}
              aria-label="Toggle navigation menu"
              data-mobile-menu
              className="flex h-8.5 w-8.5 items-center justify-center rounded-full border border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink)] lg:hidden"
            >
              {mobileOpen ? <X className="h-4 w-4" /> : <Menu className="h-4 w-4" />}
            </button>
          </div>

          {/* Seek-bar styled scroll progress hairline clipped along bottom */}
          <div className="pointer-events-none absolute inset-x-6 bottom-0 h-[2px] overflow-hidden rounded-full opacity-80">
            <motion.div
              className="h-full origin-left rounded-full"
              style={{ scaleX, background: 'var(--accent)' }}
            />
          </div>
        </motion.nav>
      </header>

      {/* Mobile Drawer */}
      <AnimatePresence>
        {mobileOpen && (
          <motion.div
            initial={{ opacity: 0, y: -12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -12 }}
            transition={{ duration: 0.22 }}
            data-mobile-menu
            className="fixed inset-x-3 top-20 z-40 max-h-[calc(100dvh-6rem)] overflow-y-auto rounded-3xl border border-[var(--border-strong)] p-4 backdrop-blur-2xl lg:hidden"
            style={{ background: 'var(--nav-bg)', boxShadow: 'var(--shadow-lg)' }}
          >
            <div className="flex flex-col gap-1">
              {navLinks.map((item) => (
                <a
                  key={item.id}
                  href={`#${item.id}`}
                  onClick={() => setMobileOpen(false)}
                  className="rounded-2xl px-4 py-2.5 text-[15px] font-medium text-[var(--ink)] transition hover:bg-[var(--surface-hover)]"
                >
                  {item.label}
                </a>
              ))}
              <a
                href={REPO_URL}
                target="_blank"
                rel="noreferrer"
                onClick={() => setMobileOpen(false)}
                className="mt-2 flex items-center gap-2 rounded-2xl border border-[var(--border)] px-4 py-2.5 text-[14px] font-medium text-[var(--ink-2)]"
              >
                <GithubIcon className="h-4 w-4" />
                View Source on GitHub
              </a>
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  );
};
