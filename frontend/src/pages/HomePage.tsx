import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { battlesApi, friendsApi, invitesApi } from '../api/endpoints';
import type { BattleInviteResponse, InboxDirection, TeamResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import ChallengeModal from '../components/ChallengeModal';
import TeamSelect, { useTeams } from '../components/TeamSelect';
import { useToast } from '../components/Toasts';
import { ErrorBox, Loading, Pager, TrainerAvatar } from '../components/ui';
import { countdown, errorMessage, formatDate, isStatus } from '../lib/format';
import { useNow } from '../lib/hooks';

const OUT_POLL_MS = 4000;

export default function HomePage() {
  const { me } = useAuth();
  return (
    <div className="page lobby">
      <div className="lobby-col">
        <BattlePanel />
        <IncomingInvites />
        <OutgoingInvites />
      </div>
      <div className="lobby-col">
        <section className="panel welcome">
          <h1>¡Hola, {me?.username}!</h1>
          <p className="muted">
            Reta a tus amigos, prepara equipos en el <Link to="/teams">Teambuilder</Link> o consulta la{' '}
            <Link to="/dex">Pokédex</Link>.
          </p>
        </section>
        <FriendsPanel />
        <FriendRequestsPanel />
      </div>
    </div>
  );
}

// ---------- Combate: volver al combate en curso o retar a un amigo ----------
function BattlePanel() {
  const toast = useToast();
  const queryClient = useQueryClient();
  const active = useQuery({ queryKey: ['battle', 'active'], queryFn: battlesApi.active });
  const friends = useQuery({ queryKey: ['friends', 'all'], queryFn: () => friendsApi.list(0, 50) });
  const teams = useTeams();
  const [friendId, setFriendId] = useState('');
  const [teamId, setTeamId] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!teamId && teams.data && teams.data.length > 0) setTeamId(teams.data[0].id);
  }, [teams.data, teamId]);

  if (active.data) {
    return (
      <section className="panel battle-cta">
        <h2 className="panel-title">Combate en curso</h2>
        <p>Tienes un combate sin terminar (turno {active.data.turn}).</p>
        <Link to={`/battles/${active.data.battleId}`} className="button button-battle">
          Volver al combate
        </Link>
      </section>
    );
  }

  const friendList = friends.data?.content ?? [];
  const chosen = friendList.find((f) => f.trainer.id === friendId);

  const send = async () => {
    if (!chosen || !teamId) return;
    setBusy(true);
    try {
      await invitesApi.send(chosen.trainer.id, teamId);
      toast.success(`Reto enviado a ${chosen.trainer.username}. Tiene 5 minutos para aceptarlo.`);
      setFriendId('');
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      await queryClient.invalidateQueries({ queryKey: ['invites', 'OUT'] });
      setBusy(false);
    }
  };

  return (
    <section className="panel battle-cta">
      <h2 className="panel-title">Combatir</h2>
      <label className="field">
        <span>Rival</span>
        <select value={friendId} onChange={(e) => setFriendId(e.target.value)} disabled={friendList.length === 0}>
          <option value="">{friendList.length ? 'Elige un amigo…' : 'Aún no tienes amigos'}</option>
          {friendList.map((f) => (
            <option key={f.trainer.id} value={f.trainer.id}>
              {f.trainer.username}
            </option>
          ))}
        </select>
      </label>
      <p className="hint">
        También puedes retar a cualquiera desde su perfil: <Link to="/trainers">buscar entrenadores</Link>.
      </p>
      <div className="field">
        <span>Equipo</span>
        {teams.isPending ? <Loading /> : teams.data ? <TeamSelect teams={teams.data} value={teamId} onChange={setTeamId} /> : null}
      </div>
      <button type="button" className="button button-battle" disabled={!chosen || !teamId || busy} onClick={send}>
        {busy ? 'Enviando…' : '¡Retar!'}
      </button>
    </section>
  );
}

