// Gritos de los Pokémon. Volumen y silencio se guardan en el navegador.

const VOLUME_KEY = 'duelmon.volume';
const MUTE_KEY = 'duelmon.muted';
const MUSIC_KEY = 'duelmon.music';

function readNumber(key: string, fallback: number): number {
  try {
    const v = Number(localStorage.getItem(key));
    return localStorage.getItem(key) !== null && Number.isFinite(v) ? v : fallback;
  } catch {
    return fallback;
  }
}

let volume = Math.min(1, Math.max(0, readNumber(VOLUME_KEY, 0.5)));
let muted = readNumber(MUTE_KEY, 0) === 1;
let musicOn = readNumber(MUSIC_KEY, 1) === 1;
const listeners = new Set<() => void>();

export function getVolume(): number {
  return volume;
}

export function isMuted(): boolean {
  return muted;
}

export function setVolume(v: number) {
  volume = Math.min(1, Math.max(0, v));
  try {
    localStorage.setItem(VOLUME_KEY, String(volume));
  } catch {
    // sin almacenamiento: solo dura esta visita
  }
  listeners.forEach((l) => l());
}

export function setMuted(m: boolean) {
  muted = m;
  try {
    localStorage.setItem(MUTE_KEY, m ? '1' : '0');
  } catch {
    // sin almacenamiento
  }
  listeners.forEach((l) => l());
}

export function isMusicOn(): boolean {
  return musicOn;
}

export function setMusicOn(on: boolean) {
  musicOn = on;
  try {
    localStorage.setItem(MUSIC_KEY, on ? '1' : '0');
  } catch {
    // sin almacenamiento
  }
  listeners.forEach((l) => l());
}

export function subscribeSound(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

// rate < 1 = más grave y lento (el grito al debilitarse)
export function playCry(url: string | undefined, rate = 1): void {
  if (!url || muted || volume <= 0) return;
  try {
    const audio = new Audio(url);
    audio.volume = volume;
    audio.playbackRate = rate;
    // Sin conservar el tono: al bajar la velocidad el grito suena más grave
    (audio as HTMLAudioElement & { preservesPitch?: boolean }).preservesPitch = false;
    audio.play().catch(() => undefined); // el navegador puede bloquear el audio hasta que el usuario interactúe
  } catch {
    // Audio no disponible
  }
}
