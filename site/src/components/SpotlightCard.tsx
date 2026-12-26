import React, { useRef } from 'react';
import { motion } from 'framer-motion';
import { useTheme } from '../context/ThemeContext';

interface SpotlightCardProps {
  children: React.ReactNode;
  className?: string;
  delay?: number;
  hoverLift?: boolean;
}

export const SpotlightCard: React.FC<SpotlightCardProps> = ({
  children,
  className = '',
  delay = 0,
  hoverLift = false,
}) => {
  const ref = useRef<HTMLDivElement | null>(null);
  const { dur } = useTheme();

  const onMouseMove = (e: React.MouseEvent<HTMLDivElement>) => {
    const el = ref.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    el.style.setProperty('--mx', `${e.clientX - rect.left}px`);
    el.style.setProperty('--my', `${e.clientY - rect.top}px`);
  };

  return (
    <motion.div
      ref={ref}
      onMouseMove={onMouseMove}
      initial={{ opacity: 0, y: 26 }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: 0.16 }}
      transition={{ duration: dur(0.58), delay: delay / 1, ease: [0.22, 1, 0.36, 1] }}
      whileHover={hoverLift ? { y: -4 } : undefined}
      className={`spotlight-card rounded-3xl overflow-hidden ${className}`}
    >
      {children}
    </motion.div>
  );
};
