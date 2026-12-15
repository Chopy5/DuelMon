import { useEffect, useMemo, useRef, useState, type RefObject } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { dexApi, teamsApi } from '../api/endpoints';
import type {
  MoveClass,
  MoveResponse,
  PokemonStats,
  PokemonType,
  Sprite,
  SpeciesSummary,
  TeamRequest,
  TeamResponse,
} from '../api/types';
import AnimatedSprite from '../components/AnimatedSprite';
import { MoveTable, SpeciesTable } from '../components/DexTables';
import { useToast } from '../components/Toasts';
import { CategoryIcon, ErrorBox, Loading, Notice, PokeIcon, StatBars, TypeBadge, TypeBadges } from '../components/ui';
import { errorMessage, isStatus } from '../lib/format';
import { useDebounced } from '../lib/hooks';
import { useDexCategories, useDexTypes } from '../lib/species';
import { CATEGORY_NAMES, TYPE_NAMES } from '../lib/format';
import { ApiError } from '../api/client';

const MAX_POKEMON = 6;
const MOVES_PER_POKEMON = 4;

// ---------- Estado del editor ----------
interface SlotSpecies {
  id: string;
  number: number;
  name: string;
  primaryType: PokemonType;
  secondaryType: PokemonType | null;
  stats: PokemonStats;
  sprites: Sprite;
}
interface SlotMove {
  id: string;
  name: string;
  type: PokemonType;
  category: MoveClass;
  power: number | null;
  accuracy: number | null;
  pp: number;
}
interface Slot {
  key: number;
  species: SlotSpecies | null;
  moves: (SlotMove | null)[];
  finalStats: PokemonStats | null; // solo si viene del servidor y no se ha cambiado la especie
}

let slotKey = 1;
const emptyMoves = (): (SlotMove | null)[] => Array.from({ length: MOVES_PER_POKEMON }, () => null);
const emptySlot = (): Slot => ({ key: slotKey++, species: null, moves: emptyMoves(), finalStats: null });

function slotsFromTeam(team: TeamResponse): Slot[] {
  return team.pokemon.map((p) => {
    const moves: (SlotMove | null)[] = p.moves.map((m) => ({
      id: m.id,
      name: m.name,
      type: m.type,
      category: m.category,
      power: m.power,
      accuracy: m.accuracy,
      pp: m.pp,
    }));
    while (moves.length < MOVES_PER_POKEMON) moves.push(null);
    return {
      key: slotKey++,
      species: {
        id: p.speciesId,
        number: p.number,
        name: p.name,
        primaryType: p.primaryType,
        secondaryType: p.secondaryType,
        stats: p.baseStats,
        sprites: p.sprites,
      },
      moves: moves.slice(0, MOVES_PER_POKEMON),
      finalStats: p.finalStats,
    };
  });
}

function toRequest(name: string, slots: Slot[]): TeamRequest {
  return {
    name: name.trim(),
    pokemon: slots
      .filter((s) => s.species)
      .map((s) => ({ speciesId: s.species!.id, moves: s.moves.filter((m): m is SlotMove => m !== null).map((m) => m.id) })),
  };
}

// Mismas reglas que PokemonTeam.validate() en la API (que vuelve a comprobarlas).
// Cada problema recuerda a qué hueco se refiere para poder ir a él con un clic.
interface Problem {
  text: string;
  slot?: number;
}

