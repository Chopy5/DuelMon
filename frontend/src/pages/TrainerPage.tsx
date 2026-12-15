import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../api/client';
import { friendsApi, trainersApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import ChallengeModal from '../components/ChallengeModal';
import { useToast } from '../components/Toasts';
import TrainerStats from '../components/TrainerStats';
import { ErrorBox, Loading, Modal, Notice, TrainerAvatar } from '../components/ui';
import { countdown, errorMessage, formatDate, isStatus } from '../lib/format';
import { useNow } from '../lib/hooks';

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export default function TrainerPage() {
  const { trainerId = '' } = useParams();
  const { me } = useAuth();
  const validId = UUID_RE.test(trainerId);

  const trainer = useQuery({
    queryKey: ['trainer', trainerId],
    queryFn: () => trainersApi.get(trainerId),
    enabled: validId,
  });

  if (!validId) return <NotFound />;
  if (trainer.isPending) return <Loading />;
  if (trainer.isError) {
    return isStatus(trainer.error, 404) ? <NotFound /> : <ErrorBox error={trainer.error} onRetry={() => trainer.refetch()} />;
  }

  const t = trainer.data;
  const isSelf = me?.id === t.id;

  return (
    <div className="page page-narrow">
      <p className="breadcrumb">
        <Link to="/trainers">‹ Buscar entrenadores</Link>
      </p>
      <section className="panel profile-card">
        <TrainerAvatar url={t.avatar.url} name={t.username} size="lg" />
        <div className="profile-info">
          <h1>{t.username}</h1>
          <dl className="facts">
            <div>
              <dt>Entrenador desde</dt>
              <dd>{formatDate(t.registeredAt)}</dd>
            </div>
          </dl>
          <TrainerStats stats={t.stats} />
        </div>
      </section>

      {isSelf ? (
        <section className="panel">
          <p>
            Este es tu perfil público. <Link to="/profile">Editar mi perfil</Link>
          </p>
        </section>
      ) : (
        <RelationPanel trainerId={t.id} username={t.username} />
      )}
    </div>
  );
}

function NotFound() {
  return (
    <div className="page page-narrow">
      <section className="panel">
        <h1 className="panel-title">Entrenador no encontrado</h1>
        <p>Este entrenador no existe o ha borrado su cuenta.</p>
        <Link to="/trainers" className="button">
          Buscar entrenadores
        </Link>
      </section>
    </div>
  );
}

// Relación conmigo: amigos, solicitud enviada, solicitud recibida o nada. Más el botón de retar.
function RelationPanel({ trainerId, username }: { trainerId: string; username: string }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const now = useNow(1000);
  const [busy, setBusy] = useState(false);
  const [challenge, setChallenge] = useState(false);
  const [confirmRemove, setConfirmRemove] = useState(false);

  // GET /me/friends/{id}: 200 = sois amigos, 404 = no
  const friend = useQuery({
    queryKey: ['friend', trainerId],
    queryFn: async () => {
      try {
        return await friendsApi.get(trainerId);
      } catch (e) {
        if (e instanceof ApiError && e.status === 404) return null;
        throw e;
      }
    },
  });
  // Las pendientes enviadas son como mucho 50: caben en una página
  const outgoing = useQuery({ queryKey: ['friendRequests', 'OUT', 'all'], queryFn: () => friendsApi.listRequests('OUT', 0, 50) });
  const incoming = useQuery({ queryKey: ['friendRequests', 'IN', 'all'], queryFn: () => friendsApi.listRequests('IN', 0, 50) });

  const sent = outgoing.data?.content.find((r) => r.receiver.id === trainerId);
  const received = incoming.data?.content.find((r) => r.sender.id === trainerId);

  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['friend', trainerId] }),
      queryClient.invalidateQueries({ queryKey: ['friendRequests'] }),
      queryClient.invalidateQueries({ queryKey: ['friends'] }),
    ]);

  const run = async (action: () => Promise<unknown>, ok: string, resolvedMsg?: string) => {
    setBusy(true);
    try {
      await action();
      toast.success(ok);
    } catch (e) {
      // Aceptar/rechazar algo ya resuelto da 404 o 409: se trata como "ya estaba resuelta"
      if (resolvedMsg && isStatus(e, 404, 409)) toast.info(resolvedMsg);
      else toast.error(errorMessage(e));
    } finally {
      await refresh();
      setBusy(false);
    }
  };

  const loading = friend.isPending || outgoing.isPending || incoming.isPending;
  const loadError = friend.error ?? outgoing.error ?? incoming.error;

  return (
    <section className="panel">
      <h2 className="panel-title">Tú y {username}</h2>
      {loading ? <Loading /> : null}
      {loadError ? <ErrorBox error={loadError} onRetry={refresh} /> : null}

      {!loading && !loadError ? (
        <div className="relation">
          {friend.data ? (
            <>
              <Notice kind="success">Sois amigos desde el {formatDate(friend.data.since)}.</Notice>
              <div className="button-row">
                <button type="button" className="button button-primary" onClick={() => setChallenge(true)}>
                  Retar a combate
                </button>
                <button type="button" className="button" disabled={busy} onClick={() => setConfirmRemove(true)}>
                  Eliminar de amigos
                </button>
              </div>
            </>
          ) : received ? (
            <>
              <Notice>
                {username} te ha enviado una solicitud de amistad (caduca en {countdown(received.expiresAt, now)}).
              </Notice>
              <div className="button-row">
                <button
                  type="button"
                  className="button button-primary"
                  disabled={busy}
                  onClick={() => run(() => friendsApi.accept(received.id), `Ahora eres amigo de ${username}.`, 'Esa solicitud ya estaba resuelta.')}
                >
                  Aceptar
                </button>
                <button
                  type="button"
                  className="button"
                  disabled={busy}
                  onClick={() => run(() => friendsApi.decline(received.id), 'Solicitud rechazada.', 'Esa solicitud ya estaba resuelta.')}
                >
                  Rechazar
                </button>
                <button type="button" className="button" onClick={() => setChallenge(true)}>
                  Retar a combate
                </button>
              </div>
            </>
          ) : sent ? (
            <>
              <Notice>Solicitud de amistad enviada. Caduca en {countdown(sent.expiresAt, now)}.</Notice>
              <div className="button-row">
                <button
                  type="button"
                  className="button"
                  disabled={busy}
                  onClick={() => run(() => friendsApi.cancel(sent.id), 'Solicitud retirada.', 'Esa solicitud ya no estaba pendiente.')}
                >
                  Retirar solicitud
                </button>
                <button type="button" className="button button-primary" onClick={() => setChallenge(true)}>
                  Retar a combate
                </button>
              </div>
            </>
          ) : (
            <div className="button-row">
              <button
                type="button"
                className="button button-primary"
                disabled={busy}
                onClick={() => run(() => friendsApi.send(trainerId), `Solicitud de amistad enviada a ${username}.`)}
              >
                Enviar solicitud de amistad
              </button>
              <button type="button" className="button" onClick={() => setChallenge(true)}>
                Retar a combate
              </button>
            </div>
          )}
        </div>
      ) : null}

      {challenge ? <ChallengeModal trainerId={trainerId} username={username} onClose={() => setChallenge(false)} /> : null}

      {confirmRemove ? (
        <Modal
          title="Eliminar de amigos"
          onClose={() => setConfirmRemove(false)}
          footer={
            <>
              <button type="button" className="button" onClick={() => setConfirmRemove(false)}>
                Cancelar
              </button>
              <button
                type="button"
                className="button button-danger"
                disabled={busy}
                onClick={async () => {
                  setConfirmRemove(false);
                  await run(() => friendsApi.remove(trainerId), `${username} ya no está en tu lista de amigos.`, 'Ya no erais amigos.');
                }}
              >
                Eliminar
              </button>
            </>
          }
        >
          <p>¿Seguro que quieres eliminar a {username} de tus amigos? Se perderá vuestro historial cara a cara.</p>
        </Modal>
      ) : null}
    </section>
  );
}
