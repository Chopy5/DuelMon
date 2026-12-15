import { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQueryClient } from '@tanstack/react-query';
import { teamsApi } from '../api/endpoints';
import type { TeamResponse } from '../api/types';
import { useTeams } from '../components/TeamSelect';
import { useToast } from '../components/Toasts';
import { ErrorBox, Loading, Modal, PokeIcon, TypeBadges } from '../components/ui';
import { errorMessage, formatDateTime } from '../lib/format';

export const MAX_TEAMS = 30;

export default function TeamsPage() {
  const teams = useTeams();
  const navigate = useNavigate();
  const toast = useToast();
  const queryClient = useQueryClient();
  const [toDelete, setToDelete] = useState<TeamResponse | null>(null);
  const [busy, setBusy] = useState(false);
  const [search, setSearch] = useState('');
  const [duplicating, setDuplicating] = useState<string | null>(null);

  // Buscar equipos por su nombre o por el de sus Pokémon
  const visible = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!teams.data || !q) return teams.data ?? [];
    return teams.data.filter(
      (t) => t.name.toLowerCase().includes(q) || t.pokemon.some((p) => p.name.toLowerCase().includes(q)),
    );
  }, [teams.data, search]);

  // Duplicar = crear un equipo nuevo con lo mismo (POST /me/teams)
  const duplicate = async (team: TeamResponse) => {
    setDuplicating(team.id);
    try {
      const copyName = `${team.name} (copia)`.slice(0, 100);
      const created = await teamsApi.create({
        name: copyName,
        pokemon: team.pokemon.map((p) => ({ speciesId: p.speciesId, moves: p.moves.map((m) => m.id) })),
      });
      toast.success(`Creada la copia «${created.name}».`);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      await queryClient.invalidateQueries({ queryKey: ['teams'] });
      setDuplicating(null);
    }
  };

  const remove = async () => {
    if (!toDelete) return;
    setBusy(true);
    try {
      await teamsApi.remove(toDelete.id);
      toast.success(`Equipo «${toDelete.name}» borrado.`);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      await queryClient.invalidateQueries({ queryKey: ['teams'] });
      setBusy(false);
      setToDelete(null);
    }
  };

  const count = teams.data?.length ?? 0;

  return (
    <div className="page">
      <section className="panel">
        <div className="panel-head">
          <h1 className="panel-title">Teambuilder</h1>
          <span className="muted">
            {count} / {MAX_TEAMS} equipos
          </span>
          <button
            type="button"
            className="button button-primary"
            disabled={count >= MAX_TEAMS}
            title={count >= MAX_TEAMS ? `Máximo ${MAX_TEAMS} equipos` : undefined}
            onClick={() => navigate('/teams/new')}
          >
            + Nuevo equipo
          </button>
        </div>
        <p className="hint">
          Un equipo tiene de 1 a 6 Pokémon distintos y cada uno lleva exactamente 4 movimientos de los que puede aprender.
        </p>
        {count > 0 ? (
          <div className="teams-toolbar">
            <input
              type="search"
              placeholder="Buscar equipos (por nombre o por Pokémon)…"
              aria-label="Buscar equipos"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        ) : null}
        {count > 0 && visible.length === 0 ? <p className="muted">Ningún equipo coincide con «{search}».</p> : null}

        {teams.isPending ? <Loading /> : null}
        {teams.isError ? <ErrorBox error={teams.error} onRetry={() => teams.refetch()} /> : null}
        {teams.data?.length === 0 ? (
          <div className="empty-state">
            <p>Todavía no tienes equipos.</p>
            <Link to="/teams/new" className="button button-primary">
              Crear mi primer equipo
            </Link>
          </div>
        ) : null}

        <ul className="team-list">
          {visible.map((t) => (
            <li key={t.id} className="team-card">
              <Link to={`/teams/${t.id}`} className="team-card-main">
                <span className="team-card-name">{t.name}</span>
                <span className="team-card-mons">
                  {t.pokemon.map((p, i) => (
                    <span key={i} className="team-card-mon" title={p.name}>
                      <PokeIcon url={p.sprites.icon} name={p.name} />
                      <span className="team-card-mon-name">{p.name}</span>
                      <TypeBadges types={[p.primaryType, p.secondaryType]} />
                    </span>
                  ))}
                </span>
                <small className="muted">Modificado el {formatDateTime(t.updatedAt)}</small>
              </Link>
              <div className="team-card-actions">
                <Link to={`/teams/${t.id}`} className="button button-sm">
                  Editar
                </Link>
                <button
                  type="button"
                  className="button button-sm"
                  disabled={duplicating !== null || count >= MAX_TEAMS}
                  title={count >= MAX_TEAMS ? `Máximo ${MAX_TEAMS} equipos` : 'Crear una copia de este equipo'}
                  onClick={() => duplicate(t)}
                >
                  {duplicating === t.id ? 'Copiando…' : 'Duplicar'}
                </button>
                <button type="button" className="button button-sm button-danger-soft" onClick={() => setToDelete(t)}>
                  Borrar
                </button>
              </div>
            </li>
          ))}
        </ul>
      </section>

      {toDelete ? (
        <Modal
          title="Borrar equipo"
          onClose={() => !busy && setToDelete(null)}
          footer={
            <>
              <button type="button" className="button" disabled={busy} onClick={() => setToDelete(null)}>
                Cancelar
              </button>
              <button type="button" className="button button-danger" disabled={busy} onClick={remove}>
                {busy ? 'Borrando…' : 'Borrar'}
              </button>
            </>
          }
        >
          <p>¿Seguro que quieres borrar el equipo «{toDelete.name}»? No se puede deshacer.</p>
        </Modal>
      ) : null}
    </div>
  );
}
