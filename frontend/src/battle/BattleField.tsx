import type { CSSProperties } from 'react';
import type { PlayerSlot, SpeciesSummary } from '../api/types';
import AnimatedSprite from '../components/AnimatedSprite';
import { SIDE_CONDITION_NAMES, STATUS_NAMES, STATUS_SHORT, STAT_SHORT, VOLATILE_NAMES } from '../lib/format';
import { Tooltip, TypeBadges } from '../components/ui';
import type { Scene, SideScene } from './scene';
import { DEFAULT_PADS, useAnimationPads, type SpritePads } from '../lib/spriteBaseline';

export type AnimName = 'enter' | 'attack' | 'hit' | 'hurt' | 'faint' | 'shiver' | 'withdraw' | '';

export interface Fx {
  id: number;
  kind: 'projectile' | 'aura' | 'banner' | 'float' | 'flash' | 'arrows';
  from?: PlayerSlot; // proyectil: quién lanza
  side?: PlayerSlot; // aura/flotante: sobre quién
  color?: string;
  text?: string;
  tone?: 'good' | 'bad' | 'neutral';
  up?: boolean;
}

interface Props {
  scene: Scene;
  you: PlayerSlot;
  species: Map<string, SpeciesSummary> | undefined;
  anims: Record<PlayerSlot, { name: AnimName; n: number }>;
  fx: Fx[];
  opponentName: string;
  turn: number;
  message: string | null; // última frase del registro, en la barra inferior del campo
  background: string; // escenario (clase bg-…)
  intro: {
    phase: 'show' | 'leave';
    opponentAvatar?: string;
    youCount: number;
    opponentCount: number;
  } | null;
}

// Posición de cada Pokémon en el campo (% del ancho y del alto; el campo es siempre 16:9).
// «bottom» es donde pisa: el sprite se baja lo que mida su aire transparente inferior.
// Las dos placas de vida miden lo mismo (bar). Los sprites son algo más pequeños que el hueco disponible
// para que, con las animaciones, nunca lleguen a la placa.
const GEOMETRY = {
  far: { left: 63.5, bottom: 35.5, width: 19.5, bar: 33 },
  near: { left: 15.25, bottom: -3, width: 22.5, bar: 33 },
} as const;
const FIELD_RATIO = 16 / 9;
// Lo que más sube cada Pokémon al animarse, en fracción de su altura: el tuyo se lanza hacia arriba al
// atacar (lunge-near: −10 %) y los dos crecen un poco al entrar (rebote de mon-enter, ~9 %). Más un hueco fijo.
const RISE = { near: 0.1, far: 0.09 } as const;
const GAP = 2; // % del alto del campo

// Dónde va la barra: con su borde de abajo justo encima de la cabeza (lo alto del dibujo, no del sprite),
// centrada sobre el Pokémon. Está anclada por abajo: si aparecen estados (que van debajo de la barra de
// vida) la placa crece hacia arriba y nunca tapa al Pokémon.
function barPosition(pos: 'near' | 'far', pads: SpritePads | null): { left: string; bottom: string; width: string } {
  const g = GEOMETRY[pos];
  const p = pads ?? DEFAULT_PADS;
  const spriteHeight = g.width * FIELD_RATIO; // en % del alto del campo
  const headTop = g.bottom + spriteHeight * (1 - p.top - p.bottom);
  const maxBottom = pos === 'far' ? 80 : 58; // que el nombre y la barra nunca se salgan por arriba
  const bottom = Math.min(headTop + spriteHeight * RISE[pos] + GAP, maxBottom);
  const left = Math.min(Math.max(g.left + g.width / 2 - g.bar / 2, 1), 99 - g.bar);
  return { left: `${left}%`, bottom: `${bottom}%`, width: `${g.bar}%` };
}

// Escenarios disponibles: cada combate usa uno elegido al azar a partir de su id
// (así es aleatorio entre combates pero no cambia al recargar la página)
export const BACKGROUNDS = ['meadow', 'beach', 'cave', 'snow', 'sunset', 'arena', 'night'] as const;

export function backgroundFor(battleId: string): string {
  let h = 0;
  for (let i = 0; i < battleId.length; i++) h = (h * 31 + battleId.charCodeAt(i)) >>> 0;
  return BACKGROUNDS[h % BACKGROUNDS.length];
}

