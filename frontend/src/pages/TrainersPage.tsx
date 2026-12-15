import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { trainersApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { ErrorBox, Loading, Notice, TrainerAvatar } from '../components/ui';
import { useDebounced } from '../lib/hooks';

// La API limita esta búsqueda a 20 peticiones por minuto: se espera a que el usuario deje de escribir
const SEARCH_DEBOUNCE_MS = 600;

export default function TrainersPage() {
  const { me } = useAuth();
  const [params, setParams] = useSearchParams();
  const [text, setText] = useState(params.get('q') ?? '');
  const debounced = useDebounced(text.trim(), SEARCH_DEBOUNCE_MS);
  const query = debounced.length >= 2 ? debounced : '';

  const results = useQuery({
    queryKey: ['trainers', 'search', query.toLowerCase()],
    queryFn: () => trainersApi.search(query),
    enabled: query.length >= 2,
    staleTime: 30_000,
  });

  const submit = (e: FormEvent) => {
    e.preventDefault();
    const q = text.trim();
    setParams(q ? { q } : {}, { replace: true });
  };

  return (
    <div className="page page-narrow">
      <section className="panel">
        <h1 className="panel-title">Buscar entrenadores</h1>
        <form className="searchbar" onSubmit={submit} role="search">
          <input
            type="search"
            autoFocus
            placeholder="Escribe el principio del nombre (mínimo 2 letras)"
            value={text}
            maxLength={50}
            aria-label="Nombre del entrenador"
            onChange={(e) => {
              setText(e.target.value);
              setParams(e.target.value.trim() ? { q: e.target.value.trim() } : {}, { replace: true });
            }}
          />
        </form>
        <p className="hint">Se muestran como mucho 20 entrenadores, por orden alfabético.</p>

        {text.trim().length === 1 ? <p className="muted">Escribe al menos 2 letras.</p> : null}
        {results.isFetching && !results.data ? <Loading text="Buscando…" /> : null}
        {results.isError ? <ErrorBox error={results.error} onRetry={() => results.refetch()} /> : null}
        {results.data && query ? (
          results.data.length === 0 ? (
            <Notice>No hay entrenadores cuyo nombre empiece por «{query}».</Notice>
          ) : (
            <ul className="trainer-list">
              {results.data.map((t) => (
                <li key={t.id}>
                  <Link to={`/trainers/${t.id}`} className="trainer-row">
                    <TrainerAvatar url={t.avatar.url} name={t.username} size="sm" />
                    <span className="trainer-row-name">{t.username}</span>
                    {t.id === me?.id ? <span className="pill">Tú</span> : null}
                    <span className="trainer-row-go" aria-hidden="true">
                      Ver perfil
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )
        ) : null}
      </section>
    </div>
  );
}
