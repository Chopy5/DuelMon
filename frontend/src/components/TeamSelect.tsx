import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { teamsApi } from '../api/endpoints';
import type { TeamResponse } from '../api/types';
import { PokeIcon } from './ui';

// Lista de equipos propios para elegir con cuál combatir (como el selector de equipo de la sala)
export function useTeams() {
  return useQuery({ queryKey: ['teams'], queryFn: teamsApi.list });
}

export default function TeamSelect({
  value,
  onChange,
  teams,
}: {
  value: string | null;
  onChange: (id: string) => void;
  teams: TeamResponse[];
}) {
  if (teams.length === 0) {
    return (
      <p className="muted">
        No tienes equipos. <Link to="/teams/new">Crea uno en el Teambuilder</Link> para poder combatir.
      </p>
    );
  }
  return (
    <div className="team-select" role="radiogroup" aria-label="Elige equipo">
      {teams.map((t) => (
        <button
          key={t.id}
          type="button"
          role="radio"
          aria-checked={value === t.id}
          className={`team-select-item${value === t.id ? ' selected' : ''}`}
          onClick={() => onChange(t.id)}
        >
          <span className="team-select-name">{t.name}</span>
          <span className="team-icons">
            {t.pokemon.map((p, i) => (
              <PokeIcon key={i} url={p.sprites.icon} name={p.name} />
            ))}
          </span>
        </button>
      ))}
    </div>
  );
}
