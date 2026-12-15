import { getVolume, isMusicOn, isMuted, subscribeSound } from '../lib/sound';

// Música y efectos de combate sintetizados con Web Audio (sin ficheros: todo se genera en el navegador).
// La música es una composición original de estilo 8 bits; los efectos imitan los sonidos clásicos de combate.

let ctx: AudioContext | null = null;
let master: GainNode | null = null;
let musicBus: GainNode | null = null;
let sfxBus: GainNode | null = null;

function audio(): AudioContext | null {
  if (typeof window === 'undefined' || !('AudioContext' in window)) return null;
  if (!ctx) {
    ctx = new AudioContext();
    master = ctx.createGain();
    musicBus = ctx.createGain();
    sfxBus = ctx.createGain();
    musicBus.connect(master);
    sfxBus.connect(master);
    master.connect(ctx.destination);
    applyVolume();
    subscribeSound(applyVolume);
  }
  if (ctx.state === 'suspended') ctx.resume().catch(() => undefined);
  return ctx;
}

function applyVolume() {
  if (!ctx || !master || !musicBus || !sfxBus) return;
  const v = isMuted() ? 0 : getVolume();
  master.gain.setTargetAtTime(v, ctx.currentTime, 0.02);
  musicBus.gain.setTargetAtTime(isMusicOn() ? 0.22 : 0, ctx.currentTime, 0.05);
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

// ---------- Música de combate (bucle de 8 compases en La menor, 144 bpm) ----------
const BPM = 144;
const EIGHTH = 60 / BPM / 2;

// [nota | null, duración en corcheas]; cada compás suma 8
const LEAD: [string | null, number][] = [
  ['A4', 2], ['C5', 1], ['E5', 1], ['A5', 2], ['G5', 1], ['E5', 1],
  ['F5', 2], ['E5', 1], ['C5', 1], ['A4', 3], [null, 1],
  ['G4', 2], ['B4', 1], ['D5', 1], ['G5', 2], ['F5', 1], ['D5', 1],
  ['E5', 3], ['D5', 1], ['C5', 1], ['B4', 1], ['G#4', 2],
  ['A4', 1], ['A4', 1], ['C5', 1], ['E5', 1], ['D5', 1], ['C5', 1], ['E5', 2],
  ['F5', 1], ['F5', 1], ['A5', 1], ['F5', 1], ['E5', 2], ['C5', 2],
  ['D5', 1], ['D5', 1], ['G5', 1], ['D5', 1], ['B4', 2], ['G4', 2],
  ['G#4', 2], ['B4', 2], ['E5', 2], ['D5', 1], ['B4', 1],
];
const ROOTS = ['A2', 'F2', 'G2', 'E2', 'A2', 'F2', 'G2', 'E2'];
const FIFTHS = ['E3', 'C3', 'D3', 'B2', 'E3', 'C3', 'D3', 'B2'];

// Secuencia aplanada por corcheas (64 pasos)
interface Step {
  lead: { note: string; len: number } | null;
  bass: string;
  kick: boolean;
  hat: boolean;
  snare: boolean;
}
const STEPS: Step[] = (() => {
  const steps: Step[] = [];
  const leadAt = new Map<number, { note: string; len: number }>();
  let pos = 0;
  for (const [note, len] of LEAD) {
    if (note) leadAt.set(pos, { note, len });
    pos += len;
  }
  for (let i = 0; i < 64; i++) {
    const bar = Math.floor(i / 8);
    const beat = i % 8;
    const root = ROOTS[bar];
    const octave = root.replace(/\d$/, (d) => String(Number(d) + 1));
    const pattern = [root, root, octave, root, root, octave, FIFTHS[bar], octave];
    steps.push({
      lead: leadAt.get(i) ?? null,
      bass: pattern[beat],
      kick: beat === 0 || beat === 4,
      snare: beat === 2 || beat === 6,
      hat: beat % 2 === 1,
    });
  }
  return steps;
})();

let musicTimer: number | null = null;
let nextTime = 0;
let stepIndex = 0;

function scheduleMusic() {
  const c = ctx;
  if (!c || !musicBus) return;
  while (nextTime < c.currentTime + 0.15) {
    const s = STEPS[stepIndex];
    if (s.lead) {
      tone(musicBus, nextTime, freq(s.lead.note), s.lead.len * EIGHTH * 0.92, 'square', 0.16);
    }
    tone(musicBus, nextTime, freq(s.bass), EIGHTH * 0.85, 'triangle', 0.32);
    if (s.kick) tone(musicBus, nextTime, 150, 0.12, 'sine', 0.5, 45);
    if (s.snare) noise(musicBus, nextTime, 0.1, 0.22, 3000, 'highpass');
    if (s.hat) noise(musicBus, nextTime, 0.03, 0.08, 8000, 'highpass');
    nextTime += EIGHTH;
    stepIndex = (stepIndex + 1) % STEPS.length;
  }
}

export function startMusic() {
  const c = audio();
  if (!c || musicTimer !== null) return;
  nextTime = c.currentTime + 0.1;
  stepIndex = 0;
  musicTimer = window.setInterval(scheduleMusic, 40);
}

export function stopMusic() {
  if (musicTimer !== null) {
    window.clearInterval(musicTimer);
    musicTimer = null;
  }
}
