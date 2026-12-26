import React, { useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Activity,
  Cpu,
  Headphones,
  Radio,
  RotateCcw,
  Sliders,
  Volume2,
  VolumeX,
  Waves,
} from 'lucide-react';
import {
  AUTOEQ_PROFILES,
  EQ_BANDS,
  EQ_FREQS,
  EQ_PRESETS,
  PIPELINE_NODES,
} from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';
import { SpotlightCard } from './SpotlightCard';

type LabTab = 'eq' | 'spatial' | 'pipeline';
type SpatialMode = 'chill' | 'balanced' | 'extreme';

const SPATIAL_PRESETS: Record<SpatialMode, { speed: number; depth: number; reverb: string }> = {
  chill: { speed: 0.08, depth: 45, reverb: 'Small Room' },
  balanced: { speed: 0.16, depth: 68, reverb: 'Hall' },
  extreme: { speed: 0.3, depth: 92, reverb: 'Cathedral' },
};

function buildSmoothCurve(points: { x: number; y: number }[]) {
  if (points.length === 0) return '';
  let d = `M ${points[0].x} ${points[0].y}`;
  for (let i = 0; i < points.length - 1; i++) {
    const p0 = points[i];
    const p1 = points[i + 1];
    const cx = (p0.x + p1.x) / 2;
    d += ` C ${cx} ${p0.y}, ${cx} ${p1.y}, ${p1.x} ${p1.y}`;
  }
  return d;
}

