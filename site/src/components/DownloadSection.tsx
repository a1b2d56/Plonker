import React, { useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  ArrowUpRight,
  Check,
  Copy,
  Download,
  ShieldCheck,
  Smartphone,
  Terminal,
  Tv,
  Watch,
} from 'lucide-react';
import {
  REPO_URL,
  type AbiKey,
  type ApkAssetInfo,
  type PlatformKey,
} from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';
import { MagneticButton } from './MagneticButton';
import { SpotlightCard } from './SpotlightCard';

interface DownloadSectionProps {
  releaseTag: string;
  liveLoaded: boolean;
  platform: PlatformKey;
  setPlatform: (p: PlatformKey) => void;
  phoneAssets: Record<AbiKey, ApkAssetInfo>;
  tvAssets: Record<AbiKey, ApkAssetInfo>;
  wearAsset: ApkAssetInfo;
}

const ABI_OPTIONS: { key: AbiKey; label: string; note: string }[] = [
  { key: 'arm64-v8a', label: 'arm64-v8a', note: 'Recommended for modern Android phones & boxes' },
  { key: 'universal', label: 'Universal', note: 'Every CPU architecture in one APK (largest file)' },
  { key: 'armeabi-v7a', label: 'armeabi-v7a', note: 'For older 32-bit Android hardware' },
  { key: 'x86_64', label: 'x86_64', note: 'For emulators, Waydroid & x86 TV sticks' },
];

const INSTALL_STEPS: Record<PlatformKey, { title: string; body: string }[]> = {
  phone: [
    {
      title: 'Grab the matching APK',
      body: 'Almost every phone made after 2016 uses arm64-v8a. Save the file directly to Downloads.',
    },
    {
      title: 'Open the APK',
      body: 'Open the file from Downloads and follow the Android installation prompts. If Play Protect flags the APK, stop and check the download source.',
    },
    {
      title: 'Sign in & enable updates',
      body: 'Optionally link YouTube Music, Jellyfin, or Navidrome. Future versions install straight from Settings → Updates.',
    },
  ],
  tv: [
    {
      title: 'Download PlonkerTV APK',
      body: 'Transfer the APK via Send Files to TV, USB drive, or adb install. Most Google TV boxes use arm64-v8a or armeabi-v7a.',
    },
    {
      title: 'Sideload with your remote',
      body: 'Permit installation from your TV file manager and open PlonkerTV from the Leanback launcher.',
    },
    {
      title: 'Pair with QR sign-in',
      body: 'Scan the on-screen QR code with your phone to sign in without typing a password on your TV remote.',
    },
  ],
  wear: [
    {
      title: 'Use matching phone & watch builds',
      body: 'Wear OS Data Layer requires both apps to share the exact same flavor and signing key — install both from this release.',
    },
    {
      title: 'Install via ADB wireless debugging',
      body: 'Pair your watch using Wireless debugging, then install the downloaded Wear OS APK with ADB.',
    },
    {
      title: 'Control or play on wrist',
      body: 'Open Plonker on your watch to adjust phone volume with the crown or switch output to “This watch”.',
    },
  ],
};

const SOURCE_CMD = `git clone ${REPO_URL}.git && cd Plonker && ./gradlew :app:assembleProdRelease`;

