import React from 'react';
import { Disc3 } from 'lucide-react';
import { MARQUEE_ITEMS } from '../data/plonkerData';

export const MarqueeStrip: React.FC = () => {
  const repeated = [...MARQUEE_ITEMS, ...MARQUEE_ITEMS];

  return (
    <div
      className="marquee-wrap relative overflow-hidden border-y border-[var(--border)] py-4"
      style={{ background: 'var(--bg-elev)' }}
      aria-label="Plonker capabilities ticker"
    >
      <div
        className="pointer-events-none absolute inset-y-0 left-0 z-10 w-24"
        style={{ background: 'linear-gradient(to right, var(--bg-elev), transparent)' }}
      />
      <div
        className="pointer-events-none absolute inset-y-0 right-0 z-10 w-24"
        style={{ background: 'linear-gradient(to left, var(--bg-elev), transparent)' }}
      />
      <div className="marquee-track items-center gap-8">
        {repeated.map((label, idx) => (
          <div
            key={`${label}-${idx}`}
            className="flex shrink-0 items-center gap-8 whitespace-nowrap"
          >
            <span className="font-display text-[14.5px] font-medium tracking-tight text-[var(--ink-2)]">
              {label}
            </span>
            <Disc3 className="h-3.5 w-3.5 text-[var(--accent)] opacity-75" />
          </div>
        ))}
      </div>
    </div>
  );
};
