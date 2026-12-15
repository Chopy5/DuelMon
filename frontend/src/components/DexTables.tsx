import { useMemo, useState, type KeyboardEvent, type ReactNode } from 'react';
import type { MoveResponse, SpeciesSummary } from '../api/types';
import { STAT_ORDER, STAT_SHORT, TARGET_NAMES, TYPE_NAMES, describeEffect } from '../lib/format';
import { CategoryIcon, Highlight, PokeIcon, TypeBadges, TypeBadge } from './ui';

// Listas de resultados al estilo del buscador de los teambuilders: una fila por resultado, cada valor con
// su etiqueta encima (PS, Atq… / Potencia, Precisión, PP), el texto buscado resaltado y orden por columnas.

type Dir = 'asc' | 'desc';

// Botón de cabecera de columna que ordena por ella (como en los teambuilders)
function SortHead<K extends string>({
  k,
  label,
  sort,
  dir,
  onSort,
}: {
  k: K;
  label: string;
  sort: K;
  dir: Dir;
  onSort: (k: K) => void;
}) {
  const active = sort === k;
  return (
    <button
      type="button"
      className={`sort-head${active ? ' active' : ''}`}
      aria-pressed={active}
      title={`Ordenar por ${label.toLowerCase()}`}
      onClick={() => onSort(k)}
    >
      {label}
      {active ? <span aria-hidden="true">{dir === 'asc' ? ' ▲' : ' ▼'}</span> : null}
    </button>
  );
}

function useSort<K extends string>(initial: K, descByDefault: (k: K) => boolean) {
  const [sort, setSort] = useState<K>(initial);
  const [dir, setDir] = useState<Dir>('asc');
  const onSort = (k: K) => {
    if (k === sort) setDir(dir === 'asc' ? 'desc' : 'asc');
    else {
      setSort(k);
      setDir(descByDefault(k) ? 'desc' : 'asc');
    }
  };
  return { sort, dir, onSort };
}

function cmp(a: number | string, b: number | string): number {
  return typeof a === 'number' && typeof b === 'number' ? a - b : String(a).localeCompare(String(b), 'es');
}

// Celda con etiqueta pequeña encima del valor
function Labeled({ label, children, className = '' }: { label: string; children: ReactNode; className?: string }) {
  return (
    <td className={`lc ${className}`}>
      <span className="lc-label">{label}</span>
      <span className="lc-value">{children}</span>
    </td>
  );
}

function activateProps(disabled: boolean, onActivate: () => void) {
  return {
    tabIndex: disabled ? -1 : 0,
    'aria-disabled': disabled,
    onClick: () => !disabled && onActivate(),
    onKeyDown: (e: KeyboardEvent) => {
      if (!disabled && (e.key === 'Enter' || e.key === ' ')) {
        e.preventDefault();
        onActivate();
      }
    },
  };
}

// ---------- Pokémon ----------
type SpeciesSort = 'number' | 'name' | 'type' | 'hp' | 'atk' | 'def' | 'spa' | 'spd' | 'spe' | 'bst';

