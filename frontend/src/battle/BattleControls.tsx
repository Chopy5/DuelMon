import type { CSSProperties } from 'react';
import { Link } from 'react-router-dom';
import type { BattleView, SpeciesSummary } from '../api/types';
import { useQuery } from '@tanstack/react-query';
import { dexApi } from '../api/endpoints';
import type { MoveView, OwnPokemon } from '../api/types';
import { CategoryIcon, PokeIcon, Tooltip, TypeBadge, TypeBadges } from '../components/ui';
import { CATEGORY_NAMES, STATUS_NAMES, STATUS_SHORT, TARGET_NAMES, TYPE_COLORS, TYPE_NAMES, describeEffect } from '../lib/format';
import { hpPercent } from './scene';

// Panel de decisiones bajo el campo: movimientos a la izquierda, cambios a la derecha
export default function BattleControls({
  view,
  synced,
  animating,
  sending,
  youName,
  opponentName,
  species,
  onMove,
  onSwitch,
  onForfeit,
  onSkip,
  choice,
}: {
  view: BattleView;
  synced: boolean;
  animating: boolean;
  sending: boolean;
  youName: string;
  opponentName: string;
  species: Map<string, SpeciesSummary> | undefined;
  onMove: (index: number) => void;
  onSwitch: (index: number) => void;
  onForfeit: () => void;
  onSkip: () => void;
  choice: string | null; // «Charizard usará Lanzallamas» tras enviar la acción
}) {
  const finished = view.phase === 'finished';

  if (animating) {
    return (
      <div className="controls">
        <div className="controls-wait">
          <span className="waiting-dots" aria-hidden="true" />
          <span>Resolviendo el turno…</span>
          <button type="button" className="button button-sm" onClick={onSkip}>
            Saltar animación
          </button>
        </div>
      </div>
    );
  }

  if (finished && synced) {
    const result = view.winner === null ? 'draw' : view.winner === view.you ? 'win' : 'lose';
    return (
      <div className={`controls controls-result result-${result}`}>
        <h2>{result === 'win' ? '¡Victoria!' : result === 'lose' ? 'Derrota' : 'Empate'}</h2>
        <p>
          {result === 'win'
            ? `Has derrotado a ${opponentName}.`
            : result === 'lose'
              ? `${opponentName} ha ganado esta vez.`
              : 'Nadie se lleva la victoria.'}{' '}
          El combate se podrá consultar aquí durante 10 minutos.
        </p>
        <div className="button-row">
          <Link to="/" className="button button-primary">
            Volver al inicio
          </Link>
          <Link to="/teams" className="button">
            Ir al Teambuilder
          </Link>
        </div>
      </div>
    );
  }

  if (!synced) {
    return (
      <div className="controls">
        <div className="controls-wait">
          <span className="waiting-dots" aria-hidden="true" />
          <span>Sincronizando…</span>
        </div>
      </div>
    );
  }

  const active = view.own.team[view.own.activeIndex];
  const mustSwitch = view.actionRequired && view.phase === 'waiting-switch';
  const canMove = view.actionRequired && view.phase === 'waiting-actions';
  const allOutOfPp = active ? active.moves.every((m) => m.pp <= 0) : false;

  return (
    <div className="controls">
      <div className="controls-head">
        {canMove ? (
          <strong>¿Qué debería hacer {active?.name}?</strong>
        ) : mustSwitch ? (
          <strong>{active?.fainted ? `${active.name} se ha debilitado. ` : ''}Elige qué Pokémon sacar.</strong>
        ) : view.waitingForOpponent ? (
          <span className="controls-waiting">
            {choice ? <strong>{choice}. </strong> : null}
            <span className="waiting-dots" aria-hidden="true" /> Esperando a {opponentName}…
          </span>
        ) : (
          <span className="controls-waiting">
            <span className="waiting-dots" aria-hidden="true" /> {opponentName} está eligiendo…
          </span>
        )}
        <span className="controls-turn">
          {youName} · turno {view.turn}
        </span>
      </div>

      <div className="controls-body">
        {canMove && active ? (
          <div className="move-menu">
            <div className="menu-label menu-attack">Atacar</div>
            {allOutOfPp ? (
              <button type="button" className="move-button" style={typeStyle('normal')} disabled={sending} onClick={() => onMove(0)}>
                <span className="move-name">Forcejeo</span>
                <span className="move-meta">Sin PP en ningún movimiento</span>
              </button>
            ) : (
              <div className="move-grid">
                {active.moves.map((m, i) => (
                  <Tooltip key={m.id} content={<MoveTip move={m} />} className="tip-block">
                    <button
                      type="button"
                      className="move-button"
                      style={typeStyle(m.type)}
                      disabled={sending || m.pp <= 0}
                      onClick={() => onMove(i)}
                    >
                      <span className="move-name">{m.name}</span>
                      <span className="move-meta">
                        <span className="move-type">{TYPE_NAMES[m.type]}</span>
                        <span className="move-pp">
                          {m.pp}/{m.maxPp}
                        </span>
                      </span>
                    </button>
                  </Tooltip>
                ))}
              </div>
            )}
          </div>
        ) : null}

        {canMove || mustSwitch ? (
          <div className="switch-menu">
            <div className="menu-label menu-switch">Cambiar</div>
            <div className="switch-grid">
              {view.own.team.map((p, i) => {
                const s = species?.get(p.speciesId);
                const isActive = i === view.own.activeIndex;
                const pct = hpPercent(p.hp, p.maxHp);
                return (
                  <Tooltip key={i} content={<MonTip mon={p} />} className="tip-block">
                  <button
                    type="button"
                    className={`switch-button${p.fainted ? ' fainted' : ''}${isActive ? ' active' : ''}`}
                    disabled={sending || isActive || p.fainted}
                    onClick={() => onSwitch(i)}
                  >
                    <span className="switch-top">
                      <PokeIcon url={s?.sprites.icon} name={p.name} />
                      <span className="switch-name">{p.name}</span>
                      {p.status ? <span className={`status-tag status-${p.status}`}>{STATUS_SHORT[p.status]}</span> : null}
                    </span>
                    <span className="mini-hp" aria-hidden="true">
                      <span className={pct > 50 ? 'hp-high' : pct > 20 ? 'hp-mid' : 'hp-low'} style={{ width: `${pct}%` }} />
                    </span>
                  </button>
                  </Tooltip>
                );
              })}
            </div>
          </div>
        ) : null}

        {!canMove && !mustSwitch ? <TeamPreview view={view} species={species} /> : null}
      </div>

      <div className="controls-foot">
        <button type="button" className="button button-sm button-danger-soft" onClick={onForfeit}>
          Rendirse
        </button>
      </div>
    </div>
  );
}

