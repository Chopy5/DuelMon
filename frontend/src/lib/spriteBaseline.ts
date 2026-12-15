import { useEffect, useState } from 'react';

// Los sprites miden 80×80 px, pero el dibujo no llega a los bordes (entre 0 y ~25 px de aire).
// Se mide esa franja transparente leyendo los píxeles del sprite:
//  - la de abajo, para apoyar cada Pokémon en su plataforma (y que no parezca que flota);
//  - la de arriba, para poner la barra de vida justo sobre su cabeza.
// Devuelve fracciones de la altura (0 a 1).

export interface SpritePads {
  bottom: number;
  top: number;
}

const DEFAULT_PADS: SpritePads = { bottom: 0.11, top: 0.12 }; // medianas de los sprites del dex
const cache = new Map<string, SpritePads>();
const pending = new Map<string, Promise<SpritePads>>();

function measure(src: string, cors: boolean): Promise<SpritePads> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    if (cors) img.crossOrigin = 'anonymous';
    img.onload = () => {
      try {
        const w = img.naturalWidth;
        const h = img.naturalHeight;
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext('2d');
        if (!ctx || !w || !h) throw new Error('sin canvas');
        ctx.drawImage(img, 0, 0);
        const data = ctx.getImageData(0, 0, w, h).data; // falla si la imagen es de otro origen sin CORS
        const rowHasPixel = (y: number) => {
          for (let x = 0; x < w; x++) if (data[(y * w + x) * 4 + 3] > 16) return true;
          return false;
        };
        let bottom = h - 1;
        while (bottom >= 0 && !rowHasPixel(bottom)) bottom--;
        if (bottom < 0) {
          resolve({ bottom: 0, top: 0 });
          return;
        }
        let top = 0;
        while (top < h && !rowHasPixel(top)) top++;
        resolve({ bottom: (h - 1 - bottom) / h, top: top / h });
      } catch (e) {
        reject(e);
      }
    };
    img.onerror = () => reject(new Error('no carga'));
    img.src = src;
  });
}

// Primero por el mismo origen (el proxy /static de Vite), luego directo a la API con CORS
function candidates(url: string): { src: string; cors: boolean }[] {
  try {
    const u = new URL(url, window.location.href);
    if (u.origin === window.location.origin) return [{ src: u.href, cors: false }];
    return [
      { src: window.location.origin + u.pathname, cors: false },
      { src: u.href, cors: true },
    ];
  } catch {
    return [];
  }
}

export function spritePads(url: string): Promise<SpritePads> {
  const known = cache.get(url);
  if (known !== undefined) return Promise.resolve(known);
  let p = pending.get(url);
  if (!p) {
    p = (async () => {
      for (const c of candidates(url)) {
        try {
          return await measure(c.src, c.cors);
        } catch {
          // probar la siguiente forma
        }
      }
      return DEFAULT_PADS;
    })().then((pad) => {
      cache.set(url, pad);
      pending.delete(url);
      return pad;
    });
    pending.set(url, p);
  }
  return p;
}

export function useSpritePads(url: string | undefined): SpritePads | null {
  const [pads, setPads] = useState<SpritePads | null>(() => (url ? (cache.get(url) ?? null) : null));
  useEffect(() => {
    if (!url) return;
    let alive = true;
    const known = cache.get(url);
    if (known !== undefined) {
      setPads(known);
      return;
    }
    setPads(null);
    spritePads(url).then((v) => alive && setPads(v));
    return () => {
      alive = false;
    };
  }, [url]);
  return pads;
}

// Para todos los fotogramas de una animación: el pie se toma del primero (apoyo en la plataforma) y la cabeza
// del fotograma en que el dibujo llega más alto, para que la barra de vida no lo pise en ningún momento.
export function useAnimationPads(frames: string[] | undefined): SpritePads | null {
  const keyOf = frames?.join('|') ?? '';
  const [pads, setPads] = useState<SpritePads | null>(null);
  useEffect(() => {
    if (!frames?.length) return;
    let alive = true;
    const known = frames.map((f) => cache.get(f));
    if (known.every((k) => k !== undefined)) {
      setPads(combine(known as SpritePads[]));
      return;
    }
    setPads(null);
    Promise.all(frames.map((f) => spritePads(f))).then((all) => alive && setPads(combine(all)));
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [keyOf]);
  return pads;
}

function combine(all: SpritePads[]): SpritePads {
  return { bottom: all[0].bottom, top: Math.min(...all.map((p) => p.top)) };
}

export { DEFAULT_PADS };
