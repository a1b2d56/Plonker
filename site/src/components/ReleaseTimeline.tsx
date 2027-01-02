import React, { useRef, useState } from 'react';
import { AnimatePresence, motion, useScroll, useTransform } from 'framer-motion';
import { ArrowUpRight, ChevronDown, History } from 'lucide-react';
import { RELEASE_TIMELINE, REPO_URL } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';

export const ReleaseTimeline: React.FC = () => {
  const { dur } = useTheme();
  const [openTag, setOpenTag] = useState<string>('v1.5');
  const containerRef = useRef<HTMLDivElement | null>(null);
  const { scrollYProgress } = useScroll({
    target: containerRef,
    offset: ['start 75%', 'end 65%'],
  });
  const lineScaleY = useTransform(scrollYProgress, [0, 1], [0, 1]);

  return (
    <section id="releases" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-28">
      <div className="mx-auto max-w-[960px]">
        <div className="mb-12">
          <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
            <History className="h-3.5 w-3.5" />
            Ship Log
          </div>
          <h2 className="font-display text-[clamp(1.9rem,3.6vw,3rem)] font-bold leading-[1.06] tracking-[-0.03em] text-[var(--ink)]">
            Six releases shipped in seven weeks.
          </h2>
        </div>

        <div ref={containerRef} className="relative pl-8 sm:pl-11">
          {/* Background vertical line */}
          <div className="absolute bottom-4 left-[11px] top-4 w-[2px] rounded-full bg-[var(--border-strong)] sm:left-[15px]" />
          {/* Scroll-driven glowing progress line */}
          <motion.div
            style={{ scaleY: lineScaleY, background: 'var(--accent)' }}
            className="absolute bottom-4 left-[11px] top-4 w-[2px] origin-top rounded-full sm:left-[15px]"
          />

          <div className="space-y-4">
            {RELEASE_TIMELINE.map((entry) => {
              const isOpen = openTag === entry.tag;
              return (
                <div key={entry.tag} className="relative">
                  {/* Node dot */}
                  <span
                    className="absolute -left-[27px] top-6 h-3.5 w-3.5 rounded-full border-2 border-[var(--bg)] transition-transform sm:-left-[35px]"
                    style={{
                      background: isOpen || entry.latest ? 'var(--accent)' : 'var(--border-strong)',
                      transform: isOpen ? 'scale(1.25)' : 'scale(1)',
                    }}
                  />

                  <div className="spotlight-card overflow-hidden rounded-2xl">
                    <button
                      type="button"
                      onClick={() => setOpenTag(isOpen ? '' : entry.tag)}
                      className="flex w-full items-center justify-between gap-4 p-5 text-left"
                    >
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono-tech text-[13px] font-bold text-[var(--accent)]">
                            {entry.tag}
                          </span>
                          {entry.latest && (
                            <span
                              className="font-mono-tech rounded-full px-2 py-0.5 text-[10px] font-bold uppercase"
                              style={{ background: 'var(--accent)', color: 'var(--accent-ink)' }}
                            >
                              Latest
                            </span>
                          )}
                          <span className="font-mono-tech text-[11.5px] text-[var(--muted)]">
                            {entry.date}
                          </span>
                        </div>
                        <h3 className="font-display mt-1 text-[19px] font-bold text-[var(--ink)]">
                          {entry.name}
                        </h3>
                        <p className="mt-1 text-[13.5px] text-[var(--ink-2)]">{entry.summary}</p>
                      </div>

                      <ChevronDown
                        className={`h-5 w-5 shrink-0 text-[var(--muted)] transition-transform duration-300 ${
                          isOpen ? 'rotate-180 text-[var(--accent)]' : ''
                        }`}
                      />
                    </button>

                    <AnimatePresence initial={false}>
                      {isOpen && (
                        <motion.div
                          initial={{ opacity: 0, height: 0 }}
                          animate={{ opacity: 1, height: 'auto' }}
                          exit={{ opacity: 0, height: 0 }}
                          transition={{ duration: dur(0.28), ease: [0.22, 1, 0.36, 1] }}
                          className="overflow-hidden border-t border-[var(--border)]"
                        >
                          <div className="space-y-3 bg-[var(--bg-elev)] p-5">
                            <ul className="space-y-2 text-[13.5px] text-[var(--ink-2)]">
                              {entry.highlights.map((h) => (
                                <li key={h} className="flex gap-2.5">
                                  <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-[var(--accent)]" />
                                  <span>{h}</span>
                                </li>
                              ))}
                            </ul>
                            <a
                              href={`${REPO_URL}/releases/tag/${entry.tag}`}
                              target="_blank"
                              rel="noreferrer"
                              className="inline-flex items-center gap-1 text-[12.5px] font-semibold text-[var(--accent)] hover:underline"
                            >
                              View {entry.tag} on GitHub <ArrowUpRight className="h-3.5 w-3.5" />
                            </a>
                          </div>
                        </motion.div>
                      )}
                    </AnimatePresence>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
};