// Campo de batalla: rival arriba a la derecha (de frente), tu Pokémon abajo a la izquierda (de espaldas)
export default function BattleField(props: Props) {
  const { scene, you, species, anims, fx, opponentName, turn, intro, message, background } = props;
  const opp: PlayerSlot = you === 'p1' ? 'p2' : 'p1';
  const pos = (side: PlayerSlot) => (side === you ? 'near' : 'far');
  const farFrames = scene[opp].speciesId ? species?.get(scene[opp].speciesId!)?.sprites.front : undefined;
  const nearFrames = scene[you].speciesId ? species?.get(scene[you].speciesId!)?.sprites.back : undefined;
  const farPads = useAnimationPads(farFrames);
  const nearPads = useAnimationPads(nearFrames);

  return (
    <div className={`battle-field bg-${background}`}>
      <div className="bf-sky" />
      <div className="bf-ground" />
      <div className="bf-platform bf-platform-far" />
      <div className="bf-platform bf-platform-near" />

      {turn > 0 ? (
        <div className="bf-turn" key={turn}>
          Turno {turn}
        </div>
      ) : null}

      <Mon side={opp} pos="far" data={scene[opp]} species={species} anim={anims[opp]} pads={farPads} />
      <Mon side={you} pos="near" data={scene[you]} species={species} anim={anims[you]} pads={nearPads} />

      <StatBar pos="far" data={scene[opp]} pads={farPads} />
      <StatBar pos="near" data={scene[you]} pads={nearPads} />

      <Conditions pos="far" data={scene[opp]} />
      <Conditions pos="near" data={scene[you]} />
      {scene[opp].conditions.map((c) => (
        <div key={`far-${c}`} className={`bf-wall bf-wall-far wall-${c}`} />
      ))}
      {scene[you].conditions.map((c) => (
        <div key={`near-${c}`} className={`bf-wall bf-wall-near wall-${c}`} />
      ))}

      {intro ? <Intro intro={intro} opponentName={opponentName} /> : null}

      {message && !intro ? (
        <div className="bf-message" key={message}>
          {message}
        </div>
      ) : null}

      {fx.map((f) => (
        <FxView key={f.id} fx={f} pos={pos} />
      ))}
    </div>
  );
}

function Mon({
  pos,
  data,
  species,
  anim,
  pads,
}: {
  side: PlayerSlot;
  pos: 'near' | 'far';
  data: SideScene;
  species: Map<string, SpeciesSummary> | undefined;
  anim: { name: AnimName; n: number };
  pads: SpritePads | null;
}) {
  const s = data.speciesId ? species?.get(data.speciesId) : undefined;
  const frames = s ? (pos === 'far' ? s.sprites.front : s.sprites.back) : undefined;
  // Aire transparente bajo el dibujo: se baja el sprite esa cantidad para que pise la plataforma
  const pad = pads?.bottom ?? null;
  const g = GEOMETRY[pos];
  if (!s || !frames) return null;
  const gone = data.fainted && anim.name !== 'faint';
  return (
    <div
      className={`bf-mon bf-mon-${pos}${gone ? ' gone' : ''}`}
      style={{ left: `${g.left}%`, bottom: `${g.bottom}%`, width: `${g.width}%` }}
    >
      <Tooltip className={`tip-mon tip-mon-${pos}`} content={<FieldMonTip data={data} species={s} />}>
      <div key={anim.n} className={`bf-mon-inner${anim.name ? ` anim-${anim.name}-${pos}` : ''}`}>
        <div className="bf-mon-ground" style={{ transform: `translateY(${(pad ?? 0) * 100}%)`, opacity: pad === null ? 0 : 1 }}>
          <AnimatedSprite
            frames={frames}
            alt={data.name}
            scale={2}
            paused={data.fainted || data.status === 'freeze' || data.status === 'sleep'}
          />
        </div>
      </div>
      </Tooltip>
    </div>
  );
}

// Ficha de un Pokémon del campo: tipos, vida en % y cambios
function FieldMonTip({ data, species }: { data: SideScene; species: SpeciesSummary }) {
  const stages = Object.entries(data.stages).filter(([, v]) => v);
  return (
    <span className="tip-body">
      <span className="tip-title">{data.name}</span>
      <span className="tip-row">
        <TypeBadges types={[species.primaryType, species.secondaryType]} />
      </span>
      <span className="tip-row">
        Vida: <strong>{data.fainted ? 'debilitado' : `${data.hp} %`}</strong>
        {data.status ? <> · Estado: <strong>{STATUS_NAMES[data.status]}</strong></> : null}
      </span>
      {data.volatiles.length ? <span className="tip-row">{data.volatiles.map((v) => VOLATILE_NAMES[v]).join(', ')}</span> : null}
      {stages.length ? (
        <span className="tip-row">
          {stages.map(([k, v]) => `${STAT_SHORT[k as keyof typeof STAT_SHORT]} ${stageMultiplier(v as number)}`).join(' · ')}
        </span>
      ) : null}
    </span>
  );
}

