import { useEffect, useRef } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { useAuth } from '../auth/AuthContext';
import { battlesApi, friendsApi, invitesApi } from '../api/endpoints';
import { useToast } from './Toasts';
import { TrainerAvatar } from './ui';
import Logo from './Logo';

// Intervalos de sondeo: la API no tiene WebSocket/SSE, así que el front pregunta cada pocos segundos
const INVITES_POLL_MS = 4000;
const REQUESTS_POLL_MS = 10000;
const ACTIVE_BATTLE_POLL_MS = 4000;

export default function Layout() {
  const { status, me, logout } = useAuth();
  const authed = status === 'authenticated';
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();

  const invitesIn = useQuery({
    queryKey: ['invites', 'IN'],
    queryFn: () => invitesApi.list('IN'),
    enabled: authed,
    refetchInterval: INVITES_POLL_MS,
  });
  const requestsIn = useQuery({
    queryKey: ['friendRequests', 'IN', 0],
    queryFn: () => friendsApi.listRequests('IN', 0, 20),
    enabled: authed,
    refetchInterval: REQUESTS_POLL_MS,
  });
  const active = useQuery({
    queryKey: ['battle', 'active'],
    queryFn: battlesApi.active,
    enabled: authed,
    refetchInterval: ACTIVE_BATTLE_POLL_MS,
  });

  // Aviso de retos nuevos (la primera carga no avisa: solo lo que llega después)
  const seenInvites = useRef<Set<string> | null>(null);
  useEffect(() => {
    if (!invitesIn.data) return;
    const ids = invitesIn.data.map((i) => i.id);
    if (seenInvites.current === null) {
      seenInvites.current = new Set(ids);
      return;
    }
    for (const inv of invitesIn.data) {
      if (!seenInvites.current.has(inv.id)) {
        toast.info(`${inv.sender.username} te ha retado a un combate. Míralo en Inicio.`);
      }
    }
    seenInvites.current = new Set(ids);
  }, [invitesIn.data, toast]);

  const seenRequests = useRef<Set<string> | null>(null);
  useEffect(() => {
    if (!requestsIn.data) return;
    const ids = requestsIn.data.content.map((r) => r.id);
    if (seenRequests.current === null) {
      seenRequests.current = new Set(ids);
      return;
    }
    for (const r of requestsIn.data.content) {
      if (!seenRequests.current.has(r.id)) toast.info(`${r.sender.username} quiere ser tu amigo.`);
    }
    seenRequests.current = new Set(ids);
  }, [requestsIn.data, toast]);

  // Cuando aparece un combate nuevo (p. ej. el rival aceptó tu reto) se abre su pestaña
  const lastActive = useRef<string | null | undefined>(undefined);
  useEffect(() => {
    if (!active.isSuccess) return;
    const id = active.data?.battleId ?? null;
    if (lastActive.current === undefined) {
      lastActive.current = id;
      return;
    }
    if (id && id !== lastActive.current && !location.pathname.startsWith(`/battles/${id}`)) {
      toast.success('¡Han aceptado tu reto! Empieza el combate.');
      navigate(`/battles/${id}`);
    }
    lastActive.current = id;
  }, [active.isSuccess, active.data, location.pathname, navigate, toast]);

  // Al cerrar sesión se olvidan los avisos vistos
  useEffect(() => {
    if (!authed) {
      seenInvites.current = null;
      seenRequests.current = null;
      lastActive.current = undefined;
    }
  }, [authed]);

  const homeBadge = (invitesIn.data?.length ?? 0) + (requestsIn.data?.totalElements ?? 0);
  const activeBattleId = active.data?.battleId;

  const onLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="app">
      <header className="header">
        <Link to={authed ? '/' : '/dex'} className="brand" aria-label="DuelMon, inicio">
          <Logo height={40} />
        </Link>

        <nav className="tabs" aria-label="Secciones">
          {authed ? (
            <>
              <NavLink to="/" end className="tab">
                Inicio
                {homeBadge > 0 ? <span className="tab-badge">{homeBadge}</span> : null}
              </NavLink>
              <NavLink to="/teams" className="tab">
                Equipos
              </NavLink>
            </>
          ) : null}
          <NavLink to="/dex" className="tab">
            Pokédex
          </NavLink>
          {authed ? (
            <NavLink to="/trainers" className="tab">
              Entrenadores
            </NavLink>
          ) : null}
          {authed && activeBattleId ? (
            <NavLink to={`/battles/${activeBattleId}`} className="tab tab-battle">
              <span className="tab-battle-dot" aria-hidden="true" />
              Combate en curso
            </NavLink>
          ) : null}
        </nav>

        <div className="userbar">
          {authed && me ? (
            <>
              <NavLink to="/profile" className="userbar-user" title="Tu perfil">
                <TrainerAvatar url={me.avatar.url} name={me.username} size="sm" />
                <span>{me.username}</span>
              </NavLink>
              <button type="button" className="button button-sm" onClick={onLogout}>
                Cerrar sesión
              </button>
            </>
          ) : status === 'anonymous' ? (
            <Link to="/login" className="button button-sm button-primary">
              Iniciar sesión
            </Link>
          ) : null}
        </div>
      </header>

      <main className="main">
        <Outlet />
      </main>
    </div>
  );
}
