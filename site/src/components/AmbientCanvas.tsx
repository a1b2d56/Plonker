import React, { useEffect, useRef } from 'react';
import { useTheme } from '../context/ThemeContext';

interface Particle {
  x: number;
  y: number;
  vx: number;
  vy: number;
  r: number;
  alpha: number;
  phase: number;
}

export const AmbientCanvas: React.FC = () => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const { ambientOn, isDark, colourway, motionSpeed } = useTheme();
  const stateRef = useRef({ isDark, accent: colourway.accentDark, speed: motionSpeed });

  useEffect(() => {
    stateRef.current = {
      isDark,
      accent: isDark ? colourway.accentDark : colourway.accentLight,
      speed: motionSpeed,
    };
  }, [isDark, colourway, motionSpeed]);

  useEffect(() => {
    if (!ambientOn) return;
    const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced) return;

    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    let w = (canvas.width = window.innerWidth);
    let h = (canvas.height = window.innerHeight);

    const count = Math.min(46, Math.max(22, Math.floor((w * h) / 38000)));
    const particles: Particle[] = Array.from({ length: count }, () => ({
      x: Math.random() * w,
      y: Math.random() * h,
      vx: (Math.random() - 0.5) * 0.24,
      vy: -(Math.random() * 0.28 + 0.08),
      r: Math.random() * 2 + 0.7,
      alpha: Math.random() * 0.34 + 0.08,
      phase: Math.random() * Math.PI * 2,
    }));

    let mouseX = w * 0.5;
    let mouseY = h * 0.3;

    const handleResize = () => {
      w = canvas.width = window.innerWidth;
      h = canvas.height = window.innerHeight;
    };

    const handleMove = (e: MouseEvent) => {
      mouseX = e.clientX;
      mouseY = e.clientY;
    };

    window.addEventListener('resize', handleResize, { passive: true });
    window.addEventListener('mousemove', handleMove, { passive: true });

    let t = 0;
    const tick = () => {
      const { speed, accent, isDark: dark } = stateRef.current;
      t += 0.012 * speed;
      ctx.clearRect(0, 0, w, h);

      for (const p of particles) {
        p.x += (p.vx + Math.sin(t + p.phase) * 0.14) * speed;
        p.y += p.vy * speed;

        // Subtle gentle drift away from cursor
        const dx = p.x - mouseX;
        const dy = p.y - mouseY;
        const dist = Math.hypot(dx, dy);
        if (dist < 140 && dist > 1) {
          const push = (1 - dist / 140) * 0.35;
          p.x += (dx / dist) * push;
          p.y += (dy / dist) * push;
        }

        if (p.y < -12) {
          p.y = h + 12;
          p.x = Math.random() * w;
        }
        if (p.x < -12) p.x = w + 12;
        if (p.x > w + 12) p.x = -12;

        const pulse = 0.72 + Math.sin(t * 1.4 + p.phase) * 0.28;
        ctx.globalAlpha = p.alpha * pulse * (dark ? 0.9 : 0.55);
        ctx.fillStyle = accent;
        ctx.beginPath();
        ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.globalAlpha = 1;
      rafId = window.requestAnimationFrame(tick);
    };

    rafId = window.requestAnimationFrame(tick);
    return () => {
      window.cancelAnimationFrame(rafId);
      window.removeEventListener('resize', handleResize);
      window.removeEventListener('mousemove', handleMove);
    };
  }, [ambientOn]);

  if (!ambientOn) return null;

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none fixed inset-0 z-0 opacity-85"
    />
  );
};
