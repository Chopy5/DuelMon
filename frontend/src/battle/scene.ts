import type {
  BattleEvent,
  BattleView,
  PlayerSlot,
  PrimaryStatusType,
  SideConditionType,
  StatType,
  VolatileStatusType,
} from '../api/types';
import { SIDE_CONDITION_NAMES, STAT_WITH_ARTICLE } from '../lib/format';

// Estado que se pinta en el campo de batalla. Se construye aplicando los eventos uno a uno
// (así se pueden animar) y al terminar cada tanda se corrige con la vista oficial de la API.

export interface SideScene {
  speciesId: string | null;
  name: string;
  hp: number; // porcentaje 0-100
  status: PrimaryStatusType | null;
  fainted: boolean;
  volatiles: VolatileStatusType[];
  stages: Partial<Record<StatType, number>>;
  conditions: SideConditionType[];
}

export interface Scene {
  p1: SideScene;
  p2: SideScene;
  turn: number;
  ended: boolean;
}

const emptySide = (): SideScene => ({
  speciesId: null,
  name: '',
  hp: 100,
  status: null,
  fainted: false,
  volatiles: [],
  stages: {},
  conditions: [],
});

export const emptyScene = (): Scene => ({ p1: emptySide(), p2: emptySide(), turn: 0, ended: false });

// PS en porcentaje (0-100). Si le queda algo de vida nunca sale 0 %
export function hpPercent(hp: number, maxHp: number): number {
  if (maxHp <= 0 || hp <= 0) return 0;
  return Math.max(1, Math.round((hp / maxHp) * 100));
}

export function other(side: PlayerSlot): PlayerSlot {
  return side === 'p1' ? 'p2' : 'p1';
}

function patch(scene: Scene, side: PlayerSlot, change: Partial<SideScene>): Scene {
  return { ...scene, [side]: { ...scene[side], ...change } };
}

export function applyEvent(scene: Scene, e: BattleEvent): Scene {
  switch (e.type) {
    case 'turn-started':
      return { ...scene, turn: e.turn };
    case 'switched-in':
      return patch(scene, e.side, {
        speciesId: e.speciesId,
        name: e.name,
        hp: e.hpPercent,
        fainted: false,
        volatiles: [],
        stages: {},
        // El estado principal se conserva al cambiar, pero el evento no lo trae: lo corrige la vista
        status: null,
      });
    case 'fainted':
      return patch(scene, e.side, { fainted: true, hp: 0 });
    case 'damaged':
    case 'healed':
      return patch(scene, e.side, { hp: e.hpPercent });
    case 'stat-changed': {
      const prev = scene[e.side].stages[e.stat] ?? 0;
      const next = Math.max(-6, Math.min(6, prev + e.stages));
      return patch(scene, e.side, { stages: { ...scene[e.side].stages, [e.stat]: next } });
    }
    case 'status-inflicted':
      return patch(scene, e.side, { status: e.status });
    case 'status-cured':
      return patch(scene, e.side, { status: null });
    case 'volatile-started':
      return patch(scene, e.side, { volatiles: [...scene[e.side].volatiles.filter((v) => v !== e.status), e.status] });
    case 'volatile-ended':
      return patch(scene, e.side, { volatiles: scene[e.side].volatiles.filter((v) => v !== e.status) });
    case 'side-condition-started':
      return patch(scene, e.side, { conditions: [...scene[e.side].conditions.filter((c) => c !== e.condition), e.condition] });
    case 'side-condition-ended':
      return patch(scene, e.side, { conditions: scene[e.side].conditions.filter((c) => c !== e.condition) });
    case 'battle-ended':
      return { ...scene, ended: true };
    default:
      return scene;
  }
}

// La vista de la API manda: corrige lo que los eventos no cuentan (estado al cambiar, PS…)
export function syncWithView(scene: Scene, view: BattleView): Scene {
  const you = view.you;
  const opp = other(you);
  const own = view.own.team[view.own.activeIndex];
  const stagesOf = (list: { stat: StatType; stages: number }[]) =>
    Object.fromEntries(list.map((s) => [s.stat, s.stages])) as Partial<Record<StatType, number>>;
  const next: Scene = { ...scene, turn: view.turn, ended: view.phase === 'finished' };
  if (own) {
    next[you] = {
      speciesId: own.speciesId,
      name: own.name,
      hp: hpPercent(own.hp, own.maxHp),
      status: own.status,
      fainted: own.fainted,
      volatiles: own.volatileStatuses,
      stages: stagesOf(own.stages),
      conditions: view.own.conditions,
    };
  }
  const o = view.opponent.active;
  next[opp] = {
    speciesId: o.speciesId,
    name: o.name,
    hp: o.hpPercent,
    status: o.status,
    fainted: o.hpPercent <= 0,
    volatiles: o.volatileStatuses,
    stages: stagesOf(o.stages),
    conditions: view.opponent.conditions,
  };
  return next;
}

