import { ApiError, NetworkError } from '../api/client';
import type {
  BattleMode,
  MoveClass,
  MoveEffect,
  PokemonType,
  PrimaryStatusType,
  SideConditionType,
  StatType,
  Target,
  VolatileStatusType,
} from '../api/types';

// ---------- Tipos ----------
export const TYPE_NAMES: Record<PokemonType, string> = {
  normal: 'Normal',
  fire: 'Fuego',
  water: 'Agua',
  grass: 'Planta',
  electric: 'Eléctrico',
  ice: 'Hielo',
  fighting: 'Lucha',
  poison: 'Veneno',
  ground: 'Tierra',
  flying: 'Volador',
  psychic: 'Psíquico',
  bug: 'Bicho',
  rock: 'Roca',
  ghost: 'Fantasma',
  dragon: 'Dragón',
};

export const TYPE_COLORS: Record<PokemonType, string> = {
  normal: '#A8A878',
  fire: '#F08030',
  water: '#6890F0',
  grass: '#78C850',
  electric: '#F8D030',
  ice: '#98D8D8',
  fighting: '#C03028',
  poison: '#A040A0',
  ground: '#E0C068',
  flying: '#A890F0',
  psychic: '#F85888',
  bug: '#A8B820',
  rock: '#B8A038',
  ghost: '#705898',
  dragon: '#7038F8',
};

export const ALL_TYPES = Object.keys(TYPE_NAMES) as PokemonType[];

export function typeName(t: string): string {
  return TYPE_NAMES[t as PokemonType] ?? t;
}

// ---------- Categorías ----------
export const CATEGORY_NAMES: Record<MoveClass, string> = {
  physical: 'Físico',
  special: 'Especial',
  status: 'Estado',
};

export function categoryName(c: string): string {
  return CATEGORY_NAMES[c as MoveClass] ?? c;
}

// ---------- Estadísticas ----------
export const STAT_ORDER: StatType[] = ['hp', 'atk', 'def', 'spa', 'spd', 'spe'];
export const STAT_SHORT: Record<StatType, string> = {
  hp: 'PS',
  atk: 'Atq',
  def: 'Def',
  spa: 'AtE',
  spd: 'DfE',
  spe: 'Vel',
};
// Con artículo, para frases ("la Velocidad", "el Ataque")
export const STAT_WITH_ARTICLE: Record<StatType, string> = {
  hp: 'los PS',
  atk: 'el Ataque',
  def: 'la Defensa',
  spa: 'el Ataque Especial',
  spd: 'la Defensa Especial',
  spe: 'la Velocidad',
};

export const STAT_NAMES: Record<StatType, string> = {
  hp: 'PS',
  atk: 'Ataque',
  def: 'Defensa',
  spa: 'Ataque Especial',
  spd: 'Defensa Especial',
  spe: 'Velocidad',
};

// Color de la barra de una estadística base (misma escala que usa la dex clásica)
export function statColor(value: number): string {
  const hue = Math.min(Math.floor((value * 180) / 255), 180);
  return `hsl(${hue}, 85%, 45%)`;
}

// ---------- Estados ----------
export const STATUS_SHORT: Record<PrimaryStatusType, string> = {
  burn: 'QUE',
  freeze: 'CON',
  paralysis: 'PAR',
  poison: 'ENV',
  toxic: 'TÓX',
  sleep: 'DOR',
};
export const STATUS_NAMES: Record<PrimaryStatusType, string> = {
  burn: 'quemadura',
  freeze: 'congelación',
  paralysis: 'parálisis',
  poison: 'envenenamiento',
  toxic: 'envenenamiento grave',
  sleep: 'sueño',
};
export const VOLATILE_NAMES: Record<VolatileStatusType, string> = {
  confusion: 'Confusión',
  'leech-seed': 'Drenadoras',
};
export const SIDE_CONDITION_NAMES: Record<SideConditionType, string> = {
  'light-screen': 'Pantalla de Luz',
  reflect: 'Reflejo',
};

export const TARGET_NAMES: Record<Target, string> = {
  self: 'El usuario',
  foe: 'Un rival',
  'ally-side': 'Su equipo',
  'foe-side': 'El equipo rival',
};

export const MODE_NAMES: Record<BattleMode, string> = {
  random: 'Aleatorio',
  'user-teams': 'Equipos propios',
};

// ---------- Efectos de movimientos ----------
function immune(types: PokemonType[] | null): string {
  return types && types.length ? ` No afecta a tipo ${types.map(typeName).join(' ni ')}.` : '';
}

function pct(fraction: number): string {
  return `${Math.round(fraction * 100)} %`;
}

function withChance(chance: number, what: string): string {
  return chance >= 100 ? `Provoca ${what}` : `${chance} % de probabilidad de causar ${what}`;
}