// ---------- Retos recibidos ----------
function IncomingInvites() {
  const invites = useQuery({ queryKey: ['invites', 'IN'], queryFn: () => invitesApi.list('IN') });
  const teams = useTeams();
  const now = useNow(1000);

  return (
    <section className="panel">
      <h2 className="panel-title">
        Retos recibidos {invites.data?.length ? <span className="count">{invites.data.length}</span> : null}
      </h2>
      {invites.isPending ? <Loading /> : null}
      {invites.isError ? <ErrorBox error={invites.error} onRetry={() => invites.refetch()} /> : null}
      {invites.data?.length === 0 ? <p className="muted">Nadie te ha retado todavía.</p> : null}
      <ul className="inbox">
        {invites.data
          ?.filter((i) => new Date(i.expiresAt).getTime() > now)
          .map((inv) => (
            <IncomingInvite key={inv.id} invite={inv} teams={teams.data ?? []} now={now} />
          ))}
      </ul>
    </section>
  );
}

function IncomingInvite({ invite, teams, now }: { invite: BattleInviteResponse; teams: TeamResponse[]; now: number }) {
  const toast = useToast();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [teamId, setTeamId] = useState<string>(teams[0]?.id ?? '');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!teamId && teams.length > 0) setTeamId(teams[0].id);
  }, [teams, teamId]);

  const accept = async () => {
    if (!teamId) return;
    setBusy(true);
    try {
      const res = await invitesApi.accept(invite.id, teamId);
      await queryClient.invalidateQueries({ queryKey: ['battle', 'active'] });
      if (res.battleId) navigate(`/battles/${res.battleId}`);
    } catch (e) {
      if (isStatus(e, 409)) toast.info(errorMessage(e));
      else toast.error(errorMessage(e));
      setBusy(false);
    } finally {
      queryClient.invalidateQueries({ queryKey: ['invites'] });
    }
  };

  const decline = async () => {
    setBusy(true);
    try {
      await invitesApi.decline(invite.id);
      toast.info(`Has rechazado el reto de ${invite.sender.username}.`);
    } catch (e) {
      if (isStatus(e, 404, 409)) toast.info('Ese reto ya no estaba pendiente.');
      else toast.error(errorMessage(e));
    } finally {
      await queryClient.invalidateQueries({ queryKey: ['invites'] });
      setBusy(false);
    }
  };

  return (
    <li className="inbox-item">
      <div className="inbox-head">
        <Link to={`/trainers/${invite.sender.id}`} className="strong">
          {invite.sender.username}
        </Link>{' '}
        te reta a un combate
        <span className="inbox-time" title="Tiempo para aceptar">
          {countdown(invite.expiresAt, now)}
        </span>
      </div>
      {teams.length === 0 ? (
        <p className="hint">
          Necesitas un equipo para aceptar. <Link to="/teams/new">Crear equipo</Link>
        </p>
      ) : (
        <div className="inbox-actions">
          <select value={teamId} onChange={(e) => setTeamId(e.target.value)} aria-label="Equipo con el que aceptas">
            {teams.map((t) => (
              <option key={t.id} value={t.id}>
                {t.name} ({t.pokemon.length})
              </option>
            ))}
          </select>
          <button type="button" className="button button-primary button-sm" disabled={busy || !teamId} onClick={accept}>
            Aceptar
          </button>
          <button type="button" className="button button-sm" disabled={busy} onClick={decline}>
            Rechazar
          </button>
        </div>
      )}
    </li>
  );
}

// ---------- Retos enviados ----------
const STATUS_TEXT: Record<string, string> = {
  declined: 'ha rechazado tu reto',
  expired: 'no respondió a tiempo: tu reto ha caducado',
  cancelled: 'tu reto se ha cancelado',
};