function validate(name: string, slots: Slot[]): Problem[] {
  const problems: Problem[] = [];
  const trimmed = name.trim();
  if (!trimmed) problems.push({ text: 'Ponle un nombre al equipo.' });
  if (trimmed.length > 100) problems.push({ text: 'El nombre del equipo no puede superar los 100 caracteres.' });
  if (!slots.some((s) => s.species)) problems.push({ text: 'El equipo necesita al menos un Pokémon.' });
  if (slots.filter((s) => s.species).length > MAX_POKEMON) {
    problems.push({ text: `Un equipo no puede tener más de ${MAX_POKEMON} Pokémon.` });
  }
  const seen = new Set<string>();
  slots.forEach((s, i) => {
    if (!s.species) {
      if (slots.some((x) => x.species)) problems.push({ text: `El hueco ${i + 1} está vacío: elige un Pokémon o quítalo.`, slot: i });
      return;
    }
    if (seen.has(s.species.id)) {
      problems.push({ text: `${s.species.name} está repetido: cada especie solo puede aparecer una vez.`, slot: i });
    }
    seen.add(s.species.id);
    const count = s.moves.filter(Boolean).length;
    if (count !== MOVES_PER_POKEMON) {
      problems.push({ text: `${s.species.name} tiene ${count} de ${MOVES_PER_POKEMON} movimientos.`, slot: i });
    }
  });
  return problems;
}

export default function TeamEditorPage() {
  const { teamId } = useParams();
  const isNew = !teamId;
  const team = useQuery({
    queryKey: ['team', teamId],
    queryFn: () => teamsApi.get(teamId!),
    enabled: !isNew,
    staleTime: 0,
  });

  if (!isNew && team.isPending) return <Loading />;
  if (!isNew && team.isError) {
    return (
      <div className="page page-narrow">
        <p className="breadcrumb">
          <Link to="/teams">‹ Equipos</Link>
        </p>
        {isStatus(team.error, 404, 400) ? (
          <section className="panel">
            <h1 className="panel-title">Equipo no encontrado</h1>
            <p>Este equipo no existe o no es tuyo.</p>
          </section>
        ) : (
          <ErrorBox error={team.error} onRetry={() => team.refetch()} />
        )}
      </div>
    );
  }
  return <Editor key={teamId ?? 'new'} initial={isNew ? null : team.data!} />;
}

