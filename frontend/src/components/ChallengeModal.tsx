import { useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { invitesApi } from '../api/endpoints';
import { errorMessage } from '../lib/format';
import TeamSelect, { useTeams } from './TeamSelect';
import { useToast } from './Toasts';
import { ErrorBox, Loading, Modal, Notice } from './ui';

// Retar a un entrenador: se elige el equipo propio y se envía la invitación (caduca a los 5 minutos)
export default function ChallengeModal({
  trainerId,
  username,
  onClose,
}: {
  trainerId: string;
  username: string;
  onClose: () => void;
}) {
  const teams = useTeams();
  const toast = useToast();
  const queryClient = useQueryClient();
  const [teamId, setTeamId] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!teamId && teams.data && teams.data.length > 0) setTeamId(teams.data[0].id);
  }, [teams.data, teamId]);

  const send = async () => {
    if (!teamId) return;
    setBusy(true);
    setError(null);
    try {
      await invitesApi.send(trainerId, teamId);
      await queryClient.invalidateQueries({ queryKey: ['invites'] });
      toast.success(`Reto enviado a ${username}. Tiene 5 minutos para aceptarlo.`);
      onClose();
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <Modal
      title={`Retar a ${username}`}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="button" onClick={onClose} disabled={busy}>
            Cancelar
          </button>
          <button type="button" className="button button-primary" onClick={send} disabled={busy || !teamId}>
            {busy ? 'Enviando…' : '¡Retar!'}
          </button>
        </>
      }
    >
      {error ? <Notice kind="error">{error}</Notice> : null}
      <p className="muted">Formato: equipos propios. Elige con qué equipo quieres combatir.</p>
      {teams.isPending ? <Loading /> : null}
      {teams.isError ? <ErrorBox error={teams.error} onRetry={() => teams.refetch()} /> : null}
      {teams.data ? <TeamSelect teams={teams.data} value={teamId} onChange={setTeamId} /> : null}
    </Modal>
  );
}