export const AudioLab: React.FC = () => {
  const { dur, motionSpeed } = useTheme();
  const [tab, setTab] = useState<LabTab>('eq');

  // EQ State
  const [preset, setPreset] = useState<string>('Rock');
  const [bands, setBands] = useState<number[]>([...EQ_PRESETS.Rock]);
  const [eqMode, setEqMode] = useState<'dynamic' | 'manual'>('manual');
  const [autoEqKey, setAutoEqKey] = useState<string>('xm5');

  // 8D Spatial Radar State
  const [spatialMode, setSpatialMode] = useState<SpatialMode>('chill');
  const [speedHz, setSpeedHz] = useState<number>(0.08);
  const [depthPct, setDepthPct] = useState<number>(45);
  const [reverb, setReverb] = useState<string>('Small Room');
  const [angle, setAngle] = useState<number>(-Math.PI / 2 + 0.5);

  // Pipeline State
  const [selectedStage, setSelectedStage] = useState<string>(PIPELINE_NODES[3].id);

  // Optional gentle Web Audio preview (OFF by default, zero copyright assets)
  const [audioOn, setAudioOn] = useState(false);
  const audioRef = useRef<{
    ctx: AudioContext;
    filters: BiquadFilterNode[];
    panner: StereoPannerNode;
    master: GainNode;
    interval: number;
  } | null>(null);

  const combinedBands = useMemo(() => {
    const curve = AUTOEQ_PROFILES[autoEqKey]?.curve ?? [0, 0, 0, 0, 0, 0, 0];
    return bands.map((v, i) => Math.max(-8, Math.min(8, Number((v + curve[i] * 0.65).toFixed(1)))));
  }, [bands, autoEqKey]);

  // Animate 8D orbiting source beacon
  useEffect(() => {
    let raf = 0;
    let last = performance.now();
    const step = (now: number) => {
      const dt = Math.min(0.05, (now - last) / 1000);
      last = now;
      setAngle((prev) => prev + dt * speedHz * Math.PI * 2 * motionSpeed);
      raf = requestAnimationFrame(step);
    };
    raf = requestAnimationFrame(step);
    return () => cancelAnimationFrame(raf);
  }, [speedHz, motionSpeed]);

  // Sync Web Audio filters & panner if enabled
  useEffect(() => {
    const engine = audioRef.current;
    if (!engine) return;
    combinedBands.forEach((db, i) => {
      engine.filters[i]?.gain.setTargetAtTime(db * 1.15, engine.ctx.currentTime, 0.06);
    });
  }, [combinedBands]);

  useEffect(() => {
    const engine = audioRef.current;
    if (!engine) return;
    const pan = tab === 'spatial' ? Math.sin(angle) * (depthPct / 100) * 0.85 : 0;
    engine.panner.pan.setTargetAtTime(pan, engine.ctx.currentTime, 0.08);
  }, [angle, tab, depthPct]);

  useEffect(() => {
    return () => {
      if (audioRef.current) {
        clearInterval(audioRef.current.interval);
        audioRef.current.ctx.close().catch(() => {});
        audioRef.current = null;
      }
    };
  }, []);

  const toggleAudioPreview = () => {
    if (audioOn && audioRef.current) {
      clearInterval(audioRef.current.interval);
      audioRef.current.ctx.close().catch(() => {});
      audioRef.current = null;
      setAudioOn(false);
      return;
    }

    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      const ctx = new AudioCtx();
      const master = ctx.createGain();
      master.gain.value = 0.08;
      const panner = ctx.createStereoPanner();
      const filters = EQ_FREQS.map((freq, idx) => {
        const f = ctx.createBiquadFilter();
        f.type = idx === 0 ? 'lowshelf' : idx === EQ_FREQS.length - 1 ? 'highshelf' : 'peaking';
        f.frequency.value = freq;
        f.Q.value = 1.2;
        f.gain.value = combinedBands[idx] * 1.15;
        return f;
      });
      for (let i = 0; i < filters.length - 1; i++) {
        filters[i].connect(filters[i + 1]);
      }
      filters[filters.length - 1].connect(panner);
      panner.connect(master);
      master.connect(ctx.destination);

      // Gentle ambient chord pad loop (original synthesized warm Rhodes-like tones)
      const chords = [
        [220, 261.63, 329.63, 392.0], // Am7
        [174.61, 220, 261.63, 329.63], // Fmaj7
        [196.0, 246.94, 293.66, 392.0], // G
        [164.81, 196.0, 246.94, 329.63], // Em7
      ];
      let chordIdx = 0;
      const playChord = () => {
        const notes = chords[chordIdx % chords.length];
        chordIdx += 1;
        const now = ctx.currentTime;
        notes.forEach((hz, i) => {
          const osc = ctx.createOscillator();
          const gain = ctx.createGain();
          osc.type = i === 0 ? 'triangle' : 'sine';
          osc.frequency.setValueAtTime(hz, now);
          gain.gain.setValueAtTime(0.001, now);
          gain.gain.linearRampToValueAtTime(i === 0 ? 0.22 : 0.14, now + 0.35);
          gain.gain.exponentialRampToValueAtTime(0.001, now + 2.3);
          osc.connect(gain);
          gain.connect(filters[0]);
          osc.start(now);
          osc.stop(now + 2.4);
        });
      };
      playChord();
      const interval = window.setInterval(playChord, 2500);
      audioRef.current = { ctx, filters, panner, master, interval };
      setAudioOn(true);
    } catch {
      setAudioOn(false);
    }
  };

  // Frequency response SVG curve math
  const svgW = 680;
  const svgH = 190;
  const padX = 28;
  const padY = 22;
  const points = combinedBands.map((db, i) => ({
    x: padX + (i / (EQ_BANDS.length - 1)) * (svgW - padX * 2),
    y: svgH / 2 - (db / 8) * (svgH / 2 - padY),
  }));
  const curvePath = buildSmoothCurve(points);
  const fillPath = `${curvePath} L ${points[points.length - 1].x} ${svgH} L ${points[0].x} ${svgH} Z`;

  // Spatial radar coordinates
  const radarRadius = 92 * (0.45 + (depthPct / 100) * 0.55);
  const orbX = Math.cos(angle) * radarRadius;
  const orbY = Math.sin(angle) * radarRadius;

  const activeStage = PIPELINE_NODES.find((n) => n.id === selectedStage) ?? PIPELINE_NODES[0];

  return (
    <section id="audio-lab" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-32">
      <div className="mx-auto max-w-[1180px]">
        {/* Section Header */}
        <div className="mb-12 flex flex-col justify-between gap-6 md:flex-row md:items-end">
          <div>
            <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
              <Sliders className="h-3.5 w-3.5" />
              Audio Lab
            </div>
            <h2 className="font-display max-w-[640px] text-[clamp(2rem,4vw,3.35rem)] font-bold leading-[1.04] tracking-[-0.03em] text-[var(--ink)]">
              Shape the sound before it leaves Plonker.
            </h2>
            <p className="mt-4 max-w-[560px] text-[15.5px] leading-relaxed text-[var(--ink-2)]">
              Drag the real 7-band curve, spin the 8D acoustic radar, or inspect every stage of
              Plonker’s native C++ and JamesDSP pipeline.
            </p>
          </div>

          <button
            type="button"
            onClick={toggleAudioPreview}
            className={`inline-flex shrink-0 items-center gap-2 rounded-full border px-4 py-2.5 text-[13px] font-semibold transition ${
              audioOn
                ? 'border-[var(--accent)] bg-[var(--accent)] text-[var(--accent-ink)]'
                : 'border-[var(--border-strong)] bg-[var(--surface-soft)] text-[var(--ink)] hover:bg-[var(--surface-hover)]'
            }`}
          >
            {audioOn ? <Volume2 className="h-4 w-4" /> : <VolumeX className="h-4 w-4" />}
            {audioOn ? 'Live EQ Tone: On' : 'Hear Live EQ Tone'}
          </button>
        </div>

        {/* Segmented Lab Tabs */}
        <div className="mb-8 flex flex-wrap gap-2">
          {[
            { id: 'eq' as LabTab, label: '7-Band EQ & AutoEQ', icon: Sliders },
            { id: 'spatial' as LabTab, label: '8D Spatial Radar', icon: Radio },
            { id: 'pipeline' as LabTab, label: 'Signal Pipeline', icon: Cpu },
          ].map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className={`relative inline-flex items-center gap-2 rounded-full px-4.5 py-2.5 text-[13.5px] font-semibold transition-colors ${
                  active ? 'text-[var(--accent-ink)]' : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="audio-lab-tab-pill"
                    transition={{ type: 'spring', stiffness: 360, damping: 30 }}
                    className="absolute inset-0 rounded-full"
                    style={{ background: 'var(--accent)' }}
                  />
                )}
                {!active && (
                  <span className="absolute inset-0 rounded-full border border-[var(--border)] bg-[var(--surface-soft)]" />
                )}
                <Icon className="relative z-10 h-4 w-4" />
                <span className="relative z-10">{item.label}</span>
              </button>
            );
          })}
        </div>

        {/* Interactive Lab Canvas */}
        <SpotlightCard className="p-6 sm:p-8 lg:p-10">
          <AnimatePresence mode="wait">
            {tab === 'eq' && (
              <motion.div
                key="eq-panel"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28), ease: [0.22, 1, 0.36, 1] }}
                className="grid gap-8 lg:grid-cols-[1.35fr_0.65fr]"
              >
                {/* Left: Curve + Sliders */}
                <div className="flex flex-col gap-6">
                  {/* Live Bézier Curve */}
                  <div className="relative overflow-hidden rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-4">
                    <div className="mb-2 flex items-center justify-between text-[11px] font-medium uppercase tracking-wider text-[var(--muted)]">
                      <span className="font-mono-tech flex items-center gap-1.5">
                        <Activity className="h-3.5 w-3.5 text-[var(--accent)]" />
                        Frequency Response ({eqMode})
                      </span>
                      <span className="font-mono-tech">±8.0 dB · AutoEQ blended</span>
                    </div>
                    <svg viewBox={`0 0 ${svgW} ${svgH}`} className="h-[170px] w-full overflow-visible">
                      <defs>
                        <linearGradient id="eqGrad" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="0%" stopColor="var(--accent)" stopOpacity="0.34" />
                          <stop offset="100%" stopColor="var(--accent)" stopOpacity="0.01" />
                        </linearGradient>
                      </defs>
                      {/* Horizontal grid lines */}
                      {[-6, 0, 6].map((db) => {
                        const y = svgH / 2 - (db / 8) * (svgH / 2 - padY);
                        return (
                          <line
                            key={db}
                            x1={padX}
                            x2={svgW - padX}
                            y1={y}
                            y2={y}
                            stroke="var(--border-strong)"
                            strokeDasharray={db === 0 ? '4 4' : undefined}
                            strokeWidth={db === 0 ? 1.2 : 0.7}
                          />
                        );
                      })}
                      <motion.path
                        d={fillPath}
                        fill="url(#eqGrad)"
                        animate={{ d: fillPath }}
                        transition={{ type: 'spring', stiffness: 220, damping: 24 }}
                      />
                      <motion.path
                        d={curvePath}
                        fill="none"
                        stroke="var(--accent)"
                        strokeWidth={3}
                        strokeLinecap="round"
                        animate={{ d: curvePath }}
                        transition={{ type: 'spring', stiffness: 220, damping: 24 }}
                      />
                      {points.map((pt, i) => (
                        <g key={EQ_BANDS[i]}>
                          <motion.circle
                            cx={pt.x}
                            cy={pt.y}
                            r={6}
                            fill="var(--bg-card)"
                            stroke="var(--accent)"
                            strokeWidth={2.5}
                            animate={{ cy: pt.y }}
                            transition={{ type: 'spring', stiffness: 260, damping: 24 }}
                          />
                        </g>
                      ))}
                    </svg>
                  </div>

                  {/* 7 Vertical Sliders */}
                  <div className="grid grid-cols-7 gap-2 sm:gap-4">
                    {EQ_BANDS.map((label, i) => {
                      const val = bands[i];
                      const pct = ((val + 6) / 12) * 100;
                      return (
                        <div key={label} className="flex flex-col items-center gap-3">
                          <span className="font-mono-tech text-[11px] font-semibold text-[var(--ink)]">
                            {val > 0 ? `+${val}` : val}
                          </span>
                          <div className="relative flex h-36 w-full items-center justify-center">
                            <div className="relative h-full w-1.5 overflow-hidden rounded-full bg-[var(--surface-hover)]">
                              <motion.div
                                animate={{ height: `${pct}%` }}
                                transition={{ type: 'spring', stiffness: 260, damping: 26 }}
                                className="absolute bottom-0 inset-x-0 rounded-full"
                                style={{ background: 'var(--accent)' }}
                              />
                            </div>
                            <input
                              type="range"
                              min={-6}
                              max={6}
                              step={0.5}
                              value={val}
                              aria-label={`${label} gain`}
                              onChange={(e) => {
                                const nextVal = parseFloat(e.target.value);
                                setPreset('Custom');
                                setBands((prev) => prev.map((b, idx) => (idx === i ? nextVal : b)));
                              }}
                              className="absolute h-36 w-8 cursor-pointer opacity-0"
                              style={{ writingMode: 'vertical-lr', direction: 'rtl' }}
                            />
                            <motion.div
                              animate={{ bottom: `calc(${pct}% - 8px)` }}
                              transition={{ type: 'spring', stiffness: 260, damping: 26 }}
                              className="pointer-events-none absolute h-4 w-4 rounded-full border-2 border-[var(--bg-card)] shadow"
                              style={{ background: 'var(--accent)' }}
                            />
                          </div>
                          <span className="font-mono-tech text-[10px] text-[var(--muted)] sm:text-[11px]">
                            {label}
                          </span>
                        </div>
                      );
                    })}
                  </div>
                </div>

                {/* Right: Controls */}
                <div className="flex flex-col justify-between gap-5 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-5">
                  <div className="flex flex-col gap-5">
                    {/* Dynamic / Manual toggle */}
                    <div>
                      <div className="font-mono-tech mb-2 text-[11px] uppercase tracking-wider text-[var(--muted)]">
                        Engine Mode
                      </div>
                      <div className="grid grid-cols-2 gap-1.5 rounded-full border border-[var(--border)] bg-[var(--bg-card)] p-1">
                        {(['dynamic', 'manual'] as const).map((m) => (
                          <button
                            key={m}
                            type="button"
                            onClick={() => setEqMode(m)}
                            className={`rounded-full py-1.5 text-[12.5px] font-semibold capitalize transition ${
                              eqMode === m
                                ? 'bg-[var(--accent)] text-[var(--accent-ink)]'
                                : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                            }`}
                          >
                            {m}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Presets */}
                    <div>
                      <div className="mb-2 flex items-center justify-between">
                        <span className="font-mono-tech text-[11px] uppercase tracking-wider text-[var(--muted)]">
                          Preset
                        </span>
                        <button
                          type="button"
                          onClick={() => {
                            setPreset('Flat');
                            setBands([...EQ_PRESETS.Flat]);
                            setAutoEqKey('none');
                          }}
                          className="inline-flex items-center gap-1 text-[11px] text-[var(--muted)] transition hover:text-[var(--ink)]"
                        >
                          <RotateCcw className="h-3 w-3" /> Reset
                        </button>
                      </div>
                      <div className="flex flex-wrap gap-1.5">
                        {Object.keys(EQ_PRESETS).map((name) => (
                          <button
                            key={name}
                            type="button"
                            onClick={() => {
                              setPreset(name);
                              setBands([...EQ_PRESETS[name]]);
                            }}
                            className={`rounded-full border px-3 py-1.5 text-[12px] font-medium transition ${
                              preset === name
                                ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--ink)]'
                                : 'border-[var(--border)] bg-[var(--bg-card)] text-[var(--ink-2)] hover:border-[var(--border-strong)]'
                            }`}
                          >
                            {name}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* AutoEQ Headphone Profile */}
                    <div>
                      <div className="font-mono-tech mb-2 flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--muted)]">
                        <Headphones className="h-3.5 w-3.5" />
                        AutoEQ Curve
                      </div>
                      <select
                        value={autoEqKey}
                        onChange={(e) => setAutoEqKey(e.target.value)}
                        aria-label="Select AutoEQ headphone profile"
                        className="w-full rounded-xl border border-[var(--border-strong)] bg-[var(--bg-card)] px-3 py-2.5 text-[13px] font-medium text-[var(--ink)] outline-none transition focus:border-[var(--accent)]"
                      >
                        {Object.entries(AUTOEQ_PROFILES).map(([key, item]) => (
                          <option key={key} value={key}>
                            {item.label}
                          </option>
                        ))}
                      </select>
                      <p className="mt-2 text-[12px] leading-relaxed text-[var(--muted)]">
                        {AUTOEQ_PROFILES[autoEqKey]?.hint}
                      </p>
                    </div>
                  </div>

                  <div className="rounded-xl border border-[var(--border)] bg-[var(--surface-soft)] px-3.5 py-2.5 text-[12px] text-[var(--ink-2)]">
                    Tip: Toggle <strong className="text-[var(--ink)]">Hear Live EQ Tone</strong> above
                    to audition these sliders in real time via Web Audio.
                  </div>
                </div>
              </motion.div>
            )}

            {tab === 'spatial' && (
              <motion.div
                key="spatial-panel"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28), ease: [0.22, 1, 0.36, 1] }}
                className="grid items-center gap-10 lg:grid-cols-2"
              >
                {/* Left: Interactive Radar */}
                <div className="relative flex aspect-square max-h-[340px] w-full items-center justify-center justify-self-center rounded-3xl border border-[var(--border)] bg-[var(--bg-elev)] p-6">
                  {/* Concentric Rings */}
                  {[220, 165, 110].map((size, i) => (
                    <div
                      key={size}
                      className="pointer-events-none absolute rounded-full border border-[var(--border-strong)]"
                      style={{
                        width: size,
                        height: size,
                        opacity: 0.45 + i * 0.16,
                      }}
                    />
                  ))}
                  {/* Crosshairs */}
                  <div className="pointer-events-none absolute h-[240px] w-px bg-[var(--border)]" />
                  <div className="pointer-events-none absolute h-px w-[240px] bg-[var(--border)]" />

                  {/* Tether Line */}
                  <svg
                    viewBox="-130 -130 260 260"
                    className="pointer-events-none absolute h-[260px] w-[260px]"
                  >
                    <line
                      x1="0"
                      y1="0"
                      x2={orbX}
                      y2={orbY}
                      stroke="var(--accent)"
                      strokeWidth="2"
                      strokeDasharray="4 4"
                      opacity="0.7"
                    />
                    <circle
                      cx={orbX}
                      cy={orbY}
                      r="18"
                      fill="var(--accent-soft)"
                    />
                    <circle
                      cx={orbX}
                      cy={orbY}
                      r="8"
                      fill="var(--accent)"
                    />
                  </svg>

                  {/* Center Headphone Node */}
                  <div
                    className="relative z-10 flex h-16 w-16 items-center justify-center rounded-full border border-[var(--border-strong)] bg-[var(--bg-card)] shadow-xl"
                  >
                    <Headphones className="h-7 w-7 text-[var(--ink)]" />
                  </div>

                  {/* Compass L/R tags */}
                  <span className="font-mono-tech absolute left-5 text-[11px] text-[var(--muted)]">
                    L
                  </span>
                  <span className="font-mono-tech absolute right-5 text-[11px] text-[var(--muted)]">
                    R
                  </span>
                  <span className="font-mono-tech absolute top-4 text-[10px] uppercase tracking-wider text-[var(--muted)]">
                    Front
                  </span>
                  <span className="font-mono-tech absolute bottom-4 text-[10px] uppercase tracking-wider text-[var(--muted)]">
                    {reverb}
                  </span>
                </div>

                {/* Right: Controls */}
                <div className="flex flex-col gap-6">
                  <div>
                    <h3 className="font-display text-[24px] font-bold tracking-tight text-[var(--ink)]">
                      8D Circular Rotation
                    </h3>
                    <p className="mt-1.5 text-[14.5px] leading-relaxed text-[var(--ink-2)]">
                      Orbits audio smoothly around your head with tunable speed in Hz, spatial
                      depth, and multi-room reverb presets.
                    </p>
                  </div>

                  {/* Modes */}
                  <div className="grid grid-cols-3 gap-2">
                    {(['chill', 'balanced', 'extreme'] as SpatialMode[]).map((m) => (
                      <button
                        key={m}
                        type="button"
                        onClick={() => {
                          setSpatialMode(m);
                          setSpeedHz(SPATIAL_PRESETS[m].speed);
                          setDepthPct(SPATIAL_PRESETS[m].depth);
                          setReverb(SPATIAL_PRESETS[m].reverb);
                        }}
                        className={`rounded-2xl border py-2.5 text-[13px] font-semibold capitalize transition ${
                          spatialMode === m
                            ? 'border-[var(--accent)] bg-[var(--accent)] text-[var(--accent-ink)]'
                            : 'border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink-2)] hover:border-[var(--border-strong)] hover:text-[var(--ink)]'
                        }`}
                      >
                        {m}
                      </button>
                    ))}
                  </div>

                  <div className="space-y-4">
                    <div>
                      <div className="mb-2 flex justify-between text-[13px]">
                        <span className="font-medium text-[var(--ink-2)]">Rotation Speed</span>
                        <span className="font-mono-tech font-semibold text-[var(--accent)]">
                          {speedHz.toFixed(2)} Hz
                        </span>
                      </div>
                      <input
                        type="range"
                        min={0.04}
                        max={0.4}
                        step={0.02}
                        value={speedHz}
                        onChange={(e) => setSpeedHz(parseFloat(e.target.value))}
                        className="plonker-range w-full"
                      />
                    </div>

                    <div>
                      <div className="mb-2 flex justify-between text-[13px]">
                        <span className="font-medium text-[var(--ink-2)]">Spatial Depth</span>
                        <span className="font-mono-tech font-semibold text-[var(--accent)]">
                          {depthPct}%
                        </span>
                      </div>
                      <input
                        type="range"
                        min={15}
                        max={100}
                        step={1}
                        value={depthPct}
                        onChange={(e) => setDepthPct(parseInt(e.target.value, 10))}
                        className="plonker-range w-full"
                      />
                    </div>

                    <div>
                      <div className="mb-2 flex items-center justify-between text-[13px]">
                        <span className="inline-flex items-center gap-1.5 font-medium text-[var(--ink-2)]">
                          <Waves className="h-3.5 w-3.5" /> Room Reverb
                        </span>
                        <span className="font-mono-tech text-[12px] text-[var(--muted)]">
                          {reverb}
                        </span>
                      </div>
                      <div className="flex flex-wrap gap-1.5">
                        {['Dry', 'Small Room', 'Hall', 'Cathedral'].map((r) => (
                          <button
                            key={r}
                            type="button"
                            onClick={() => setReverb(r)}
                            className={`rounded-full border px-3 py-1 text-[12px] font-medium transition ${
                              reverb === r
                                ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--ink)]'
                                : 'border-[var(--border)] bg-[var(--surface-soft)] text-[var(--ink-2)]'
                            }`}
                          >
                            {r}
                          </button>
                        ))}
                      </div>
                    </div>
                  </div>
                </div>
              </motion.div>
            )}

            {tab === 'pipeline' && (
              <motion.div
                key="pipeline-panel"
                initial={{ opacity: 0, y: 14 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: dur(0.28), ease: [0.22, 1, 0.36, 1] }}
                className="flex flex-col gap-8"
              >
                {/* Signal Flow Track */}
                <div className="relative grid gap-3 md:grid-cols-5">
                  {/* Animated glowing pulse line behind nodes on desktop */}
                  <div className="pointer-events-none absolute inset-x-10 top-9 hidden h-[2px] overflow-hidden bg-[var(--border-strong)] md:block">
                    <motion.div
                      animate={{ x: ['-30%', '130%'] }}
                      transition={{ duration: dur(2.8), repeat: Infinity, ease: 'linear' }}
                      className="h-full w-1/3"
                      style={{
                        background:
                          'linear-gradient(90deg, transparent, var(--accent), transparent)',
                      }}
                    />
                  </div>

                  {PIPELINE_NODES.map((node) => {
                    const isSelected = node.id === selectedStage;
                    return (
                      <button
                        key={node.id}
                        type="button"
                        onClick={() => setSelectedStage(node.id)}
                        className={`relative z-10 flex flex-col items-start rounded-2xl border p-4 text-left transition ${
                          isSelected
                            ? 'border-[var(--accent)] bg-[var(--accent-soft)]'
                            : 'border-[var(--border)] bg-[var(--bg-elev)] hover:border-[var(--border-strong)]'
                        }`}
                      >
                        <span
                          className="font-mono-tech mb-3 inline-flex h-8 w-8 items-center justify-center rounded-full text-[11px] font-bold"
                          style={{
                            background: isSelected ? 'var(--accent)' : 'var(--surface-hover)',
                            color: isSelected ? 'var(--accent-ink)' : 'var(--ink-2)',
                          }}
                        >
                          {node.step}
                        </span>
                        <div className="font-display text-[15px] font-bold text-[var(--ink)]">
                          {node.title}
                        </div>
                        <div className="font-mono-tech mt-1 text-[11px] text-[var(--muted)]">
                          {node.tech}
                        </div>
                      </button>
                    );
                  })}
                </div>

                {/* Selected Stage Detail Card */}
                <AnimatePresence mode="wait">
                  <motion.div
                    key={activeStage.id}
                    initial={{ opacity: 0, y: 10 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: -8 }}
                    transition={{ duration: 0.22 }}
                    className="flex flex-col justify-between gap-4 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-6 sm:flex-row sm:items-center"
                  >
                    <div>
                      <div className="font-mono-tech text-[11px] font-semibold uppercase tracking-widest text-[var(--accent)]">
                        Stage {activeStage.step} · {activeStage.tech}
                      </div>
                      <h3 className="font-display mt-1 text-[22px] font-bold text-[var(--ink)]">
                        {activeStage.title}
                      </h3>
                      <p className="mt-2 max-w-[700px] text-[14.5px] leading-relaxed text-[var(--ink-2)]">
                        {activeStage.detail}
                      </p>
                    </div>
                    <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl border border-[var(--border-strong)] bg-[var(--surface-soft)]">
                      <Cpu className="h-5 w-5 text-[var(--accent)]" />
                    </div>
                  </motion.div>
                </AnimatePresence>
              </motion.div>
            )}
          </AnimatePresence>
        </SpotlightCard>
      </div>
    </section>
  );
};
