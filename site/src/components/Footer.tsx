import React, { useRef } from 'react';
import { motion, useScroll, useTransform } from 'framer-motion';
import { Download } from 'lucide-react';
import { GithubIcon } from './GithubIcon';
import {
  DOCS_PRIVACY,
  DOCS_TERMS,
  LICENSE_URL,
  RELEASES_PAGE,
  REPO_URL,
  type PlatformKey,
} from '../data/plonkerData';
import { PlonkerLogo } from './PlonkerLogo';

interface FooterProps {
  releaseTag: string;
  setPlatform: (platform: PlatformKey) => void;
}

export const Footer: React.FC<FooterProps> = ({ releaseTag, setPlatform }) => {
  const ref = useRef<HTMLElement | null>(null);
  const { scrollYProgress } = useScroll({
    target: ref,
    offset: ['start end', 'end end'],
  });
  const watermarkX = useTransform(scrollYProgress, [0, 1], [-40, 28]);

  return (
    <footer
      ref={ref}
      className="relative overflow-hidden border-t border-[var(--border)] px-5 pb-10 pt-20 sm:px-8 lg:px-12"
      style={{ background: 'var(--bg-elev)' }}
    >
      <div className="mx-auto max-w-[1180px]">
        <div className="grid gap-12 lg:grid-cols-[1.35fr_1fr_1fr_1fr]">
          {/* Brand */}
          <div>
            <a href="#top" className="inline-flex items-center gap-3">
              <PlonkerLogo size={36} spin />
              <span className="font-display text-[22px] font-bold tracking-tight text-[var(--ink)]">
                Plonker
              </span>
            </a>
            <p className="mt-4 max-w-[300px] text-[14px] leading-relaxed text-[var(--ink-2)]">
              Open-source YouTube Music client for Android, Android TV, Wear OS, and Web. Built
              with zero ads and native audio craft.
            </p>
            <div className="mt-6 flex flex-wrap gap-2.5">
              <a
                href="#download"
                className="inline-flex items-center gap-1.5 rounded-full px-4 py-2 text-[13px] font-semibold transition hover:brightness-110"
                style={{ background: 'var(--accent)', color: 'var(--accent-ink)' }}
              >
                <Download className="h-3.5 w-3.5" />
                Get {releaseTag}
              </a>
              <a
                href={REPO_URL}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-4 py-2 text-[13px] font-medium text-[var(--ink)] transition hover:bg-[var(--surface-hover)]"
              >
                <GithubIcon className="h-3.5 w-3.5" />
                GitHub
              </a>
            </div>
          </div>

          {/* Columns */}
          <div>
            <h4 className="font-mono-tech mb-4 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--muted)]">
              Download
            </h4>
            <ul className="space-y-2.5 text-[14px] text-[var(--ink-2)]">
              <li><a href="#download" onClick={() => setPlatform('phone')} className="hover:text-[var(--ink)]">Android Phone</a></li>
              <li><a href="#download" onClick={() => setPlatform('tv')} className="hover:text-[var(--ink)]">Android TV</a></li>
              <li><a href="#download" onClick={() => setPlatform('wear')} className="hover:text-[var(--ink)]">Wear OS Companion</a></li>
              <li><a href={RELEASES_PAGE} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Latest GitHub Release</a></li>
            </ul>
          </div>

          <div>
            <h4 className="font-mono-tech mb-4 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--muted)]">
              Project
            </h4>
            <ul className="space-y-2.5 text-[14px] text-[var(--ink-2)]">
              <li><a href={REPO_URL} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Source Code</a></li>
              <li><a href="#releases" className="hover:text-[var(--ink)]">Release Timeline</a></li>
              <li><a href={`${REPO_URL}/tree/main/backend`} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Listen Together Server</a></li>
              <li><a href={`${REPO_URL}/issues`} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Report an Issue</a></li>
            </ul>
          </div>

          <div>
            <h4 className="font-mono-tech mb-4 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--muted)]">
              Legal &amp; Credits
            </h4>
            <ul className="space-y-2.5 text-[14px] text-[var(--ink-2)]">
              <li><a href={DOCS_PRIVACY} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Privacy Policy</a></li>
              <li><a href={DOCS_TERMS} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Terms of Use</a></li>
              <li><a href={LICENSE_URL} target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">GNU GPL-3.0 License</a></li>
              <li><a href="https://github.com/kushagrasinghx/BitChord" target="_blank" rel="noreferrer" className="hover:text-[var(--ink)]">Upstream: BitChord</a></li>
            </ul>
          </div>
        </div>

        {/* Scroll-drifting giant watermark */}
        <motion.div
          style={{ x: watermarkX }}
          aria-hidden="true"
          className="font-display pointer-events-none select-none overflow-hidden py-8 text-center text-[clamp(4.5rem,17vw,14rem)] font-extrabold leading-[0.82] tracking-[-0.055em] text-[var(--ink)] opacity-[0.045]"
        >
          Plonker
        </motion.div>

        <div className="flex flex-col justify-between gap-3 border-t border-[var(--border)] pt-6 text-[12px] text-[var(--muted)] sm:flex-row sm:items-center">
          <p>
            Plonker is not affiliated with, endorsed by, or connected to YouTube or Google in any
            way.
          </p>
          <p className="font-mono-tech shrink-0">Forked from BitChord · GNU GPL-3.0</p>
        </div>
      </div>
    </footer>
  );
};