// Presentación: el entrenador rival en su plataforma y los dos equipos en barras de Poké Balls
// (el propio no se pinta: los avatares son de frente y tu entrenador tendría que verse de espaldas)
function Intro({ intro, opponentName }: { intro: NonNullable<Props['intro']>; opponentName: string }) {
  const leaving = intro.phase === 'leave';
  return (
    <div className={`bf-intro${leaving ? ' leaving' : ''}`}>
      <div className="intro-trainer intro-trainer-far">
        {intro.opponentAvatar ? <img src={intro.opponentAvatar} alt={opponentName} /> : null}
      </div>
      <div className="intro-bar intro-bar-far">
        <span className="intro-balls">
          {Array.from({ length: intro.opponentCount }, (_, i) => (
            <span key={i} className="intro-ball" style={{ animationDelay: `${300 + i * 90}ms` }} />
          ))}
        </span>
      </div>
      <div className="intro-bar intro-bar-near">
        <span className="intro-balls">
          {Array.from({ length: intro.youCount }, (_, i) => (
            <span key={i} className="intro-ball" style={{ animationDelay: `${300 + i * 90}ms` }} />
          ))}
        </span>
      </div>
      <div className="intro-text">¡{opponentName} quiere combatir!</div>
    </div>
  );
}

// Multiplicador de un cambio de estadística: +1 → ×1,5, +2 → ×2, −1 → ×0,67…
function stageMultiplier(stages: number): string {
  const m = stages >= 0 ? (2 + stages) / 2 : 2 / (2 - stages);
  return `×${Number(m.toFixed(2)).toLocaleString('es-ES')}`;
}

function hpClass(hp: number): string {
  if (hp > 50) return 'hp-high';
  if (hp > 20) return 'hp-mid';
  return 'hp-low';
}

// La vida siempre en porcentaje, la tuya y la del rival
function StatBar({ pos, data, pads }: { pos: 'near' | 'far'; data: SideScene; pads: SpritePads | null }) {
  if (!data.speciesId) return null;
  const stages = Object.entries(data.stages).filter(([, v]) => v);
  const hasTags = !!(data.status || data.volatiles.length || stages.length);
  return (
    <div className={`statbar statbar-${pos}${data.fainted ? ' statbar-fainted' : ''}`} style={barPosition(pos, pads)}>
      <div className="statbar-name">{data.name}</div>
      <div className="statbar-hp">
        <div className="hpbar" role="meter" aria-label={`PS de ${data.name}`} aria-valuemin={0} aria-valuemax={100} aria-valuenow={data.hp}>
          <div className={`hpbar-fill ${hpClass(data.hp)}`} style={{ width: `${Math.max(0, Math.min(100, data.hp))}%` }} />
        </div>
        <span className="hptext">{data.hp} %</span>
      </div>
      {hasTags ? (
        <div className="statbar-tags">
          {data.status ? <span className={`status-tag status-${data.status}`}>{STATUS_SHORT[data.status]}</span> : null}
          {data.volatiles.map((v) => (
            <span key={v} className="vol-tag">
              {VOLATILE_NAMES[v]}
            </span>
          ))}
          {stages.map(([stat, v]) => (
            <span key={stat} className={`stage-tag ${v! > 0 ? 'up' : 'down'}`} title={`${v! > 0 ? '+' : ''}${v} niveles`}>
              {stageMultiplier(v as number)} {STAT_SHORT[stat as keyof typeof STAT_SHORT]}
            </span>
          ))}
        </div>
      ) : null}
    </div>
  );
}

function Conditions({ pos, data }: { pos: 'near' | 'far'; data: SideScene }) {
  if (!data.conditions.length) return null;
  return (
    <div className={`bf-conditions bf-conditions-${pos}`}>
      {data.conditions.map((c) => (
        <span key={c} className={`cond-tag cond-${c}`}>
          {SIDE_CONDITION_NAMES[c]}
        </span>
      ))}
    </div>
  );
}

function FxView({ fx, pos }: { fx: Fx; pos: (s: PlayerSlot) => 'near' | 'far' }) {
  const style = { '--fx': fx.color ?? '#fff' } as CSSProperties;
  switch (fx.kind) {
    case 'projectile':
      return <div className={`fx-projectile fx-from-${pos(fx.from!)}`} style={style} />;
    case 'aura':
      return <div className={`fx-aura fx-at-${pos(fx.side!)}`} style={style} />;
    case 'arrows':
      return (
        <div className={`fx-arrows fx-at-${pos(fx.side!)} ${fx.up ? 'up' : 'down'}`}>
          {Array.from({ length: 6 }, (_, i) => (
            <span key={i} style={{ left: `${10 + i * 15}%`, animationDelay: `${(i % 3) * 90}ms` }}>
              {fx.up ? '▲' : '▼'}
            </span>
          ))}
        </div>
      );
    case 'banner':
      return (
        <div className="fx-banner" style={style}>
          {fx.text}
        </div>
      );
    case 'float':
      return <div className={`fx-float fx-float-${pos(fx.side!)} tone-${fx.tone ?? 'neutral'}`}>{fx.text}</div>;
    case 'flash':
      return <div className="fx-flash" style={style} />;
  }
}