function Editor({ initial }: { initial: TeamResponse | null }) {
  const navigate = useNavigate();
  const toast = useToast();
  const queryClient = useQueryClient();

  const [name, setName] = useState(initial?.name ?? 'Nuevo equipo');
  const [slots, setSlots] = useState<Slot[]>(() => (initial ? slotsFromTeam(initial) : []));
  // Al guardar un equipo nuevo la dirección pasa de /teams/new a /teams/{id}: se conserva dónde estabas
  const keep = (useLocation().state as { view?: 'team' | 'set'; selected?: number } | null) ?? null;
  const [selected, setSelected] = useState<number>(() => keep?.selected ?? 0);
  // «team»: todas las fichas apiladas; «set»: editar un Pokémon (pestañas + buscador)
  const [view, setView] = useState<'team' | 'set'>(() => keep?.view ?? 'team');
  // Casilla en la que se está buscando: la del Pokémon o una de las 4 de movimientos
  const [field, setField] = useState<Field>(() =>
    initial ? { kind: 'move', index: firstEmptyMove(slotsFromTeam(initial)[keep?.selected ?? 0]) } : { kind: 'species' },
  );
  const [query, setQuery] = useState('');
  const [saving, setSaving] = useState(false);
  const [problems, setProblems] = useState<Problem[]>([]);
  const problemsRef = useRef<HTMLDivElement>(null);
  const [savedSnapshot, setSavedSnapshot] = useState(() =>
    JSON.stringify(initial ? toRequest(initial.name, slotsFromTeam(initial)) : null),
  );
  const speciesInput = useRef<HTMLInputElement>(null);
  const moveInputs = useRef<(HTMLInputElement | null)[]>([]);

  const current = slots[selected] as Slot | undefined;
  const dirty = JSON.stringify(toRequest(name, slots)) !== savedSnapshot;

  // Aviso al cerrar la pestaña con cambios sin guardar
  useEffect(() => {
    if (!dirty) return;
    const onBeforeUnload = (e: BeforeUnloadEvent) => e.preventDefault();
    window.addEventListener('beforeunload', onBeforeUnload);
    return () => window.removeEventListener('beforeunload', onBeforeUnload);
  }, [dirty]);

  const updateSlot = (index: number, change: (s: Slot) => Slot) =>
    setSlots((list) => list.map((s, i) => (i === index ? change(s) : s)));

  const focusField = (f: Field) => {
    window.setTimeout(() => {
      if (f.kind === 'species') speciesInput.current?.focus();
      else moveInputs.current[f.index]?.focus();
    }, 0);
  };

  const selectSlot = (index: number) => {
    setView('set');
    setSelected(index);
    setQuery('');
    const s = slots[index];
    const f: Field = s?.species ? { kind: 'move', index: firstEmptyMove(s) } : { kind: 'species' };
    setField(f);
    if (!s?.species) focusField(f);
  };

  const addSlot = () => {
    if (slots.length >= MAX_POKEMON) return;
    setView('set');
    setSlots((list) => [...list, emptySlot()]);
    setSelected(slots.length);
    setField({ kind: 'species' });
    setQuery('');
    focusField({ kind: 'species' });
  };

  const removeSlot = (index: number) => {
    const next = slots.filter((_, i) => i !== index);
    setSlots(next);
    const sel = Math.max(0, Math.min(index, next.length - 1));
    setSelected(next.length ? sel : 0);
    setQuery('');
    if (!next.length) setView('team');
    setField(next[sel]?.species ? { kind: 'move', index: firstEmptyMove(next[sel]) } : { kind: 'species' });
  };

  const pickSpecies = async (s: SpeciesSummary) => {
    if (!current) return;
    const index = selected;
    const previous = current;
    const sameAsBefore = previous.species?.id === s.id;
    updateSlot(index, (slot) => ({
      ...slot,
      species: {
        id: s.id,
        number: s.number,
        name: s.name,
        primaryType: s.primaryType,
        secondaryType: s.secondaryType,
        stats: s.stats,
        sprites: s.sprites,
      },
      moves: sameAsBefore ? slot.moves : emptyMoves(),
      finalStats: sameAsBefore ? slot.finalStats : null,
    }));
    setQuery('');
    const f: Field = { kind: 'move', index: 0 };
    setField(f);
    focusField(f);
    // Al cambiar de especie se conservan los movimientos que también pueda aprender la nueva
    if (!sameAsBefore && previous.moves.some(Boolean)) {
      try {
        const detail = await queryClient.fetchQuery({
          queryKey: ['dex', 'species', s.id],
          queryFn: () => dexApi.speciesById(s.id),
          staleTime: Infinity,
        });
        const learnable = new Set(detail.moves);
        const kept = previous.moves.map((m) => (m && learnable.has(m.id) ? m : null));
        updateSlot(index, (slot) => (slot.species?.id === s.id ? { ...slot, moves: kept } : slot));
        const fe = kept.findIndex((m) => m === null);
        setField({ kind: 'move', index: fe >= 0 ? fe : 0 });
      } catch {
        // si falla, se queda con los movimientos vacíos
      }
    }
  };

  const pickMove = (m: MoveResponse) => {
    if (!current || field.kind !== 'move') return;
    const moves = [...current.moves];
    moves[field.index] = {
      id: m.id,
      name: m.name,
      type: m.type,
      category: m.category,
      power: m.power,
      accuracy: m.accuracy,
      pp: m.pp,
    };
    updateSlot(selected, (slot) => ({ ...slot, moves }));
    setQuery('');
    // Como en los teambuilders: pasa a la siguiente casilla vacía
    const next = moves.findIndex((x) => x === null);
    if (next >= 0) {
      setField({ kind: 'move', index: next });
      focusField({ kind: 'move', index: next });
    } else {
      moveInputs.current[field.index]?.blur();
    }
  };

  const clearMove = (index: number) => {
    if (!current) return;
    const moves = [...current.moves];
    moves[index] = null;
    updateSlot(selected, (slot) => ({ ...slot, moves }));
    setField({ kind: 'move', index });
    setQuery('');
    focusField({ kind: 'move', index });
  };

  const showProblems = (list: Problem[]) => {
    setProblems(list);
    if (list.length) window.setTimeout(() => problemsRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' }), 0);
  };

  // Guardar: si algo no cumple las reglas NO se envía (o la API lo rechaza) y todo sigue tal cual en pantalla
  const save = async () => {
    const local = validate(name, slots);
    showProblems(local);
    if (local.length) return;
    const body = toRequest(name, slots);
    setSaving(true);
    try {
      const saved = initial ? await teamsApi.update(initial.id, body) : await teamsApi.create(body);
      queryClient.setQueryData(['team', saved.id], saved);
      await queryClient.invalidateQueries({ queryKey: ['teams'] });
      const fresh = slotsFromTeam(saved);
      setSavedSnapshot(JSON.stringify(toRequest(saved.name, fresh)));
      setSlots(fresh);
      setName(saved.name);
      setSelected((i) => Math.min(i, fresh.length - 1));
      toast.success(`Equipo «${saved.name}» guardado.`);
      if (!initial) navigate(`/teams/${saved.id}`, { replace: true, state: { view, selected } });
    } catch (e) {
      // 422 invalid-pokemon-team trae la lista de reglas incumplidas en `errors` (en inglés, tal cual la API)
      if (e instanceof ApiError && e.problem.errors?.length) showProblems(e.problem.errors.map((text) => ({ text })));
      else if (e instanceof ApiError && (e.problem.invalidFields || e.problem.invalidParams)) {
        const map = e.problem.invalidFields ?? e.problem.invalidParams ?? {};
        showProblems(Object.entries(map).flatMap(([f, msgs]) => msgs.map((m) => ({ text: `${f}: ${m}` }))));
      } else showProblems([{ text: errorMessage(e) }]);
      toast.error('No se ha guardado: revisa los avisos. Tus cambios siguen aquí.');
    } finally {
      setSaving(false);
    }
  };

  const back = () => {
    if (dirty && !window.confirm('Tienes cambios sin guardar. ¿Salir igualmente?')) return;
    navigate('/teams');
  };

  const filledCount = slots.filter((s) => s.species).length;
  const usedSpecies = useMemo(
    () => new Set(slots.filter((s, i) => s.species && i !== selected).map((s) => s.species!.id)),
    [slots, selected],
  );
  const chosenMoves = useMemo(
    () => new Set((current?.moves ?? []).filter((m, i) => m && !(field.kind === 'move' && i === field.index)).map((m) => m!.id)),
    [current, field],
  );

  return (
    <div className="page teambuilder">
      <div className="tb-bar panel">
        <button type="button" className="button button-sm" onClick={back}>
          ‹ Equipos
        </button>
        <label className="tb-name">
          <span className="sr-only">Nombre del equipo</span>
          <input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} placeholder="Nombre del equipo" />
        </label>
        <span className="muted">
          {filledCount} / {MAX_POKEMON} Pokémon
        </span>
        {dirty ? <span className="pill pill-warn">Sin guardar</span> : initial ? <span className="pill">Guardado</span> : null}
        <button type="button" className="button button-primary" disabled={saving} onClick={save}>
          {saving ? 'Guardando…' : 'Guardar equipo'}
        </button>
      </div>

      {problems.length ? (
        <div ref={problemsRef}>
          <Notice kind="error">
            <strong>No se ha guardado. Corrige esto (no se ha perdido nada):</strong>
            <ul className="problem-list">
              {problems.map((p, i) => (
                <li key={i}>
                  {p.slot !== undefined ? (
                    <button type="button" className="link-button" onClick={() => selectSlot(p.slot!)}>
                      {p.text}
                    </button>
                  ) : (
                    p.text
                  )}
                </li>
              ))}
            </ul>
          </Notice>
        </div>
      ) : null}

      {view === 'team' ? (
        <TeamView
          slots={slots}
          onOpen={selectSlot}
          onAdd={addSlot}
          onRemove={removeSlot}
          problemSlots={new Set(problems.map((p) => p.slot).filter((x): x is number => x !== undefined))}
        />
      ) : (
        <>
          {/* Pestañas: «‹ Equipo», un miembro del equipo por pestaña y «+» para añadir */}
          <div className="tb-tabs" role="tablist" aria-label="Pokémon del equipo">
            <button type="button" className="tb-tab tb-tab-back" onClick={() => setView('team')}>
              ‹ Equipo
            </button>
            {slots.map((s, i) => (
              <button
                key={s.key}
                type="button"
                role="tab"
                aria-selected={i === selected}
                className={`tb-tab${i === selected ? ' active' : ''}${s.species ? '' : ' empty-tab'}`}
                onClick={() => selectSlot(i)}
              >
                {s.species ? <PokeIcon url={s.species.sprites.icon} name={s.species.name} /> : <span className="tb-tab-q">?</span>}
                <span className="tb-tab-name">{s.species?.name ?? 'Nuevo'}</span>
                {s.species && s.moves.some((m) => !m) ? <span className="tb-tab-warn" title="Le faltan movimientos">!</span> : null}
              </button>
            ))}
            {slots.length < MAX_POKEMON ? (
              <button type="button" className="tb-tab tb-tab-add" onClick={addSlot} aria-label="Añadir Pokémon" title="Añadir Pokémon">
                +
              </button>
            ) : null}
          </div>

          {current ? (
            <>
              <SetPanel
                slot={current}
                field={field}
                query={query}
                speciesInput={speciesInput}
                moveInputs={moveInputs}
                onFocusField={(f) => {
                  setField(f);
                  setQuery('');
                }}
                onQuery={setQuery}
                onClearMove={clearMove}
                onRemove={() => removeSlot(selected)}
              />
              <Results
                slot={current}
                field={field}
                query={query}
                usedSpecies={usedSpecies}
                chosenMoves={chosenMoves}
                onPickSpecies={pickSpecies}
                onPickMove={pickMove}
              />
            </>
          ) : null}
        </>
      )}
    </div>
  );
}

