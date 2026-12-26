import React, { useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { Languages, Pause, Play, Sparkles, Type } from 'lucide-react';
import { LYRICS_SOURCES, MORE_LYRICS_SOURCES } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';
import { SpotlightCard } from './SpotlightCard';

interface DemoLine {
  time: number;
  jp: string;
  roma: string;
  en: string;
  words: string[];
}

// Original sample poetic lines created exclusively for this interactive preview
const DEMO_LINES: DemoLine[] = [
  {
    time: 0,
    jp: '夜の針がゆっくり回る',
    roma: 'yoru no hari ga yukkuri mawaru',
    en: 'The midnight needle slowly turns',
    words: ['夜の', '針が', 'ゆっくり', '回る'],
  },
  {
    time: 3.4,
    jp: 'ガラス越しの青い街灯',
    roma: 'garasu-goshi no aoi gaitou',
    en: 'Blue streetlights glowing through the glass',
    words: ['ガラス', '越しの', '青い', '街灯'],
  },
  {
    time: 6.8,
    jp: '君と聴いた静かなリフレイン',
    roma: 'kimi to kiita shizuka na rifurein',
    en: 'A quiet refrain we heard together',
    words: ['君と', '聴いた', '静かな', 'リフレイン'],
  },
  {
    time: 10.2,
    jp: '音の波が朝まで続く',
    roma: 'oto no nami ga asa made tsuzuku',
    en: 'Waves of sound carry on until dawn',
    words: ['音の', '波が', '朝まで', '続く'],
  },
];

const TOTAL_DUR = 13.6;

export const LyricsStage: React.FC = () => {
  const { dur, motionSpeed } = useTheme();
  const [playing, setPlaying] = useState(true);
  const [time, setTime] = useState(1.2);
  const [showRoma, setShowRoma] = useState(true);
  const [showTrans, setShowTrans] = useState(true);
  const [offsetMs, setOffsetMs] = useState(0);
  const [activeSource, setActiveSource] = useState(LYRICS_SOURCES[0].name);
  const [shotMode, setShotMode] = useState<'translated' | 'romanized'>('translated');
  const [showAllSources, setShowAllSources] = useState(false);

  useEffect(() => {
    if (!playing) return;
    const id = window.setInterval(() => {
      setTime((prev) => (prev + 0.08 * motionSpeed) % TOTAL_DUR);
    }, 80);
    return () => clearInterval(id);
  }, [playing, motionSpeed]);

  const adjustedTime = Math.max(0, Math.min(TOTAL_DUR - 0.01, time + offsetMs / 1000));
  const activeIdx = Math.min(
    DEMO_LINES.length - 1,
    DEMO_LINES.reduce((acc, line, i) => (adjustedTime >= line.time ? i : acc), 0),
  );

  // Progress within current line for word-by-word highlight
  const lineStart = DEMO_LINES[activeIdx].time;
  const lineNext = DEMO_LINES[activeIdx + 1]?.time ?? TOTAL_DUR;
  const lineProgress = Math.max(0, Math.min(1, (adjustedTime - lineStart) / (lineNext - lineStart)));

  const fmt = (sec: number) => {
    const s = Math.floor(sec);
    return `0:${s.toString().padStart(2, '0')}`;
  };

  return (
    <section id="lyrics" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-32">
      <div className="mx-auto max-w-[1180px]">
        <div className="mb-12 max-w-[680px]">
          <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
            <Languages className="h-3.5 w-3.5" />
            20 Lyrics Sources
          </div>
          <h2 className="font-display text-[clamp(2rem,4vw,3.35rem)] font-bold leading-[1.04] tracking-[-0.03em] text-[var(--ink)]">
            Read the original, pronunciation, and meaning{' '}
            <span className="font-serif-accent font-normal italic text-[var(--accent)]">
              together.
            </span>
          </h2>
          <p className="mt-4 text-[15.5px] leading-relaxed text-[var(--ink-2)]">
            Plonker v1.4 expands to 20 reorderable lyrics providers — adding LastWave Originals,
            Zarz-LRC, Deezer via PaxSenix, and direct QQ Music — and lets you stack Romanized and
            Translated lines simultaneously with fine timing offset.
          </p>
        </div>

        <div className="grid items-stretch gap-6 lg:grid-cols-[1.22fr_0.78fr]">
          {/* LEFT: Interactive Dual-Line Karaoke Stage */}
          <SpotlightCard className="flex flex-col justify-between p-6 sm:p-8">
            <div>
              {/* Toggle Bar */}
              <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setShowRoma((v) => !v)}
                    className={`inline-flex items-center gap-1.5 rounded-full border px-3.5 py-1.5 text-[12.5px] font-semibold transition ${
                      showRoma
                        ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--ink)]'
                        : 'border-[var(--border)] bg-[var(--surface-soft)] text-[var(--muted)]'
                    }`}
                  >
                    <Type className="h-3.5 w-3.5" />
                    Romanize
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowTrans((v) => !v)}
                    className={`inline-flex items-center gap-1.5 rounded-full border px-3.5 py-1.5 text-[12.5px] font-semibold transition ${
                      showTrans
                        ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--ink)]'
                        : 'border-[var(--border)] bg-[var(--surface-soft)] text-[var(--muted)]'
                    }`}
                  >
                    <Languages className="h-3.5 w-3.5" />
                    Translate
                  </button>
                </div>

                <span className="font-mono-tech inline-flex items-center gap-1.5 rounded-full border border-[var(--border)] bg-[var(--bg-elev)] px-3 py-1 text-[11px] text-[var(--ink-2)]">
                  <Sparkles className="h-3 w-3 text-[var(--accent)]" />
                  {activeSource}
                </span>
              </div>

              {/* Synced Lyric Lines */}
              <div className="relative flex min-h-[290px] flex-col justify-center gap-5 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-5 sm:p-7">
                {DEMO_LINES.map((line, i) => {
                  const isActive = i === activeIdx;
                  const isPast = i < activeIdx;

                  return (
                    <button
                      key={line.time}
                      type="button"
                      onClick={() => setTime(line.time + 0.05)}
                      className="group text-left transition"
                    >
                      <motion.div
                        animate={{
                          opacity: isActive ? 1 : isPast ? 0.42 : 0.28,
                          x: isActive ? 6 : 0,
                          scale: isActive ? 1.01 : 0.99,
                        }}
                        transition={{ duration: dur(0.35), ease: [0.22, 1, 0.36, 1] }}
                        className="origin-left"
                      >
                        <div className="font-display text-[20px] font-bold leading-snug tracking-tight sm:text-[24px]">
                          {line.words.map((w, wi) => {
                            const segStart = wi / line.words.length;
                            const lit = isActive && lineProgress >= segStart;
                            return (
                              <span
                                key={`${w}-${wi}`}
                                style={{
                                  color: lit ? 'var(--accent)' : 'var(--ink)',
                                  transition: 'color 0.22s ease',
                                }}
                              >
                                {w}
                              </span>
                            );
                          })}
                        </div>

                        <AnimatePresence initial={false}>
                          {showRoma && (
                            <motion.div
                              initial={{ opacity: 0, height: 0 }}
                              animate={{ opacity: 1, height: 'auto' }}
                              exit={{ opacity: 0, height: 0 }}
                              transition={{ duration: 0.22 }}
                              className="font-mono-tech overflow-hidden pt-1 text-[12px] text-[var(--ink-2)]"
                            >
                              {line.roma}
                            </motion.div>
                          )}
                        </AnimatePresence>

                        <AnimatePresence initial={false}>
                          {showTrans && (
                            <motion.div
                              initial={{ opacity: 0, height: 0 }}
                              animate={{ opacity: 1, height: 'auto' }}
                              exit={{ opacity: 0, height: 0 }}
                              transition={{ duration: 0.22 }}
                              className="overflow-hidden pt-0.5 text-[13.5px] font-medium text-[var(--muted)]"
                            >
                              {line.en}
                            </motion.div>
                          )}
                        </AnimatePresence>
                      </motion.div>
                    </button>
                  );
                })}
                <div className="font-mono-tech pt-1 text-[10.5px] text-[var(--muted)] opacity-75">
                  Original demo verse — tap any line to jump playback
                </div>
              </div>

              {/* Waveform Seek & Timing Offset */}
              <div className="mt-5 flex flex-col gap-4 rounded-2xl border border-[var(--border)] bg-[var(--surface-soft)] p-4 sm:flex-row sm:items-center sm:justify-between">
                <div className="flex flex-1 items-center gap-3">
                  <button
                    type="button"
                    onClick={() => setPlaying((p) => !p)}
                    aria-label={playing ? 'Pause lyric demo' : 'Play lyric demo'}
                    className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full transition hover:brightness-110 active:scale-95"
                    style={{ background: 'var(--accent)', color: 'var(--accent-ink)' }}
                  >
                    {playing ? (
                      <Pause className="h-4 w-4 fill-current" />
                    ) : (
                      <Play className="ml-0.5 h-4 w-4 fill-current" />
                    )}
                  </button>

                  <div className="flex flex-1 flex-col gap-1">
                    {/* Interactive Waveform Bars */}
                    <div
                      className="flex h-7 cursor-pointer items-center gap-[3px]"
                      onClick={(e) => {
                        const rect = e.currentTarget.getBoundingClientRect();
                        const ratio = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                        setTime(ratio * TOTAL_DUR);
                      }}
                    >
                      {Array.from({ length: 34 }).map((_, i) => {
                        const ratio = i / 33;
                        const activeBar = ratio <= time / TOTAL_DUR;
                        const h = 28 + Math.abs(Math.sin(i * 0.72 + 1.1)) * 72;
                        return (
                          <div
                            key={i}
                            className="flex-1 rounded-full transition-colors duration-150"
                            style={{
                              height: `${h}%`,
                              background: activeBar ? 'var(--accent)' : 'var(--border-strong)',
                            }}
                          />
                        );
                      })}
                    </div>
                    <div className="font-mono-tech flex justify-between text-[10.5px] text-[var(--muted)]">
                      <span>{fmt(time)}</span>
                      <span>Original sample · {fmt(TOTAL_DUR)}</span>
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-2.5 sm:border-l sm:border-[var(--border)] sm:pl-4">
                  <span className="font-mono-tech whitespace-nowrap text-[11px] text-[var(--muted)]">
                    Offset
                  </span>
                  <input
                    type="range"
                    min={-500}
                    max={500}
                    step={50}
                    value={offsetMs}
                    aria-label="Lyrics timing offset in milliseconds"
                    onChange={(e) => setOffsetMs(parseInt(e.target.value, 10))}
                    className="plonker-range w-24"
                  />
                  <span className="font-mono-tech w-14 text-right text-[11px] font-semibold text-[var(--accent)]">
                    {offsetMs > 0 ? `+${offsetMs}` : offsetMs}ms
                  </span>
                </div>
              </div>
            </div>

            {/* Source Pills */}
            <div className="mt-6">
              <div className="flex flex-wrap gap-1.5">
                {LYRICS_SOURCES.map((s) => {
                  const selected = activeSource === s.name;
                  return (
                    <button
                      key={s.name}
                      type="button"
                      onClick={() => setActiveSource(s.name)}
                      className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-[12px] font-medium transition ${
                        selected
                          ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--ink)]'
                          : 'border-[var(--border)] bg-[var(--bg-elev)] text-[var(--ink-2)] hover:border-[var(--border-strong)]'
                      }`}
                    >
                      <span>{s.name}</span>
                      {s.badge === 'New' && (
                        <span
                          className="font-mono-tech rounded-full px-1.5 py-0 text-[9.5px] font-bold uppercase"
                          style={{ background: 'var(--accent)', color: 'var(--accent-ink)' }}
                        >
                          v1.4
                        </span>
                      )}
                    </button>
                  );
                })}
                <button
                  type="button"
                  onClick={() => setShowAllSources((v) => !v)}
                  className="rounded-full border border-dashed border-[var(--border-strong)] px-3 py-1.5 text-[12px] font-medium text-[var(--muted)] transition hover:text-[var(--ink)]"
                >
                  {showAllSources ? 'Show fewer' : `+${MORE_LYRICS_SOURCES.length} more sources`}
                </button>
              </div>
              <AnimatePresence>
                {showAllSources && (
                  <motion.div
                    initial={{ opacity: 0, height: 0 }}
                    animate={{ opacity: 1, height: 'auto' }}
                    exit={{ opacity: 0, height: 0 }}
                    className="overflow-hidden"
                  >
                    <div className="mt-2.5 flex flex-wrap gap-1.5 pt-1">
                      {MORE_LYRICS_SOURCES.map((name) => (
                        <span
                          key={name}
                          className="font-mono-tech rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-2.5 py-1 text-[11px] text-[var(--muted)]"
                        >
                          {name}
                        </span>
                      ))}
                    </div>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          </SpotlightCard>

          {/* RIGHT: Real App Screenshot Switcher */}
          <SpotlightCard delay={0.1} className="flex flex-col items-center justify-between p-6">
            <div className="mb-4 flex w-full items-center justify-between">
              <span className="font-mono-tech text-[11px] uppercase tracking-wider text-[var(--muted)]">
                In the app
              </span>
              <div className="inline-flex rounded-full border border-[var(--border)] bg-[var(--bg-elev)] p-1">
                {(['translated', 'romanized'] as const).map((mode) => (
                  <button
                    key={mode}
                    type="button"
                    onClick={() => setShotMode(mode)}
                    className={`rounded-full px-3 py-1 text-[11.5px] font-semibold capitalize transition ${
                      shotMode === mode
                        ? 'bg-[var(--accent)] text-[var(--accent-ink)]'
                        : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                    }`}
                  >
                    {mode}
                  </button>
                ))}
              </div>
            </div>

            <div className="relative w-full max-w-[262px] overflow-hidden rounded-[34px] border border-[var(--border-strong)] bg-black shadow-2xl">
              <AnimatePresence mode="wait">
                <motion.img
                  key={shotMode}
                  src={
                    shotMode === 'translated'
                      ? './images/screens/lyrics-translated.jpg'
                      : './images/screens/lyrics-romanized.jpg'
                  }
                  alt={`Plonker ${shotMode} lyrics screenshot`}
                  initial={{ opacity: 0, scale: 1.04 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.98 }}
                  transition={{ duration: dur(0.32), ease: [0.22, 1, 0.36, 1] }}
                  className="block aspect-[9/19.5] w-full object-cover object-top"
                />
              </AnimatePresence>
            </div>

            <p className="mt-4 text-center text-[12.5px] text-[var(--muted)]">
              Real capture from Plonker on Android. Supports DeepL, OpenAI, Claude &amp; Gemini API
              keys.
            </p>
          </SpotlightCard>
        </div>
      </div>
    </section>
  );
};
