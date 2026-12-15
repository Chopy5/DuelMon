import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { dexApi } from '../api/endpoints';
import type { MoveClass, PokemonType } from '../api/types';
import DexFilters from '../components/DexFilters';
import { MoveTable, SpeciesTable } from '../components/DexTables';
import { ErrorBox, Loading, Pager } from '../components/ui';
import { useDebounced } from '../lib/hooks';

type Tab = 'pokemon' | 'moves';

// Pokédex pública: Pokémon y movimientos con búsqueda por prefijo, tipo y categoría.
// Los filtros se reflejan en la URL (?tab=moves&q=fla&type=fire) para poder compartirlos y volver atrás.
export default function DexPage() {
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();
  // Los filtros viven en el estado (cambian al instante al escribir) y se copian a la URL
  const [tab, setTab] = useState<Tab>(() => (params.get('tab') === 'moves' ? 'moves' : 'pokemon'));
  const [prefix, setPrefix] = useState(() => params.get('q') ?? '');
  const [type, setType] = useState<PokemonType | ''>(() => (params.get('type') ?? '') as PokemonType | '');
  const [category, setCategory] = useState<MoveClass | ''>(() => (params.get('category') ?? '') as MoveClass | '');
  const [page, setPage] = useState(() => Math.max(0, Number(params.get('page') ?? 0) || 0));
  const debouncedPrefix = useDebounced(prefix.trim(), 250);

  useEffect(() => {
    const next: Record<string, string> = {};
    if (tab === 'moves') next.tab = 'moves';
    if (prefix) next.q = prefix;
    if (type) next.type = type;
    if (tab === 'moves' && category) next.category = category;
    if (page > 0) next.page = String(page);
    setParams(next, { replace: true });
  }, [tab, prefix, type, category, page, setParams]);

  const changeTab = (t: Tab) => {
    setTab(t);
    setPrefix('');
    setType('');
    setCategory('');
    setPage(0);
  };

  const species = useQuery({
    queryKey: ['dex', 'species', 'list', debouncedPrefix, type, page],
    queryFn: () => dexApi.species({ prefix: debouncedPrefix, type, page, size: 100 }),
    enabled: tab === 'pokemon',
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  });
  const moves = useQuery({
    queryKey: ['dex', 'moves', 'list', debouncedPrefix, type, category, page],
    queryFn: () => dexApi.moves({ prefix: debouncedPrefix, type, category, page, size: 100 }),
    enabled: tab === 'moves',
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  });

  const current = tab === 'pokemon' ? species : moves;

  return (
    <div className="page">
      <section className="panel">
        <div className="panel-head">
          <h1 className="panel-title">Pokédex</h1>
          <div className="segmented" role="tablist" aria-label="Qué buscar">
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'pokemon'}
              className={tab === 'pokemon' ? 'active' : ''}
              onClick={() => changeTab('pokemon')}
            >
              Pokémon
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'moves'}
              className={tab === 'moves' ? 'active' : ''}
              onClick={() => changeTab('moves')}
            >
              Movimientos
            </button>
          </div>
        </div>

        <DexFilters
          key={tab}
          autoFocus
          prefix={prefix}
          type={type}
          category={category}
          onPrefix={(v) => {
            setPrefix(v);
            setPage(0);
          }}
          onType={(v) => {
            setType(v);
            setPage(0);
          }}
          onCategory={
            tab === 'moves'
              ? (v) => {
                  setCategory(v);
                  setPage(0);
                }
              : undefined
          }
          placeholder={tab === 'pokemon' ? 'Buscar Pokémon por nombre…' : 'Buscar movimiento por nombre…'}
        />

        {current.isPending ? <Loading /> : null}
        {current.isError ? <ErrorBox error={current.error} onRetry={() => current.refetch()} /> : null}

        {tab === 'pokemon' && species.data ? (
          <>
            <p className="hint">
              {species.data.totalElements} Pokémon · pulsa uno para ver su ficha y sus movimientos
            </p>
            <SpeciesTable
              species={species.data.content}
              onPick={(s) => navigate(`/dex/species/${s.id}`)}
              pickLabel="Ver ficha"
              highlight={debouncedPrefix}
            />
            <Pager page={page} totalPages={species.data.totalPages} onPage={setPage} />
          </>
        ) : null}

        {tab === 'moves' && moves.data ? (
          <>
            <p className="hint">{moves.data.totalElements} movimientos · pulsa uno para ver todos sus efectos</p>
            <MoveTable moves={moves.data.content} expandable highlight={debouncedPrefix} />
            <Pager page={page} totalPages={moves.data.totalPages} onPage={setPage} />
          </>
        ) : null}
      </section>
    </div>
  );
}
