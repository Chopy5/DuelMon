import { useEffect, useState } from 'react';

// Sprite animado: la API da 2 fotogramas por Pokémon (…_1.png y …_2.png) y se alternan en bucle.
// Los sprites son pixel art pequeños (80 px): se escalan sin suavizar.
export default function AnimatedSprite({
  frames,
  alt,
  scale = 2,
  interval = 420,
  className = '',
  paused = false,
}: {
  frames: string[];
  alt: string;
  scale?: number;
  interval?: number;
  className?: string;
  paused?: boolean;
}) {
  const [frame, setFrame] = useState(0);

  // Precarga de los fotogramas para que el cambio no parpadee
  useEffect(() => {
    frames.forEach((src) => {
      const img = new Image();
      img.src = src;
    });
    setFrame(0);
  }, [frames]);

  useEffect(() => {
    if (paused || frames.length < 2) return;
    const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (reduce) return;
    const id = window.setInterval(() => setFrame((f) => (f + 1) % frames.length), interval);
    return () => window.clearInterval(id);
  }, [frames, interval, paused]);

  if (frames.length === 0) return null;
  const size = 80 * scale;
  return (
    <img
      className={`sprite ${className}`}
      src={frames[frame] ?? frames[0]}
      alt={alt}
      width={size}
      height={size}
      draggable={false}
    />
  );
}