// Vista de equipo: todas las fichas apiladas (como el teambuilder al abrir un equipo)
function TeamView({
  slots,
  onOpen,
  onAdd,
  onRemove,
  problemSlots,
}: {
  slots: Slot[];
  onOpen: (i: number) => void;
  onAdd: () => void;
  onRemove: (i: number) => void;
  problemSlots: Set<number>;
}) {
  return (
    <div className="tb-team">
      {slots.length === 0 ? (
        <section className="panel tb-empty">
          <p>Este equipo todavía no tiene Pokémon.</p>
        </section>
      ) : null}
      {slots.map((s, i) => (
        <section
          key={s.key}
          className={`tb-card panel${problemSlots.has(i) ? ' has-problem' : ''}`}
          role="button"
          tabIndex={0}
          aria-label={`Editar ${s.species?.name ?? `hueco ${i + 1}`}`}
          onClick={() => onOpen(i)}
          onKeyDown={(e) => {
            if (e.target === e.currentTarget && (e.key === 'Enter' || e.key === ' ')) {
              e.preventDefault();
              onOpen(i);
            }
          }}
        >
          <div className="tb-card-sprite">
            {s.species ? <AnimatedSprite frames={s.species.sprites.front} alt={s.species.name} scale={1.2} /> : <span className="picker-qmark">?</span>}
          </div>
          <div className="tb-card-main">
            <span className="tb-col-label">Pokémon</span>
            <div className="tb-card-name">{s.species?.name ?? 'Sin elegir'}</div>
            {s.species ? <TypeBadges types={[s.species.primaryType, s.species.secondaryType]} /> : null}
          </div>
          <div className="tb-card-moves">
            <span className="tb-col-label">Movimientos</span>
            {s.moves.map((m, mi) => (
              <div key={mi} className={`tb-card-move${m ? '' : ' missing'}`}>
                {m ? (
                  <>
                    <span className="tb-card-move-name">{m.name}</span>
                    <TypeBadge type={m.type} small />
                    <CategoryIcon category={m.category} />
                  </>
                ) : (
                  <span className="muted">— vacío —</span>
                )}
              </div>
            ))}
          </div>
          <div className="tb-card-stats">
            <span className="tb-col-label">Estadísticas</span>
            {s.species ? <StatBars stats={s.species.stats} final={s.finalStats} /> : null}
          </div>
          <div className="tb-card-actions">
            <button
              type="button"
              className="button button-sm"
              onClick={(e) => {
                e.stopPropagation();
                onOpen(i);
              }}
            >
              Editar
            </button>
            <button
              type="button"
              className="button button-sm button-danger-soft"
              onClick={(e) => {
                e.stopPropagation();
                onRemove(i);
              }}
            >
              Quitar
            </button>
          </div>
        </section>
      ))}
      {slots.length < MAX_POKEMON ? (
        <button type="button" className="button tb-add-big" onClick={onAdd}>
          + Añadir Pokémon
        </button>
      ) : null}
    </div>
  );
}

