import { useId } from 'react';

// Logo de DuelMon (versión simplificada del diseño original): «Duel» en azul y «Mon» en morado,
// cursiva gruesa con contorno blanco, una Poké Ball suave detrás y dos colas enfrentadas con cresta.
export default function Logo({ height = 40, className = '' }: { height?: number; className?: string }) {
  const id = useId().replace(/:/g, '');
  const blue = `${id}-blue`;
  const purple = `${id}-purple`;
  const shadow = `${id}-shadow`;
  return (
    <svg
      className={`logo ${className}`}
      viewBox="0 0 360 100"
      height={height}
      width={(height * 360) / 100}
      role="img"
      aria-label="DuelMon"
    >
      <defs>
        <linearGradient id={blue} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#3f8fe6" />
          <stop offset="1" stopColor="#1846a3" />
        </linearGradient>
        <linearGradient id={purple} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#a45bd1" />
          <stop offset="1" stopColor="#5b2384" />
        </linearGradient>
        <filter id={shadow} x="-10%" y="-20%" width="120%" height="150%">
          <feDropShadow dx="0" dy="2" stdDeviation="1.6" floodColor="#0d2350" floodOpacity="0.35" />
        </filter>
      </defs>

      {/* Poké Ball de fondo */}
      <g opacity="0.35">
        <circle cx="180" cy="50" r="46" fill="#cfe1f7" />
        <rect x="134" y="46" width="92" height="8" fill="#ffffff" />
        <circle cx="180" cy="50" r="14" fill="#ffffff" />
        <circle cx="180" cy="50" r="8" fill="#cfe1f7" />
      </g>

      {/* Colas enfrentadas con cresta (azul a la izquierda, morada a la derecha) */}
      <g filter={`url(#${shadow})`}>
        <path
          d="M168 86 C 104 92, 30 84, 18 56 C 10 36, 26 18, 50 12 L 58 2 L 62 14 L 74 6 L 70 20 C 50 26, 40 40, 48 56 C 60 76, 110 82, 168 86 Z"
          fill={`url(#${blue})`}
          stroke="#ffffff"
          strokeWidth="3"
          strokeLinejoin="round"
        />
        <path
          d="M192 86 C 256 92, 330 84, 342 56 C 350 36, 334 18, 310 12 L 302 2 L 298 14 L 286 6 L 290 20 C 310 26, 320 40, 312 56 C 300 76, 250 82, 192 86 Z"
          fill={`url(#${purple})`}
          stroke="#ffffff"
          strokeWidth="3"
          strokeLinejoin="round"
        />
      </g>

      {/* Texto: contorno blanco grueso por debajo y el relleno encima */}
      <g filter={`url(#${shadow})`} fontFamily="'Arial Black', 'Segoe UI Black', 'Helvetica Neue', Arial, sans-serif" fontWeight="900" fontStyle="italic" fontSize="50">
        <text x="180" y="68" textAnchor="middle" textLength="236" lengthAdjust="spacingAndGlyphs" fill="#ffffff" stroke="#ffffff" strokeWidth="10" strokeLinejoin="round">
          DuelMon
        </text>
        <text x="180" y="68" textAnchor="middle" textLength="236" lengthAdjust="spacingAndGlyphs">
          <tspan fill={`url(#${blue})`}>Duel</tspan>
          <tspan fill={`url(#${purple})`}>Mon</tspan>
        </text>
      </g>
    </svg>
  );
}
