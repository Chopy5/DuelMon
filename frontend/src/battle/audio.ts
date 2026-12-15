import { getVolume, isMuted, subscribeSound } from '../lib/sound';

// Efectos de combate sintetizados con Web Audio (sin ficheros: todo se genera en el navegador).
// No hay música de fondo: solo efectos, la fanfarria final y los gritos (lib/sound.ts).

let ctx: AudioContext | null = null;
let master: GainNode | null = null;
let sfxBus: GainNode | null = null;

function audio(): AudioContext | null {
  if (typeof window === 'undefined' || !('AudioContext' in window)) return null;
  if (!ctx) {
    ctx = new AudioContext();
    master = ctx.createGain();
    sfxBus = ctx.createGain();
    sfxBus.connect(master);
    master.connect(ctx.destination);
    applyVolume();
    subscribeSound(applyVolume);
  }
  if (ctx.state === 'suspended') ctx.resume().catch(() => undefined);
  return ctx;
}

function applyVolume() {
  if (!ctx || !master || !sfxBus) return;
  const v = isMuted() ? 0 : getVolume();
  master.gain.setTargetAtTime(v, ctx.currentTime, 0.02);
  sfxBus.gain.setTargetAtTime(0.55, ctx.currentTime, 0.02);
}

// Los navegadores solo dejan sonar audio tras un clic: se llama desde los botones del combate
export function unlockAudio() {
  audio();
}

// ---------- Utilidades de síntesis ----------
function freq(note: string): number {
  const m = note.match(/^([A-G])(#|b)?(\d)$/);
  if (!m) return 440;
  const base: Record<string, number> = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 };
  let semis = base[m[1]] + (m[2] === '#' ? 1 : m[2] === 'b' ? -1 : 0);
  semis += (Number(m[3]) + 1) * 12;
  return 440 * Math.pow(2, (semis - 69) / 12);
}

function tone(
  bus: GainNode,
  at: number,
  f: number,
  dur: number,
  type: OscillatorType,
  gain: number,
  slideTo?: number,
) {
  const c = ctx!;
  const osc = c.createOscillator();
  const g = c.createGain();
  osc.type = type;
  osc.frequency.setValueAtTime(f, at);
  if (slideTo) osc.frequency.exponentialRampToValueAtTime(Math.max(20, slideTo), at + dur);
  g.gain.setValueAtTime(0.0001, at);
  g.gain.exponentialRampToValueAtTime(gain, at + 0.008);
  g.gain.exponentialRampToValueAtTime(0.0001, at + dur);
  osc.connect(g).connect(bus);
  osc.start(at);
  osc.stop(at + dur + 0.02);
}

let noiseBuffer: AudioBuffer | null = null;
function noise(bus: GainNode, at: number, dur: number, gain: number, filterFreq: number, filterType: BiquadFilterType = 'lowpass', sweepTo?: number) {
  const c = ctx!;
  if (!noiseBuffer) {
    noiseBuffer = c.createBuffer(1, c.sampleRate, c.sampleRate);
    const data = noiseBuffer.getChannelData(0);
    for (let i = 0; i < data.length; i++) data[i] = Math.random() * 2 - 1;
  }
  const src = c.createBufferSource();
  src.buffer = noiseBuffer;
  const filter = c.createBiquadFilter();
  filter.type = filterType;
  filter.frequency.setValueAtTime(filterFreq, at);
  if (sweepTo) filter.frequency.exponentialRampToValueAtTime(sweepTo, at + dur);
  const g = c.createGain();
  g.gain.setValueAtTime(gain, at);
  g.gain.exponentialRampToValueAtTime(0.0001, at + dur);
  src.connect(filter).connect(g).connect(bus);
  src.start(at);
  src.stop(at + dur + 0.02);
}

// ---------- Efectos ----------
export type Sfx =
  | 'hit'
  | 'hit-super'
  | 'hit-weak'
  | 'miss'
  | 'stat-up'
  | 'stat-down'
  | 'ball'
  | 'faint'
  | 'heal'
  | 'status'
  | 'crit'
  | 'select'
  | 'charge';

export function sfx(kind: Sfx) {
  const c = audio();
  if (!c || !sfxBus || isMuted()) return;
  const t = c.currentTime + 0.01;
  const bus = sfxBus;
  switch (kind) {
    case 'hit':
      noise(bus, t, 0.16, 0.7, 2200);
      tone(bus, t, 160, 0.12, 'square', 0.25, 60);
      break;
    case 'hit-super':
      noise(bus, t, 0.22, 0.9, 3500);
      tone(bus, t, 220, 0.18, 'square', 0.3, 50);
      noise(bus, t + 0.09, 0.18, 0.6, 2500);
      break;
    case 'hit-weak':
      noise(bus, t, 0.12, 0.45, 900);
      tone(bus, t, 110, 0.1, 'triangle', 0.25, 70);
      break;
    case 'miss':
      noise(bus, t, 0.3, 0.35, 600, 'bandpass', 4000);
      break;
    case 'stat-up':
      ['C5', 'E5', 'G5', 'C6'].forEach((n, i) => tone(bus, t + i * 0.06, freq(n), 0.12, 'square', 0.12));
      break;
    case 'stat-down':
      ['C6', 'G5', 'E5', 'C5'].forEach((n, i) => tone(bus, t + i * 0.06, freq(n), 0.12, 'square', 0.12));
      break;
    case 'ball':
      tone(bus, t, 1400, 0.05, 'square', 0.15);
      tone(bus, t + 0.05, 700, 0.18, 'triangle', 0.25, 1800);
      noise(bus, t + 0.05, 0.12, 0.25, 6000, 'highpass');
      break;
    case 'faint':
      tone(bus, t, 420, 0.6, 'triangle', 0.35, 70);
      noise(bus, t + 0.45, 0.25, 0.5, 400);
      break;
    case 'heal':
      ['E5', 'G#5', 'B5', 'E6', 'G#6'].forEach((n, i) => tone(bus, t + i * 0.05, freq(n), 0.16, 'triangle', 0.18));
      break;
    case 'status':
      for (let i = 0; i < 4; i++) tone(bus, t + i * 0.07, i % 2 ? 330 : 440, 0.08, 'square', 0.1);
      break;
    case 'crit':
      tone(bus, t, 1760, 0.1, 'square', 0.15);
      tone(bus, t + 0.06, 2637, 0.15, 'square', 0.12);
      break;
    case 'select':
      tone(bus, t, 1046, 0.05, 'square', 0.08);
      break;
    case 'charge':
      tone(bus, t, 200, 0.5, 'sawtooth', 0.08, 900);
      break;
  }
}

// ---------- Fanfarria de fin de combate ----------
export function jingle(win: boolean) {
  const c = audio();
  if (!c || !sfxBus || isMuted()) return;
  const t = c.currentTime + 0.05;
  const notes = win
    ? [['C5', 0.12], ['E5', 0.12], ['G5', 0.12], ['C6', 0.36], ['G5', 0.12], ['C6', 0.6]]
    : [['A4', 0.25], ['F4', 0.25], ['D4', 0.25], ['C#4', 0.7]];
  let at = t;
  for (const [n, d] of notes as [string, number][]) {
    tone(sfxBus, at, freq(n), d * 0.95, 'square', 0.14);
    tone(sfxBus, at, freq(n) / 2, d * 0.95, 'triangle', 0.18);
    at += d;
  }
}
