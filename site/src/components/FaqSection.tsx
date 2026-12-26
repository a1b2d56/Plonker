import React, { useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { HelpCircle, Plus } from 'lucide-react';
import { FAQ_ITEMS, type FaqCategory } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';

const CATEGORIES: FaqCategory[] = [
  'All',
  'Playback & Audio',
  'Lyrics',
  'Install & Safety',
  'Ecosystem',
];

export const FaqSection: React.FC = () => {
  const { dur } = useTheme();
  const [category, setCategory] = useState<FaqCategory>('All');
  const [openSet, setOpenSet] = useState<Record<string, boolean>>({
    'Is Plonker free and open source?': true,
  });

  const filtered =
    category === 'All' ? FAQ_ITEMS : FAQ_ITEMS.filter((item) => item.category === category);

  const toggle = (q: string) =>
    setOpenSet((prev) => ({
      ...prev,
      [q]: !prev[q],
    }));

  return (
    <section id="faq" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-28">
      <div className="mx-auto max-w-[920px]">
        <div className="mb-10 text-center">
          <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
            <HelpCircle className="h-3.5 w-3.5" />
            FAQ
          </div>
          <h2 className="font-display text-[clamp(2rem,4vw,3.25rem)] font-bold leading-[1.06] tracking-[-0.03em] text-[var(--ink)]">
            Clear answers, no fine print.
          </h2>

          <div className="mt-7 flex flex-wrap justify-center gap-1.5">
            {CATEGORIES.map((cat) => {
              const active = category === cat;
              return (
                <button
                  key={cat}
                  type="button"
                  onClick={() => setCategory(cat)}
                  className={`relative rounded-full px-3.5 py-1.5 text-[12.5px] font-semibold transition ${
                    active ? 'text-[var(--accent-ink)]' : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                  }`}
                >
                  {active && (
                    <motion.span
                      layoutId="faq-cat-pill"
                      transition={{ type: 'spring', stiffness: 380, damping: 30 }}
                      className="absolute inset-0 rounded-full"
                      style={{ background: 'var(--accent)' }}
                    />
                  )}
                  {!active && (
                    <span className="absolute inset-0 rounded-full border border-[var(--border)] bg-[var(--surface-soft)]" />
                  )}
                  <span className="relative z-10">{cat}</span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="spotlight-card divide-y divide-[var(--border)] rounded-3xl">
          {filtered.map((item) => {
            const isOpen = !!openSet[item.q];
            return (
              <div key={item.q}>
                <button
                  type="button"
                  onClick={() => toggle(item.q)}
                  aria-expanded={isOpen}
                  className="flex w-full items-center justify-between gap-4 px-6 py-5 text-left transition hover:bg-[var(--surface-soft)]"
                >
                  <div>
                    <span className="font-mono-tech mb-1 block text-[10px] uppercase tracking-wider text-[var(--muted)]">
                      {item.category}
                    </span>
                    <span className="font-display text-[16.5px] font-semibold text-[var(--ink)]">
                      {item.q}
                    </span>
                  </div>
                  <motion.span
                    animate={{ rotate: isOpen ? 45 : 0 }}
                    transition={{ duration: 0.2 }}
                    className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-[var(--border)] text-[var(--accent)]"
                  >
                    <Plus className="h-4 w-4" />
                  </motion.span>
                </button>

                <AnimatePresence initial={false}>
                  {isOpen && (
                    <motion.div
                      initial={{ opacity: 0, height: 0 }}
                      animate={{ opacity: 1, height: 'auto' }}
                      exit={{ opacity: 0, height: 0 }}
                      transition={{ duration: dur(0.24), ease: [0.22, 1, 0.36, 1] }}
                      className="overflow-hidden"
                    >
                      <p className="px-6 pb-5 text-[14.5px] leading-relaxed text-[var(--ink-2)]">
                        {item.a}
                      </p>
                    </motion.div>
                  )}
                </AnimatePresence>
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
};