export const DownloadSection: React.FC<DownloadSectionProps> = ({
  releaseTag,
  liveLoaded,
  platform,
  setPlatform,
  phoneAssets,
  tvAssets,
  wearAsset,
}) => {
  const { dur } = useTheme();
  const [abi, setAbi] = useState<AbiKey>('arm64-v8a');
  const [copied, setCopied] = useState(false);

  const activeAsset: ApkAssetInfo =
    platform === 'wear'
      ? wearAsset
      : platform === 'tv'
      ? tvAssets[abi]
      : phoneAssets[abi];

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(SOURCE_CMD);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      setCopied(false);
    }
  };

  return (
    <section id="download" className="relative px-5 py-24 sm:px-8 lg:px-12 lg:py-32">
      <div className="mx-auto max-w-[1180px]">
        <div className="mb-12 flex flex-col justify-between gap-4 md:flex-row md:items-end">
          <div>
            <div className="font-mono-tech mb-3 inline-flex items-center gap-2 text-[12px] font-medium uppercase tracking-[0.16em] text-[var(--accent)]">
              <Download className="h-3.5 w-3.5" />
              Get Plonker
            </div>
            <h2 className="font-display max-w-[660px] text-[clamp(2rem,4vw,3.35rem)] font-bold leading-[1.04] tracking-[-0.03em] text-[var(--ink)]">
              Up and listening in under a minute.
            </h2>
          </div>

          <span className="font-mono-tech inline-flex w-fit items-center gap-2 rounded-full border border-[var(--border)] bg-[var(--surface-soft)] px-3.5 py-1.5 text-[11.5px] text-[var(--ink-2)]">
            <span className="h-2 w-2 rounded-full bg-emerald-400" />
            {liveLoaded ? `Live from GitHub (${releaseTag})` : `Release ${releaseTag}`}
          </span>
        </div>

        {/* Device Selector */}
        <div className="mb-6 flex flex-wrap gap-2">
          {[
            { id: 'phone' as PlatformKey, label: 'Phone (Android 12+)', icon: Smartphone },
            { id: 'tv' as PlatformKey, label: 'Android TV', icon: Tv },
            { id: 'wear' as PlatformKey, label: 'Wear OS', icon: Watch },
          ].map((p) => {
            const Icon = p.icon;
            const active = platform === p.id;
            return (
              <button
                key={p.id}
                type="button"
                aria-pressed={active}
                onClick={() => setPlatform(p.id)}
                className={`relative inline-flex items-center gap-2 rounded-full px-5 py-2.5 text-[13.5px] font-semibold transition ${
                  active ? 'text-[var(--accent-ink)]' : 'text-[var(--ink-2)] hover:text-[var(--ink)]'
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="dl-platform-pill"
                    transition={{ type: 'spring', stiffness: 360, damping: 30 }}
                    className="absolute inset-0 rounded-full"
                    style={{ background: 'var(--accent)' }}
                  />
                )}
                {!active && (
                  <span className="absolute inset-0 rounded-full border border-[var(--border)] bg-[var(--surface-soft)]" />
                )}
                <Icon className="relative z-10 h-4 w-4" />
                <span className="relative z-10">{p.label}</span>
              </button>
            );
          })}
        </div>

        <SpotlightCard className="p-6 sm:p-8 lg:p-10">
          <div className="grid min-w-0 gap-8 lg:grid-cols-[1.05fr_0.95fr]">
            {/* Left: ABI Picker + Big Download Card */}
            <div className="flex min-w-0 flex-col justify-between gap-6">
              <div>
                <div className="font-mono-tech mb-2 text-[11px] uppercase tracking-wider text-[var(--muted)]">
                  {platform === 'wear' ? 'Single Watch APK' : 'Choose Architecture'}
                </div>

                {platform !== 'wear' ? (
                  <div className="grid gap-2 sm:grid-cols-2">
                    {ABI_OPTIONS.map((opt) => {
                      const asset = platform === 'tv' ? tvAssets[opt.key] : phoneAssets[opt.key];
                      const selected = abi === opt.key;
                      return (
                        <button
                          key={opt.key}
                          type="button"
                          aria-pressed={selected}
                          onClick={() => setAbi(opt.key)}
                          className={`rounded-2xl border p-3.5 text-left transition ${
                            selected
                              ? 'border-[var(--accent)] bg-[var(--accent-soft)]'
                              : 'border-[var(--border)] bg-[var(--bg-elev)] hover:border-[var(--border-strong)]'
                          }`}
                        >
                          <div className="flex items-center justify-between">
                            <span className="font-mono-tech text-[13px] font-bold text-[var(--ink)]">
                              {opt.label}
                            </span>
                            <span className="font-mono-tech text-[11px] text-[var(--accent)]">
                              {asset.sizeMb} MB
                            </span>
                          </div>
                          <p className="mt-1 text-[11.5px] leading-snug text-[var(--muted)]">
                            {opt.note}
                          </p>
                        </button>
                      );
                    })}
                  </div>
                ) : (
                  <div className="rounded-2xl border border-[var(--accent)] bg-[var(--accent-soft)] p-5">
                    <div className="flex items-center justify-between">
                      <span className="font-mono-tech text-[14px] font-bold text-[var(--ink)]">
                        {wearAsset.fileName}
                      </span>
                      <span className="font-mono-tech text-[12px] font-semibold text-[var(--accent)]">
                        {wearAsset.sizeMb} MB
                      </span>
                    </div>
                    <p className="mt-1.5 text-[13px] text-[var(--ink-2)]">
                      Shrunk with R8 for fast watch startup. Acts as remote control and Watch
                      Speaker receiver paired with Plonker on your phone.
                    </p>
                  </div>
                )}
              </div>

              <div className="flex flex-col gap-3 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-mono-tech text-[12px] text-[var(--ink-2)]">
                    {activeAsset.fileName}
                  </span>
                  <span className="font-mono-tech text-[12px] font-semibold text-[var(--accent)]">
                    {activeAsset.sizeMb} MB · GPL-3.0
                  </span>
                </div>
                <div className="flex flex-wrap items-center gap-3">
                  <MagneticButton
                    href={activeAsset.url}
                    className="plonker-btn-primary inline-flex items-center gap-2 rounded-full px-6 py-3 text-[14.5px] font-semibold transition"
                    ariaLabel={`Download ${activeAsset.fileName}`}
                  >
                    <Download className="h-4 w-4" />
                    <span>Download {releaseTag}</span>
                  </MagneticButton>
                  <a
                    href={`${REPO_URL}/releases`}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-strong)] bg-[var(--surface-soft)] px-4 py-3 text-[13.5px] font-medium text-[var(--ink)] transition hover:bg-[var(--surface-hover)]"
                  >
                    All Releases <ArrowUpRight className="h-3.5 w-3.5" />
                  </a>
                </div>
              </div>
            </div>

            {/* Right: 3-Step Animated Install Guide */}
            <div className="flex min-w-0 flex-col justify-between gap-4">
              <div className="font-mono-tech flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-[var(--muted)]">
                <ShieldCheck className="h-3.5 w-3.5 text-[var(--accent)]" />
                Install Steps
              </div>

              <AnimatePresence mode="wait">
                <motion.div
                  key={platform}
                  initial={{ opacity: 0, y: 12 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -8 }}
                  transition={{ duration: dur(0.26) }}
                  className="space-y-3"
                >
                  {INSTALL_STEPS[platform].map((step, i) => (
                    <div
                      key={step.title}
                      className="flex gap-4 rounded-2xl border border-[var(--border)] bg-[var(--bg-elev)] p-4"
                    >
                      <span
                        className="font-mono-tech flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-[12px] font-bold"
                        style={{ background: 'var(--accent-soft)', color: 'var(--accent)' }}
                      >
                        {i + 1}
                      </span>
                      <div>
                        <h3 className="font-display text-[15.5px] font-bold text-[var(--ink)]">
                          {step.title}
                        </h3>
                        <p className="mt-1 text-[13px] leading-relaxed text-[var(--ink-2)]">
                          {step.body}
                        </p>
                      </div>
                    </div>
                  ))}
                </motion.div>
              </AnimatePresence>

              {/* Build from Source Copy Snippet */}
              <div className="min-w-0 max-w-full overflow-hidden rounded-2xl border border-[var(--border)] bg-[var(--surface-soft)] p-3.5">
                <div className="mb-1.5 flex items-center justify-between gap-2 text-[11px] text-[var(--muted)]">
                  <span className="font-mono-tech inline-flex items-center gap-1.5 uppercase tracking-wider">
                    <Terminal className="h-3.5 w-3.5 shrink-0" /> Build from source (JDK 17)
                  </span>
                  <button
                    type="button"
                    onClick={handleCopy}
                    className="inline-flex shrink-0 items-center gap-1 rounded-full bg-[var(--surface-hover)] px-2.5 py-0.5 font-mono-tech text-[10.5px] text-[var(--ink)] transition hover:brightness-110"
                  >
                    {copied ? <Check className="h-3 w-3 text-emerald-400" /> : <Copy className="h-3 w-3" />}
                    {copied ? 'Copied' : 'Copy'}
                  </button>
                </div>
                <code className="font-mono-tech block max-w-full overflow-x-auto whitespace-pre-wrap break-all text-[11px] leading-relaxed text-[var(--ink-2)] sm:whitespace-nowrap sm:break-normal sm:text-[11.5px]">
                  {SOURCE_CMD}
                </code>
                <a className="text-xs text-[var(--accent)] underline" href={`${REPO_URL}#building`}>
                  Android SDK and signing setup
                </a>
              </div>
            </div>
          </div>
        </SpotlightCard>
      </div>
    </section>
  );
};