function OutgoingInvites() {
  const toast = useToast();
  const queryClient = useQueryClient();
  const now = useNow(1000);
  const invites = useQuery({
    queryKey: ['invites', 'OUT'],
    queryFn: () => invitesApi.list('OUT'),
    refetchInterval: OUT_POLL_MS,
  });

  // Un reto enviado que deja de estar pendiente desaparece de la lista: se consulta para contar qué pasó
  const known = useRef<Map<string, BattleInviteResponse>>(new Map());
  const cancelledByMe = useRef<Set<string>>(new Set());
  useEffect(() => {
    if (!invites.data) return;
    const current = new Map(invites.data.map((i) => [i.id, i]));
    for (const [id, inv] of known.current) {
      if (!current.has(id) && !cancelledByMe.current.has(id)) {
        invitesApi
          .get(id)
          .then((res) => {
            const text = STATUS_TEXT[res.status];
            if (text) toast.info(res.status === 'declined' ? `${inv.receiver.username} ${text}.` : `${inv.receiver.username}: ${text}.`);
          })
          .catch(() => undefined);
      }
    }
    known.current = current;
  }, [invites.data, toast]);

  const cancel = async (inv: BattleInviteResponse) => {
    cancelledByMe.current.add(inv.id);
    try {
      await invitesApi.cancel(inv.id);
      toast.info(`Reto a ${inv.receiver.username} cancelado.`);
    } catch (e) {
      if (isStatus(e, 404, 409)) toast.info('Ese reto ya no estaba pendiente.');
      else toast.error(errorMessage(e));
    } finally {
      queryClient.invalidateQueries({ queryKey: ['invites', 'OUT'] });
    }
  };

  return (
    <section className="panel">
      <h2 className="panel-title">Retos enviados</h2>
      {invites.isPending ? <Loading /> : null}
      {invites.isError ? <ErrorBox error={invites.error} onRetry={() => invites.refetch()} /> : null}
      {invites.data?.length === 0 ? <p className="muted">No tienes retos pendientes.</p> : null}
      <ul className="inbox">
        {invites.data?.map((inv) => (
          <li key={inv.id} className="inbox-item">
            <div className="inbox-head">
              Esperando a{' '}
              <Link to={`/trainers/${inv.receiver.id}`} className="strong">
                {inv.receiver.username}
              </Link>
              <span className="inbox-time">{countdown(inv.expiresAt, now)}</span>
            </div>
            <div className="inbox-actions">
              <span className="waiting-dots" aria-hidden="true" />
              <button type="button" className="button button-sm" onClick={() => cancel(inv)}>
                Cancelar reto
              </button>
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}

// ---------- Amigos ----------
function FriendsPanel() {
  const [page, setPage] = useState(0);
  const friends = useQuery({ queryKey: ['friends', page], queryFn: () => friendsApi.list(page, 20) });
  const [challenge, setChallenge] = useState<{ id: string; username: string } | null>(null);

  return (
    <section className="panel">
      <h2 className="panel-title">
        Amigos {friends.data ? <span className="count">{friends.data.totalElements}</span> : null}
      </h2>
      {friends.isPending ? <Loading /> : null}
      {friends.isError ? <ErrorBox error={friends.error} onRetry={() => friends.refetch()} /> : null}
      {friends.data?.totalElements === 0 ? (
        <p className="muted">
          Todavía no tienes amigos. <Link to="/trainers">Busca entrenadores</Link> y envíales una solicitud.
        </p>
      ) : null}
      <ul className="friend-list">
        {friends.data?.content.map((f) => (
          <li key={f.trainer.id} className="friend-item">
            <Link to={`/trainers/${f.trainer.id}`} className="friend-link">
              <TrainerAvatar url={f.trainer.avatar.url} name={f.trainer.username} size="sm" />
              <span>
                <span className="strong">{f.trainer.username}</span>
                <small className="muted">Amigos desde el {formatDate(f.since)}</small>
              </span>
            </Link>
            <button
              type="button"
              className="button button-sm"
              onClick={() => setChallenge({ id: f.trainer.id, username: f.trainer.username })}
            >
              Retar
            </button>
          </li>
        ))}
      </ul>
      {friends.data ? <Pager page={page} totalPages={friends.data.totalPages} onPage={setPage} /> : null}
      {challenge ? (
        <ChallengeModal trainerId={challenge.id} username={challenge.username} onClose={() => setChallenge(null)} />
      ) : null}
    </section>
  );
}

// ---------- Solicitudes de amistad ----------
function FriendRequestsPanel() {
  const toast = useToast();
  const queryClient = useQueryClient();
  const now = useNow(30_000);
  const [direction, setDirection] = useState<InboxDirection>('IN');
  const [page, setPage] = useState(0);
  const [busyId, setBusyId] = useState<string | null>(null);

  const requests = useQuery({
    queryKey: ['friendRequests', direction, page],
    queryFn: () => friendsApi.listRequests(direction, page, 20),
  });

  const act = async (id: string, action: () => Promise<unknown>, ok: string) => {
    setBusyId(id);
    try {
      await action();
      toast.success(ok);
    } catch (e) {
      if (isStatus(e, 404, 409)) toast.info('Esa solicitud ya estaba resuelta.');
      else toast.error(errorMessage(e));
    } finally {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['friendRequests'] }),
        queryClient.invalidateQueries({ queryKey: ['friends'] }),
        queryClient.invalidateQueries({ queryKey: ['friend'] }),
      ]);
      setBusyId(null);
    }
  };

  const changeDirection = (d: InboxDirection) => {
    setDirection(d);
    setPage(0);
  };

  return (
    <section className="panel">
      <h2 className="panel-title">Solicitudes de amistad</h2>
      <div className="segmented segmented-sm" role="tablist">
        <button type="button" role="tab" aria-selected={direction === 'IN'} className={direction === 'IN' ? 'active' : ''} onClick={() => changeDirection('IN')}>
          Recibidas
        </button>
        <button type="button" role="tab" aria-selected={direction === 'OUT'} className={direction === 'OUT' ? 'active' : ''} onClick={() => changeDirection('OUT')}>
          Enviadas
        </button>
      </div>
      {requests.isPending ? <Loading /> : null}
      {requests.isError ? <ErrorBox error={requests.error} onRetry={() => requests.refetch()} /> : null}
      {requests.data?.totalElements === 0 ? (
        <p className="muted">{direction === 'IN' ? 'No tienes solicitudes pendientes.' : 'No has enviado solicitudes pendientes.'}</p>
      ) : null}
      <ul className="friend-list">
        {requests.data?.content.map((r) => {
          const other = direction === 'IN' ? r.sender : r.receiver;
          return (
            <li key={r.id} className="friend-item">
              <Link to={`/trainers/${other.id}`} className="friend-link">
                <TrainerAvatar url={other.avatar.url} name={other.username} size="sm" />
                <span>
                  <span className="strong">{other.username}</span>
                  <small className="muted">Caduca en {countdown(r.expiresAt, now)}</small>
                </span>
              </Link>
              {direction === 'IN' ? (
                <span className="button-row">
                  <button
                    type="button"
                    className="button button-sm button-primary"
                    disabled={busyId === r.id}
                    onClick={() => act(r.id, () => friendsApi.accept(r.id), `Ahora eres amigo de ${other.username}.`)}
                  >
                    Aceptar
                  </button>
                  <button
                    type="button"
                    className="button button-sm"
                    disabled={busyId === r.id}
                    onClick={() => act(r.id, () => friendsApi.decline(r.id), 'Solicitud rechazada.')}
                  >
                    Rechazar
                  </button>
                </span>
              ) : (
                <button
                  type="button"
                  className="button button-sm"
                  disabled={busyId === r.id}
                  onClick={() => act(r.id, () => friendsApi.cancel(r.id), 'Solicitud retirada.')}
                >
                  Retirar
                </button>
              )}
            </li>
          );
        })}
      </ul>
      {requests.data ? <Pager page={page} totalPages={requests.data.totalPages} onPage={setPage} /> : null}
    </section>
  );
}
