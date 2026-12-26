import React, { createContext, useContext, useEffect, useState } from 'react';
import { COLOURWAYS, type Colourway, type ColourwayId } from '../data/plonkerData';

export type MotionSpeed = 0.5 | 1 | 1.5 | 2;

interface ThemeContextValue {
  isDark: boolean;
  toggleTheme: () => void;
  colourwayId: ColourwayId;
  colourway: Colourway;
  setColourwayId: (id: ColourwayId) => void;
  motionSpeed: MotionSpeed;
  setMotionSpeed: (speed: MotionSpeed) => void;
  ambientOn: boolean;
  toggleAmbient: () => void;
  /** Duration helper: scales motion duration inversely with speed (e.g. 2x = half duration). */
  dur: (baseSeconds: number) => number;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

export const ThemeProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [isDark, setIsDark] = useState(true);
  const [colourwayId, setColourwayId] = useState<ColourwayId>('amber');
  const [motionSpeed, setMotionSpeed] = useState<MotionSpeed>(1);
  const [ambientOn, setAmbientOn] = useState(true);

  const colourway = COLOURWAYS.find((c) => c.id === colourwayId) ?? COLOURWAYS[0];

  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle('dark', isDark);
    root.classList.toggle('light', !isDark);

    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) {
      meta.setAttribute('content', isDark ? '#0c0a09' : '#f8f3e9');
    }
  }, [isDark]);

  useEffect(() => {
    const root = document.documentElement;
    root.style.setProperty('--accent', isDark ? colourway.accentDark : colourway.accentLight);
    root.style.setProperty('--accent-strong', isDark ? colourway.accentDark : colourway.accentLight);
    root.style.setProperty('--accent-ink', isDark ? colourway.accentInkDark : colourway.accentInkLight);
    root.style.setProperty('--accent-glow', isDark ? colourway.glowDark : colourway.glowLight);
    root.style.setProperty('--accent-soft', isDark ? colourway.softDark : colourway.softLight);
    root.style.setProperty('--icon-bg', colourway.iconBg);
    root.style.setProperty('--icon-disc', colourway.iconDisc);
    root.style.setProperty('--icon-wave', colourway.iconWave);
  }, [colourway, isDark]);

  useEffect(() => {
    const root = document.documentElement;
    root.style.setProperty('--marquee-dur', `${34 / motionSpeed}s`);
    root.style.setProperty('--vinyl-dur', `${24 / motionSpeed}s`);
    root.style.setProperty('--float-dur', `${5.5 / motionSpeed}s`);
  }, [motionSpeed]);

  const dur = (baseSeconds: number) => Math.max(0.08, baseSeconds / motionSpeed);

  return (
    <ThemeContext.Provider
      value={{
        isDark,
        toggleTheme: () => setIsDark((prev) => !prev),
        colourwayId,
        colourway,
        setColourwayId,
        motionSpeed,
        setMotionSpeed,
        ambientOn,
        toggleAmbient: () => setAmbientOn((prev) => !prev),
        dur,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
};

export function useTheme() {
  const ctx = useContext(ThemeContext);
  if (!ctx) throw new Error('useTheme must be used within ThemeProvider');
  return ctx;
}