export function SpeciesTable({
  species,
  onPick,
  disabledIds,
  pickLabel,
  highlight,
}: {
  species: SpeciesSummary[];
  onPick: (s: SpeciesSummary) => void;
  disabledIds?: Set<string>;
  pickLabel?: string;
  highlight?: string;
}) {
  const { sort, dir, onSort } = useSort<SpeciesSort>('number', (k) => !['number', 'name', 'type'].includes(k));
  const sorted = useMemo(() => {
    const key = (s: SpeciesSummary): number | string =>
      sort === 'number'
        ? s.number
        : sort === 'name'
          ? s.name
          : sort === 'type'
            ? TYPE_NAMES[s.primaryType] + (s.secondaryType ? TYPE_NAMES[s.secondaryType] : '')
            : sort === 'bst'
              ? s.baseStatTotal
              : s.stats[sort];
    const list = [...species].sort((a, b) => cmp(key(a), key(b)) || a.number - b.number);
    return dir === 'desc' ? list.reverse() : list;
  }, [species, sort, dir]);

  if (species.length === 0) return <p className="muted">Ningún Pokémon coincide con la búsqueda.</p>;
  return (
    <div className="results">
      <div className="dex-table-wrap">
        <table className="dex-table">
          <thead>
            <tr className="sort-row">
              <th scope="col" className="col-num">
                <SortHead k="number" label="Nº" sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col">
                <SortHead k="name" label="Nombre" sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col">
                <SortHead k="type" label="Tipos" sort={sort} dir={dir} onSort={onSort} />
              </th>
              {STAT_ORDER.map((k) => (
                <th key={k} scope="col" className="lc">
                  <SortHead k={k as SpeciesSort} label={STAT_SHORT[k]} sort={sort} dir={dir} onSort={onSort} />
                </th>
              ))}
              <th scope="col" className="lc">
                <SortHead k="bst" label="Total" sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th className="col-fill" aria-hidden="true" />
            </tr>
          </thead>
          <tbody>
            {sorted.map((s) => {
              const disabled = disabledIds?.has(s.id) ?? false;
              return (
                <tr
                  key={s.id}
                  className={`dex-row${disabled ? ' disabled chosen' : ''}`}
                  title={disabled ? 'Ya está en el equipo' : pickLabel}
                  {...activateProps(disabled, () => onPick(s))}
                >
                  <td className="col-num">{String(s.number).padStart(3, '0')}</td>
                  <td className="col-name">
                    <PokeIcon url={s.sprites.icon} />
                    <span className="row-name">
                      <Highlight text={s.name} prefix={highlight} />
                    </span>
                  </td>
                  <td className="col-types">
                    <TypeBadges types={[s.primaryType, s.secondaryType]} />
                  </td>
                  {STAT_ORDER.map((k) => (
                    <Labeled key={k} label={STAT_SHORT[k]} className={sort === k ? 'sorted' : ''}>
                      {s.stats[k]}
                    </Labeled>
                  ))}
                  <Labeled label="Total" className={`col-bst${sort === 'bst' ? ' sorted' : ''}`}>
                    {s.baseStatTotal}
                  </Labeled>
                  <td className="col-fill" aria-hidden="true" />
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}

// ---------- Movimientos ----------
type MoveSort = 'name' | 'type' | 'category' | 'power' | 'accuracy' | 'pp' | 'priority';

export function MoveTable({
  moves,
  onPick,
  disabledIds,
  expandable = false,
  highlight,
  pinned,
}: {
  moves: MoveResponse[];
  onPick?: (m: MoveResponse) => void;
  disabledIds?: Set<string>;
  expandable?: boolean;
  highlight?: string;
  pinned?: MoveResponse | null; // el que ya tiene la casilla: se muestra fijo arriba, recuadrado
}) {
  const [open, setOpen] = useState<string | null>(null);
  const { sort, dir, onSort } = useSort<MoveSort>('name', (k) => ['power', 'accuracy', 'pp', 'priority'].includes(k));
  const sorted = useMemo(() => {
    const key = (m: MoveResponse): number | string =>
      sort === 'name'
        ? m.name
        : sort === 'type'
          ? TYPE_NAMES[m.type]
          : sort === 'category'
            ? m.category
            : sort === 'power'
              ? (m.power ?? -1)
              : sort === 'accuracy'
                ? (m.accuracy ?? 101) // los que no fallan, como los más precisos
                : sort === 'pp'
                  ? m.pp
                  : m.priority;
    const list = moves.filter((m) => m.id !== pinned?.id).sort((a, b) => cmp(key(a), key(b)) || a.name.localeCompare(b.name));
    return dir === 'desc' ? list.reverse() : list;
  }, [moves, sort, dir, pinned]);

  if (moves.length === 0 && !pinned) return <p className="muted">Ningún movimiento coincide con la búsqueda.</p>;

  return (
    <div className="results">
      <div className="dex-table-wrap">
        <table className="dex-table">
          <thead>
            <tr className="sort-row">
              <th scope="col">
                <SortHead k="name" label="Nombre" sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col" className="col-kind">
                <SortHead k="type" label="Tipo" sort={sort} dir={dir} onSort={onSort} />
                <SortHead k="category" label="Cat." sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col" className="lc">
                <SortHead k="power" label="Pot." sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col" className="lc">
                <SortHead k="accuracy" label="Prec." sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col" className="lc">
                <SortHead k="pp" label="PP" sort={sort} dir={dir} onSort={onSort} />
              </th>
              <th scope="col" className="col-desc">
                <SortHead k="priority" label="Prioridad" sort={sort} dir={dir} onSort={onSort} />
              </th>
            </tr>
          </thead>
          {pinned ? (
            <tbody className="pinned">
              <MoveRows move={pinned} disabled={false} isOpen={false} activate={() => undefined} sort={sort} pinned />
              <tr className="pinned-gap" aria-hidden="true">
                <td colSpan={6} />
              </tr>
            </tbody>
          ) : null}
          <tbody>
            {sorted.map((m) => {
              const disabled = disabledIds?.has(m.id) ?? false;
              const isOpen = expandable && open === m.id;
              const activate = () => {
                if (onPick) onPick(m);
                else if (expandable) setOpen(isOpen ? null : m.id);
              };
              return (
                <MoveRows key={m.id} move={m} disabled={disabled} isOpen={isOpen} activate={activate} highlight={highlight} sort={sort} />
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function MoveRows({
  move: m,
  disabled,
  isOpen,
  activate,
  highlight,
  sort,
  pinned = false,
}: {
  move: MoveResponse;
  disabled: boolean;
  isOpen: boolean;
  activate: () => void;
  highlight?: string;
  sort: MoveSort;
  pinned?: boolean;
}) {
  const summary = m.effects.length
    ? m.effects.map(describeEffect).join(' ')
    : m.category === 'status'
      ? 'Sin efecto adicional.'
      : 'Causa daño sin efectos adicionales.';
  const priority = m.priority !== 0 ? `Prioridad ${m.priority > 0 ? '+' : ''}${m.priority}. ` : '';
  return (
    <>
      <tr
        className={`dex-row${disabled ? ' disabled chosen' : ''}${isOpen ? ' open' : ''}${pinned ? ' chosen pinned-row' : ''}`}
        aria-expanded={isOpen || undefined}
        title={pinned ? 'Movimiento actual de esta casilla' : disabled ? 'Ya lo tiene en otra casilla' : undefined}
        {...activateProps(disabled || pinned, activate)}
      >
        <td className="col-name col-move">
          <span className="row-name">
            <Highlight text={m.name} prefix={highlight} />
          </span>
        </td>
        <td className="col-kind">
          <TypeBadge type={m.type} small />
          <CategoryIcon category={m.category} />
        </td>
        <Labeled label="Potencia" className={sort === 'power' ? 'sorted' : ''}>
          {m.power ?? '—'}
        </Labeled>
        <Labeled label="Precisión" className={sort === 'accuracy' ? 'sorted' : ''}>
          {m.accuracy != null ? `${m.accuracy} %` : '—'}
        </Labeled>
        <Labeled label="PP" className={sort === 'pp' ? 'sorted' : ''}>
          {m.pp}
        </Labeled>
        <td className="col-desc">
          {priority}
          {summary}
        </td>
      </tr>
      {isOpen ? (
        <tr className="dex-detail">
          <td colSpan={6}>
            <MoveDetail move={m} />
          </td>
        </tr>
      ) : null}
    </>
  );
}

export function MoveDetail({ move: m }: { move: MoveResponse }) {
  return (
    <div className="move-detail">
      <dl className="facts facts-inline">
        <div>
          <dt>Objetivo</dt>
          <dd>{TARGET_NAMES[m.target] ?? m.target}</dd>
        </div>
        <div>
          <dt>Prioridad</dt>
          <dd>{m.priority > 0 ? `+${m.priority}` : m.priority}</dd>
        </div>
        <div>
          <dt>Precisión</dt>
          <dd>{m.accuracy != null ? `${m.accuracy} %` : '—'}</dd>
        </div>
      </dl>
      {m.effects.length ? (
        <ul className="effects">
          {m.effects.map((e, i) => (
            <li key={i}>{describeEffect(e)}</li>
          ))}
        </ul>
      ) : (
        <p className="muted">Sin efectos adicionales.</p>
      )}
    </div>
  );
}
