import React, { useEffect, useState } from 'react';
import { MotionConfig } from 'framer-motion';
import {
  SEEDED_RELEASE,
  releaseFromAssets,
  type PlatformKey,
} from './data/plonkerData';
import { ThemeProvider } from './context/ThemeContext';
import { AmbientCanvas } from './components/AmbientCanvas';
import { Navbar } from './components/Navbar';
import { Hero } from './components/Hero';
import { MarqueeStrip } from './components/MarqueeStrip';
import { AudioLab } from './components/AudioLab';
import { LyricsStage } from './components/LyricsStage';
import { WhatsNewBento } from './components/WhatsNewBento';
import { EcosystemSection } from './components/EcosystemSection';
import { ReleaseTimeline } from './components/ReleaseTimeline';
import { DownloadSection } from './components/DownloadSection';
import { FaqSection } from './components/FaqSection';
import { Footer } from './components/Footer';

export function App() {
  const [release, setRelease] = useState(SEEDED_RELEASE);
  const [platform, setPlatform] = useState<PlatformKey>('phone');
  const { tag: releaseTag, phone: phoneAssets, tv: tvAssets, wear: wearAsset } = release;

  useEffect(() => {
    const controller = new AbortController();
    fetch('https://api.github.com/repos/a1b2d56/Plonker/releases/latest', {
      headers: { Accept: 'application/vnd.github+json' },
      signal: controller.signal,
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (data && !controller.signal.aborted) {
          setRelease(releaseFromAssets(data.tag_name, data.assets));
        }
      })
      .catch(() => {
        // The bundled release is also available offline or when GitHub rate-limits us.
      });
    return () => controller.abort();
  }, []);

  const handleJumpToPlatform = (p: PlatformKey) => {
    setPlatform(p);
    document.getElementById('download')?.scrollIntoView();
  };

  return (
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <div className="relative min-h-screen overflow-x-clip">
          <div className="grain-overlay" aria-hidden="true" />
          <AmbientCanvas />
          <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[60] focus:rounded-full focus:bg-[var(--bg-elev)] focus:p-3">
            Skip to content
          </a>
          <Navbar releaseTag={releaseTag} />
          <main id="main" className="relative z-10">
            <Hero
              releaseTag={releaseTag}
              arm64Asset={phoneAssets['arm64-v8a']}
              onJumpToPlatform={handleJumpToPlatform}
            />
            <MarqueeStrip />
            <AudioLab />
            <LyricsStage />
            <WhatsNewBento releaseTag={releaseTag} />
            <EcosystemSection wearSizeMb={wearAsset.sizeMb} />
            <ReleaseTimeline />
            <DownloadSection
              releaseTag={releaseTag}
              liveLoaded={release !== SEEDED_RELEASE}
              platform={platform}
              setPlatform={setPlatform}
              phoneAssets={phoneAssets}
              tvAssets={tvAssets}
              wearAsset={wearAsset}
            />
            <FaqSection />
          </main>
          <Footer releaseTag={releaseTag} setPlatform={setPlatform} />
        </div>
      </ThemeProvider>
    </MotionConfig>
  );
}

export default App;
