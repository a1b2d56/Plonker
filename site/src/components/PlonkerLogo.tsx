import React from 'react';
import { COLOURWAYS, type ColourwayId } from '../data/plonkerData';
import { useTheme } from '../context/ThemeContext';

interface PlonkerLogoProps {
  size?: number;
  colourwayId?: ColourwayId;
  spin?: boolean;
  className?: string;
}

export const PlonkerLogo: React.FC<PlonkerLogoProps> = ({
  size = 32,
  colourwayId,
  spin = false,
  className = '',
}) => {
  const { colourway: active } = useTheme();
  const c = colourwayId
    ? (COLOURWAYS.find((item) => item.id === colourwayId) ?? active)
    : active;
  const clipId = `plonker-clip-${colourwayId ?? 'active'}-${size}`;

  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      width={size}
      height={size}
      viewBox="18 18 72 72"
      role="img"
      aria-label="Plonker icon"
      className={className}
      style={{ display: 'block', flexShrink: 0 }}
    >
      <defs>
        <clipPath id={clipId}>
          <rect x="18" y="18" width="72" height="72" rx="18" />
        </clipPath>
      </defs>
      <g clipPath={`url(#${clipId})`}>
        <rect
          x="0"
          y="0"
          width="108"
          height="108"
          fill={c.iconBg}
          style={{ transition: 'fill 0.35s ease' }}
        />
        <g
          transform="translate(54 54) scale(0.75) translate(-50 -50)"
          className={spin ? 'animate-spin-vinyl' : undefined}
          style={{ transformOrigin: '50px 50px' }}
        >
          <circle
            cx="50"
            cy="50"
            r="23"
            fill={c.iconDisc}
            style={{ transition: 'fill 0.35s ease' }}
          />
          <circle
            cx="50"
            cy="50"
            r="29.5"
            fill="none"
            stroke={c.iconDisc}
            strokeWidth="3.6"
            style={{ transition: 'stroke 0.35s ease' }}
          />
          <path
            d="M 38.8,-25 V 125"
            fill="none"
            stroke={c.iconWave}
            strokeWidth="2.4"
            opacity="0.56"
            style={{ transition: 'stroke 0.35s ease' }}
          />
          <path
            d="M 61.2,-25 V 125"
            fill="none"
            stroke={c.iconWave}
            strokeWidth="2.4"
            opacity="0.56"
            style={{ transition: 'stroke 0.35s ease' }}
          />
          <path
            d="M 50,-25 V 27.5 C 50,31.2 55.6,33.0 55.6,37.5 C 55.6,42.0 44.4,45.5 44.4,50.0 C 44.4,54.5 55.6,58.0 55.6,62.5 C 55.6,67.0 50,68.8 50,72.5 V 125"
            fill="none"
            stroke={c.iconWave}
            strokeWidth="4.6"
            strokeLinecap="round"
            style={{ transition: 'stroke 0.35s ease' }}
          />
        </g>
      </g>
    </svg>
  );
};