type Field = { kind: 'species' } | { kind: 'move'; index: number };

function firstEmptyMove(slot: Slot | undefined): number {
  const i = slot ? slot.moves.findIndex((m) => m === null) : 0;
  return i >= 0 ? i : 0;
}

// Ficha del Pokémon: casilla del Pokémon, 4 casillas de movimiento y estadísticas.
// Escribir en una casilla filtra la lista de abajo para esa casilla.
function SetPanel({
  slot,
  field,
  query,
  speciesInput,
  moveInputs,
  onFocusField,
  onQuery,
  onClearMove,
  onRemove,
}: {
  slot: Slot;
  field: Field;
  query: string;
  speciesInput: RefObject<HTMLInputElement | null>;
  moveInputs: RefObject<(HTMLInputElement | null)[]>;
  onFocusField: (f: Field) => void;
  onQuery: (q: string) => void;
  onClearMove: (i: number) => void;
  onRemove: () => void;
}) {
  const sp = slot.species;
  const editingSpecies = field.kind === 'species';
  return (
    <section className="tb-set panel">
      <div className="tb-set-sprite">
        {sp ? <AnimatedSprite frames={sp.sprites.front} alt={sp.name} scale={1.4} /> : <span className="picker-qmark">?</span>}
      </div>

      <div className="tb-set-main">
        <label className="tb-field">
          <span>Pokémon</span>
          <input
            ref={speciesInput}
            className={editingSpecies ? 'searching' : ''}
            value={editingSpecies ? query : (sp?.name ?? '')}
            placeholder={sp ? sp.name : 'Busca un Pokémon…'}
            maxLength={50}
            onFocus={() => onFocusField({ kind: 'species' })}
            onChange={(e) => onQuery(e.target.value)}
          />
        </label>
        {sp ? (
          <>
            <TypeBadges types={[sp.primaryType, sp.secondaryType]} />
            <div className="button-row tb-set-actions">
              <button type="button" className="button button-sm button-danger-soft" onClick={onRemove}>
                Quitar del equipo
              </button>
            </div>
          </>
        ) : (
          <div className="button-row tb-set-actions">
            <button type="button" className="button button-sm button-danger-soft" onClick={onRemove}>
              Quitar hueco
            </button>
          </div>
        )}
      </div>

      <div className="tb-set-moves">
        <span className="tb-col-label">Movimientos</span>
        {slot.moves.map((m, i) => {
          const editing = field.kind === 'move' && field.index === i;
          return (
            <div key={i} className={`tb-move${editing ? ' active' : ''}${m ? ' filled' : ' missing'}`}>
              <input
                ref={(el) => {
                  moveInputs.current[i] = el;
                }}
                aria-label={`Movimiento ${i + 1}`}
                className={editing ? 'searching' : ''}
                disabled={!sp}
                value={editing ? query : (m?.name ?? '')}
                placeholder={m ? m.name : sp ? `Movimiento ${i + 1}` : '—'}
                maxLength={50}
                onFocus={() => onFocusField({ kind: 'move', index: i })}
                onChange={(e) => onQuery(e.target.value)}
              />
              {m ? (
                <button
                  type="button"
                  className="tb-move-clear"
                  aria-label={`Quitar ${m.name}`}
                  title="Quitar movimiento"
                  onClick={() => onClearMove(i)}
                >
                  <svg viewBox="0 0 12 12" width="11" height="11" aria-hidden="true">
                    <path d="M2 2 L10 10 M10 2 L2 10" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" />
                  </svg>
                </button>
              ) : (
                <span className="tb-move-clear-spacer" aria-hidden="true" />
              )}
            </div>
          );
        })}
      </div>

      <div className="tb-set-stats">
        <span className="tb-col-label">
          Estadísticas{slot.finalStats ? <span className="muted"> · base / en combate (nv. 50)</span> : <span className="muted"> · base</span>}
        </span>
        {sp ? <StatBars stats={sp.stats} final={slot.finalStats} /> : <p className="muted">Elige un Pokémon.</p>}
      </div>
    </section>
  );
}

