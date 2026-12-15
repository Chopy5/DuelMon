import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { dexApi } from '../api/endpoints';
import type { MoveClass, PokemonType } from '../api/types';
import DexFilters from '../components/DexFilters';
import { MoveTable } from '../components/DexTables';
import { ErrorBox, Loading, StatBars, TypeBadges } from '../components/ui';
import { isStatus } from '../lib/format';
import { playCry } from '../lib/sound';
import { useDebounced } from '../lib/hooks';
import AnimatedSprite from '../components/AnimatedSprite';

export default function SpeciesPage() {
  const { speciesId = '' } = useParams();
  const species = useQuery({
    queryKey: ['dex', 'species', speciesId],
    queryFn: () => dexApi.speciesById(speciesId),
    staleTime: Infinity,
  });

  const [prefix, setPrefix] = useState('');
  const [type, setType] = useState<PokemonType | ''>('');
  const [category, setCategory] = useState<MoveClass | ''>('');
  const debounced = useDebounced(prefix.trim(), 250);

  const learnset = useQuery({
    queryKey: ['dex', 'speciesMoves', speciesId, debounced, type, category],
    queryFn: () => dexApi.speciesMoves(speciesId, { prefix: debounced, type, category }),
    enabled: species.isSuccess,
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  });

  if (species.isPending) return <Loading />;
  if (species.isError) {
    return (
      <div className="page page-narrow">
        <p className="breadcrumb">
          <Link to="/dex">‹ Pokédex</Link>
        </p>
        {isStatus(species.error, 404) ? (
          <section className="panel">
            <h1 className="panel-title">Pokémon no encontrado</h1>
            <p>No hay ningún Pokémon con el identificador «{speciesId}».</p>
          </section>
        ) : (
          <ErrorBox error={species.error} onRetry={() => species.refetch()} />
        )}
      </div>
    );
  }

  const s = species.data;
  return (
    <div className="page">
      <p className="breadcrumb">
        <Link to="/dex">‹ Pokédex</Link>
      </p>
      <section className="panel species-head">
        <div className="species-sprites">
          <AnimatedSprite frames={s.sprites.front} alt={s.name} scale={2} />
          <AnimatedSprite frames={s.sprites.back} alt={`${s.name} de espaldas`} scale={2} />
        </div>
        <div className="species-info">
          <h1>
            <span className="muted">#{String(s.number).padStart(3, '0')}</span> {s.name}
          </h1>
          <TypeBadges types={[s.primaryType, s.secondaryType]} />
          <button type="button" className="button button-sm cry-button" onClick={() => playCry(s.cries.base)}>
            <span aria-hidden="true">♪</span> Escuchar su grito
          </button>
          <h2 className="subhead">Estadísticas base</h2>
          <StatBars stats={s.stats} />
        </div>
      </section>

      <section className="panel">
        <h2 className="panel-title">Movimientos que puede aprender ({s.moves.length})</h2>
        <DexFilters
          prefix={prefix}
          type={type}
          category={category}
          onPrefix={setPrefix}
          onType={setType}
          onCategory={setCategory}
          placeholder="Buscar en su lista de movimientos…"
        />
        {learnset.isPending ? <Loading /> : null}
        {learnset.isError ? <ErrorBox error={learnset.error} onRetry={() => learnset.refetch()} /> : null}
        {learnset.data ? <MoveTable moves={learnset.data} expandable highlight={debounced} /> : null}
      </section>
    </div>
  );
}