// Mientras se espera: el estado del propio equipo
function TeamPreview({ view, species }: { view: BattleView; species: Map<string, SpeciesSummary> | undefined }) {
  return (
    <div className="team-preview">
      {view.own.team.map((p, i) => (
        <span key={i} className={`team-preview-mon${p.fainted ? ' fainted' : ''}`} title={`${p.name}: ${hpPercent(p.hp, p.maxHp)} % de vida`}>
          <PokeIcon url={species?.get(p.speciesId)?.sprites.icon} name={p.name} />
          <small>
            {hpPercent(p.hp, p.maxHp)} %
          </small>
        </span>
      ))}
    </div>
  );
}

function typeStyle(type: keyof typeof TYPE_COLORS): CSSProperties {
  return { '--type': TYPE_COLORS[type] } as CSSProperties;
}

// Ficha de un movimiento propio: lo que da la vista del combate más los detalles del dex (efectos, precisión…)
function MoveTip({ move }: { move: MoveView }) {
  const detail = useQuery({
    queryKey: ['dex', 'move', move.id],
    queryFn: () => dexApi.move(move.id),
    staleTime: Infinity,
  });
  const d = detail.data;
  return (
    <span className="tip-body">
      <span className="tip-title">{move.name}</span>
      <span className="tip-row">
        <TypeBadge type={move.type} small />
        <CategoryIcon category={move.category} />
        <span className="muted">{CATEGORY_NAMES[move.category]}</span>
      </span>
      <span className="tip-row">
        Potencia: <strong>{move.power ?? '—'}</strong> · Precisión: <strong>{d ? (d.accuracy != null ? `${d.accuracy} %` : '—') : '…'}</strong> · PP:{' '}
        <strong>
          {move.pp}/{move.maxPp}
        </strong>
      </span>
      {d ? (
        <>
          {d.priority !== 0 ? (
            <span className="tip-row">
              Prioridad: <strong>{d.priority > 0 ? `+${d.priority}` : d.priority}</strong>
            </span>
          ) : null}
          <span className="tip-row muted">Objetivo: {TARGET_NAMES[d.target] ?? d.target}</span>
          {d.effects.length ? (
            <span className="tip-effects">
              {d.effects.map((e, i) => (
                <span key={i}>{describeEffect(e)}</span>
              ))}
            </span>
          ) : null}
        </>
      ) : null}
    </span>
  );
}

// Ficha de un Pokémon propio para cambiar: tipos, vida (en %), estado y movimientos
function MonTip({ mon }: { mon: OwnPokemon }) {
  const pct = hpPercent(mon.hp, mon.maxHp);
  return (
    <span className="tip-body">
      <span className="tip-title">{mon.name}</span>
      <span className="tip-row">
        <TypeBadges types={mon.types} />
      </span>
      <span className="tip-row">
        Vida: <strong>{mon.fainted ? 'debilitado' : `${pct} %`}</strong>
        {mon.status ? <> · Estado: <strong>{STATUS_NAMES[mon.status]}</strong></> : null}
        {mon.active ? <span className="muted"> · en combate</span> : null}
      </span>
      <span className="tip-moves">
        {mon.moves.map((m) => (
          <span key={m.id}>
            • {m.name} <span className="muted">({m.pp}/{m.maxPp} PP)</span>
          </span>
        ))}
      </span>
    </span>
  );
}