// ---------- Texto del registro ----------
export type LogKind = 'turn' | 'move' | 'text' | 'minor' | 'good' | 'bad' | 'big' | 'start';

export interface LogLine {
  id: string;
  kind: LogKind;
  text: string;
  strong?: string; // parte del texto que va en negrita (el nombre del movimiento)
}

interface Names {
  you: PlayerSlot;
  yourName: string;
  opponentName: string;
}

// "Charizard" si es tuyo, "Blastoise rival" si es del otro (como "the opposing" de los combates clásicos)
function poke(scene: Scene, side: PlayerSlot, names: Names): string {
  const n = scene[side].name || 'El Pokémon';
  return side === names.you ? n : `${n} rival`;
}

function trainer(side: PlayerSlot, names: Names): string {
  return side === names.you ? names.yourName : names.opponentName;
}

function capitalize(s: string): string {
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function stageText(stages: number, plural: boolean): string {
  const abs = Math.abs(stages);
  const verb = stages > 0 ? (plural ? 'subieron' : 'subió') : plural ? 'bajaron' : 'bajó';
  return abs === 1 ? verb : abs === 2 ? `${verb} mucho` : `${verb} muchísimo`;
}

const STATUS_START: Record<PrimaryStatusType, string> = {
  burn: 'se ha quemado',
  freeze: 'se ha congelado',
  paralysis: 'está paralizado. Quizás no pueda moverse',
  poison: 'ha sido envenenado',
  toxic: 'ha sido gravemente envenenado',
  sleep: 'se ha dormido',
};
const STATUS_END: Record<PrimaryStatusType, string> = {
  burn: 'ya no está quemado',
  freeze: 'se ha descongelado',
  paralysis: 'ya no está paralizado',
  poison: 'ya no está envenenado',
  toxic: 'ya no está envenenado',
  sleep: 'se ha despertado',
};

// `before` es la escena ANTES de aplicar el evento (para nombres y PS perdidos)
export function describe(before: Scene, e: BattleEvent, names: Names): { kind: LogKind; text: string; strong?: string } | null {
  const P = (side: PlayerSlot) => poke(before, side, names);
  switch (e.type) {
    case 'battle-started':
      return { kind: 'start', text: `¡Comienza el combate entre ${trainer('p1', names)} y ${trainer('p2', names)}!` };
    case 'turn-started':
      return { kind: 'turn', text: `Turno ${e.turn}` };
    case 'switched-in': {
      // Si el anterior seguía en pie, es un cambio: primero se retira
      const prev = before[e.side];
      const withdrew = prev.speciesId && !prev.fainted ? prev.name : null;
      if (e.side === names.you) {
        return { kind: 'text', text: `${withdrew ? `¡${withdrew}, vuelve! ` : ''}¡Adelante, ${e.name}!` };
      }
      return {
        kind: 'text',
        text: `${withdrew ? `${names.opponentName} ha retirado a ${withdrew}. ` : ''}${names.opponentName} ha sacado a ${e.name}.`,
      };
    }
    case 'move-used':
      return { kind: 'move', text: `¡${P(e.side)} usó ${e.moveName}!`, strong: e.moveName };
    case 'move-missed':
      return { kind: 'text', text: `¡${P(other(e.side))} esquivó el ataque!` };
    case 'move-failed':
      return { kind: 'text', text: '¡Pero falló!' };
    case 'cannot-move': {
      const r: Record<typeof e.reason, string> = {
        sleep: `${P(e.side)} está profundamente dormido.`,
        freeze: `${P(e.side)} está congelado y no puede moverse.`,
        paralysis: `¡${P(e.side)} está paralizado! No puede moverse.`,
        flinch: `¡${P(e.side)} retrocedió y no pudo atacar!`,
        recharge: `${P(e.side)} necesita recuperarse.`,
      };
      return { kind: 'text', text: r[e.reason] };
    }
    case 'charging':
      return { kind: 'text', text: `${P(e.side)} está cogiendo fuerzas.` };
    case 'multi-hit-count':
      return { kind: 'text', text: `¡Golpeó ${e.hits} ${e.hits === 1 ? 'vez' : 'veces'}!` };
    case 'critical-hit':
      return { kind: 'big', text: '¡Un golpe crítico!' };
    case 'move-effectiveness':
      return e.level === 'super-effective'
        ? { kind: 'big', text: '¡Es súper eficaz!' }
        : e.level === 'not-very-effective'
          ? { kind: 'text', text: 'No es muy eficaz…' }
          : { kind: 'text', text: `No afecta a ${P(e.target)}…` };
    case 'damaged': {
      const lost = Math.max(0, before[e.side].hp - e.hpPercent);
      const amount = `(${P(e.side)} ha perdido un ${lost} % de su vida)`;
      switch (e.cause) {
        case 'move':
          return { kind: 'minor', text: amount };
        case 'recoil':
          return { kind: 'text', text: `${P(e.side)} también se ha hecho daño. ${amount}` };
        case 'confusion':
          return { kind: 'text', text: `¡Está tan confuso que se ha herido a sí mismo! ${amount}` };
        case 'burn':
          return { kind: 'text', text: `${P(e.side)} se resiente de la quemadura. ${amount}` };
        case 'poison':
        case 'toxic':
          return { kind: 'text', text: `${P(e.side)} sufre por el veneno. ${amount}` };
        case 'leech-seed':
          return { kind: 'text', text: `Las drenadoras restan salud a ${P(e.side)}. ${amount}` };
      }
      return null;
    }
    case 'healed': {
      const gained = Math.max(0, e.hpPercent - before[e.side].hp);
      const amount = `(+${gained} % de vida)`;
      if (e.cause === 'drain') return { kind: 'good', text: `¡${P(other(e.side))} ha perdido energía! ${P(e.side)} la absorbe. ${amount}` };
      if (e.cause === 'leech-seed') return { kind: 'good', text: `${P(e.side)} recupera salud gracias a las drenadoras. ${amount}` };
      return { kind: 'good', text: `${P(e.side)} ha recuperado salud. ${amount}` };
    }
    case 'fainted':
      return { kind: 'bad', text: `¡${P(e.side)} se ha debilitado!` };
    case 'switch-required':
      return e.side === names.you ? { kind: 'minor', text: 'Elige qué Pokémon sacar.' } : null;
    case 'stat-changed':
      return {
        kind: e.stages > 0 ? 'good' : e.stages < 0 ? 'bad' : 'text',
        text: e.stages === 0
          ? `¡${capitalize(STAT_WITH_ARTICLE[e.stat])} de ${P(e.side)} ${e.stat === 'hp' ? 'no pueden' : 'no puede'} cambiar más!`
          : `¡${capitalize(STAT_WITH_ARTICLE[e.stat])} de ${P(e.side)} ${stageText(e.stages, e.stat === 'hp')}!`,
      };
    case 'status-inflicted':
      return { kind: 'bad', text: `¡${P(e.side)} ${STATUS_START[e.status]}!` };
    case 'status-cured':
      return { kind: 'good', text: `${P(e.side)} ${STATUS_END[e.status]}.` };
    case 'volatile-started':
      return e.status === 'confusion'
        ? { kind: 'bad', text: `¡${P(e.side)} se encuentra confuso!` }
        : { kind: 'bad', text: `¡${P(e.side)} ha sido infectado por las drenadoras!` };
    case 'volatile-ended':
      return e.status === 'confusion'
        ? { kind: 'text', text: `${P(e.side)} ya no está confuso.` }
        : { kind: 'text', text: `${P(e.side)} se ha librado de las drenadoras.` };
    case 'side-condition-started':
      return {
        kind: 'good',
        text: `¡${SIDE_CONDITION_NAMES[e.condition]} protege al equipo ${e.side === names.you ? 'aliado' : 'rival'}!`,
      };
    case 'side-condition-ended':
      return {
        kind: 'text',
        text: `${SIDE_CONDITION_NAMES[e.condition]} del equipo ${e.side === names.you ? 'aliado' : 'rival'} se ha agotado.`,
      };
    case 'battle-ended': {
      if (e.reason === 'timeout') return { kind: 'big', text: 'El combate ha terminado en empate por inactividad.' };
      if (!e.winner) return { kind: 'big', text: 'El combate ha terminado en empate.' };
      const loser = trainer(other(e.winner), names);
      const prefix = e.reason === 'forfeit' ? `${loser} se ha rendido. ` : '';
      return { kind: 'big', text: `${prefix}¡${trainer(e.winner, names)} ha ganado el combate!` };
    }
  }
}