export function describeEffect(e: MoveEffect): string {
  switch (e.type) {
    case 'stat-change': {
      const who = e.target === 'self' ? 'del usuario' : 'del objetivo';
      const amount = Math.abs(e.stages) === 1 ? '1 nivel' : `${Math.abs(e.stages)} niveles`;
      const stat = STAT_WITH_ARTICLE[e.stat];
      if (e.chance < 100) {
        return `${e.chance} % de probabilidad de que ${stat} ${who} ${e.stages > 0 ? 'suba' : 'baje'} ${amount}.`;
      }
      const sentence = `${stat} ${who} ${e.stages > 0 ? 'sube' : 'baja'} ${amount}.`;
      return sentence.charAt(0).toUpperCase() + sentence.slice(1);
    }
    case 'primary-status':
      return `${withChance(e.chance, STATUS_NAMES[e.status])}.${immune(e.immuneTypes)}`;
    case 'volatile-status':
      return `${withChance(e.chance, VOLATILE_NAMES[e.status].toLowerCase())}.${immune(e.immuneTypes)}`;
    case 'flinch':
      return `${e.chance} % de probabilidad de hacer retroceder al objetivo.`;
    case 'multi-hit':
      return e.minHits === e.maxHits
        ? `Golpea ${e.minHits} veces seguidas.`
        : `Golpea de ${e.minHits} a ${e.maxHits} veces seguidas.`;
    case 'recoil':
      return `El usuario recibe un ${pct(e.fraction)} del daño causado.`;
    case 'drain':
      return `El usuario recupera un ${pct(e.fraction)} del daño causado.`;
    case 'heal':
      return `El usuario recupera un ${pct(e.fraction)} de sus PS máximos.`;
    case 'fixed-damage':
      return `${fixedDamageText(e.value)}${immune(e.immuneTypes)}`;
    case 'side-condition':
      return `Activa ${SIDE_CONDITION_NAMES[e.condition]} durante ${e.duration} turnos.`;
    case 'ohko':
      return `Debilita al objetivo de un golpe si acierta.${immune(e.immuneTypes)}`;
    case 'high-crit':
      return 'Alta probabilidad de golpe crítico.';
    case 'charge':
      return 'Carga energía en el primer turno y ataca en el segundo.';
    case 'recharge':
      return 'El usuario debe descansar el turno siguiente.';
    case 'self-faint':
      return 'El usuario se debilita al usarlo.';
  }
}

function fixedDamageText(value: string): string {
  if (/^\d+$/.test(value)) return `Causa siempre ${value} PS de daño.`;
  if (value === 'level') return 'Causa tanto daño como el nivel del usuario.';
  return `Daño fijo (${value}).`;
}

// ---------- Fechas ----------
const dateFmt = new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'long', year: 'numeric' });
const dateTimeFmt = new Intl.DateTimeFormat('es-ES', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
});

export function formatDate(iso: string): string {
  return dateFmt.format(new Date(iso));
}

export function formatDateTime(iso: string): string {
  return dateTimeFmt.format(new Date(iso));
}

// "4:32" hasta una fecha (para caducidades)
export function countdown(iso: string, now: number): string {
  const ms = new Date(iso).getTime() - now;
  if (ms <= 0) return '0:00';
  const total = Math.floor(ms / 1000);
  const d = Math.floor(total / 86400);
  if (d >= 1) return `${d} d`;
  const h = Math.floor(total / 3600);
  if (h >= 1) return `${h} h`;
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}

// ---------- Errores ----------
export function errorMessage(e: unknown): string {
  if (e instanceof NetworkError) return e.message;
  if (e instanceof ApiError) {
    if (e.status === 429) {
      return `Has hecho demasiadas peticiones seguidas. Espera ${e.retryAfter ?? 60} s y vuelve a intentarlo.`;
    }
    if (e.status === 503) {
      return `El servidor está ocupado. Vuelve a intentarlo en ${e.retryAfter ?? 2} s.`;
    }
    if (e.status >= 500) return 'Error interno del servidor. Inténtalo de nuevo más tarde.';
    const extra = e.problem.errors?.length ? ` ${e.problem.errors.join(' ')}` : '';
    return (e.problem.detail || e.problem.title || `Error ${e.status}`) + extra;
  }
  if (e instanceof Error) return e.message;
  return 'Ha ocurrido un error inesperado.';
}

// Errores de validación por campo (422 request-body-validation-error / query-validation-error)
export function fieldErrors(e: unknown): Record<string, string[]> {
  if (e instanceof ApiError) {
    return e.problem.invalidFields ?? e.problem.invalidParams ?? {};
  }
  return {};
}

export function isStatus(e: unknown, ...statuses: number[]): boolean {
  return e instanceof ApiError && statuses.includes(e.status);
}