// Lista de resultados bajo la ficha: Pokémon o movimientos según la casilla en la que se busca
function Results({
  slot,
  field,
  query,
  usedSpecies,
  chosenMoves,
  onPickSpecies,
  onPickMove,
}: {
  slot: Slot;
  field: Field;
  query: string;
  usedSpecies: Set<string>;
  chosenMoves: Set<string>;
  onPickSpecies: (s: SpeciesSummary) => void;
  onPickMove: (m: MoveResponse) => void;
}) {
  const types = useDexTypes();
  const categories = useDexCategories();
  const [type, setType] = useState<PokemonType | ''>('');
  const [category, setCategory] = useState<MoveClass | ''>('');
  const debounced = useDebounced(query.trim(), 150);
  const showMoves = field.kind === 'move' && !!slot.species;

  const species = useQuery({
    queryKey: ['dex', 'species', 'list', debounced, type, 0],
    queryFn: () => dexApi.species({ prefix: debounced, type, page: 0, size: 100 }),
    enabled: !showMoves,
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  });
  const learnset = useQuery({
    queryKey: ['dex', 'speciesMoves', slot.species?.id, debounced, type, category],
    queryFn: () => dexApi.speciesMoves(slot.species!.id, { prefix: debounced, type, category }),
    enabled: showMoves,
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  });
  const current = showMoves ? learnset : species;
  // El movimiento que ya tiene la casilla, fijado arriba de la lista
  const pinnedId = field.kind === 'move' ? slot.moves[field.index]?.id : undefined;
  const pinned = pinnedId ? (learnset.data?.find((m) => m.id === pinnedId) ?? null) : null;

  return (
    <section className="tb-results panel">
      <div className="tb-results-head">
        <h2>
          {showMoves ? (
            <>
              Movimientos <span className="muted">· para el «Movimiento {(field as { index: number }).index + 1}» de {slot.species!.name}</span>
            </>
          ) : (
            'Pokémon'
          )}
        </h2>
        <select value={type} onChange={(e) => setType(e.target.value as PokemonType | '')} aria-label="Filtrar por tipo">
          <option value="">Todos los tipos</option>
          {(types.data ?? []).map((t) => (
            <option key={t} value={t}>
              {TYPE_NAMES[t] ?? t}
            </option>
          ))}
        </select>
        {showMoves ? (
          <select value={category} onChange={(e) => setCategory(e.target.value as MoveClass | '')} aria-label="Filtrar por categoría">
            <option value="">Todas las categorías</option>
            {(categories.data ?? []).map((c) => (
              <option key={c} value={c}>
                {CATEGORY_NAMES[c] ?? c}
              </option>
            ))}
          </select>
        ) : null}
      </div>
      {current.isPending ? <Loading /> : null}
      {current.isError ? <ErrorBox error={current.error} onRetry={() => current.refetch()} /> : null}
      {showMoves && learnset.data ? (
        <MoveTable moves={learnset.data} onPick={onPickMove} disabledIds={chosenMoves} highlight={debounced} pinned={pinned} />
      ) : null}
      {!showMoves && species.data ? (
        <SpeciesTable species={species.data.content} onPick={onPickSpecies} disabledIds={usedSpecies} pickLabel="Elegir" highlight={debounced} />
      ) : null}
    </section>
  );
}
