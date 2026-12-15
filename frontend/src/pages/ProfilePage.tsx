import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { useAuth } from '../auth/AuthContext';
import { avatarsApi, meApi } from '../api/endpoints';
import type { UpdateTrainerRequest } from '../api/types';
import { useToast } from '../components/Toasts';
import TrainerStats from '../components/TrainerStats';
import { ErrorBox, FieldError, Loading, Modal, Notice, TrainerAvatar } from '../components/ui';
import { errorMessage, fieldErrors, formatDate } from '../lib/format';
import { validateMail, validatePassword, validateUsername } from '../lib/validation';

export default function ProfilePage() {
  const { me, setMe } = useAuth();
  const meQuery = useQuery({ queryKey: ['me'], queryFn: meApi.get });

  // Mantiene el perfil de la cabecera al día con lo que devuelve /me
  useEffect(() => {
    if (meQuery.data) setMe(meQuery.data);
  }, [meQuery.data, setMe]);

  const profile = meQuery.data ?? me;
  if (!profile) return meQuery.isError ? <ErrorBox error={meQuery.error} onRetry={() => meQuery.refetch()} /> : <Loading />;

  return (
    <div className="page page-narrow">
      <section className="panel profile-card">
        <TrainerAvatar url={profile.avatar.url} name={profile.username} size="lg" />
        <div className="profile-info">
          <h1>{profile.username}</h1>
          <dl className="facts">
            <div>
              <dt>Correo</dt>
              <dd>{profile.mail}</dd>
            </div>
            <div>
              <dt>Monedas</dt>
              <dd>{profile.coins}</dd>
            </div>
            <div>
              <dt>Entrenador desde</dt>
              <dd>{formatDate(profile.registeredAt)}</dd>
            </div>
          </dl>
          <TrainerStats stats={profile.stats} />
        </div>
      </section>

      <AvatarSection currentId={profile.avatar.id} />
      <UsernameSection current={profile.username} />
      <MailSection current={profile.mail} />
      <PasswordSection username={profile.username} />
      <DeleteSection />
    </div>
  );
}

// PATCH /me con manejo común de errores y éxito
function usePatch() {
  const { setMe } = useAuth();
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [errors, setErrors] = useState<Record<string, string[]>>({});

  const run = async (body: UpdateTrainerRequest, success: string): Promise<boolean> => {
    setBusy(true);
    setError(null);
    setErrors({});
    try {
      const updated = await meApi.update(body);
      setMe(updated);
      toast.success(success);
      return true;
    } catch (e) {
      setError(errorMessage(e));
      setErrors(fieldErrors(e));
      return false;
    } finally {
      setBusy(false);
    }
  };
  return { busy, error, errors, setErrors, setError, run };
}

function AvatarSection({ currentId }: { currentId: string }) {
  const avatars = useQuery({ queryKey: ['avatars'], queryFn: avatarsApi.list, staleTime: Infinity });
  const patch = usePatch();
  const [pending, setPending] = useState<string | null>(null);

  const choose = async (id: string) => {
    if (id === currentId || patch.busy) return;
    setPending(id);
    await patch.run({ avatar: id }, 'Avatar actualizado.');
    setPending(null);
  };

  return (
    <section className="panel">
      <h2 className="panel-title">Avatar</h2>
      <p className="muted">Elige cómo te verán los demás entrenadores.</p>
      {patch.error ? <Notice kind="error">{patch.error}</Notice> : null}
      {avatars.isPending ? <Loading /> : null}
      {avatars.isError ? <ErrorBox error={avatars.error} onRetry={() => avatars.refetch()} /> : null}
      {avatars.data ? (
        <div className="avatar-grid" role="radiogroup" aria-label="Avatares disponibles">
          {avatars.data.map((a) => (
            <button
              key={a.id}
              type="button"
              role="radio"
              aria-checked={a.id === currentId}
              className={`avatar-choice${a.id === currentId ? ' selected' : ''}${pending === a.id ? ' pending' : ''}`}
              title={a.id}
              disabled={patch.busy}
              onClick={() => choose(a.id)}
            >
              <img src={a.url} alt={a.id} loading="lazy" />
            </button>
          ))}
        </div>
      ) : null}
    </section>
  );
}

function UsernameSection({ current }: { current: string }) {
  const patch = usePatch();
  const [value, setValue] = useState(current);
  useEffect(() => setValue(current), [current]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const err = validateUsername(value);
    if (err) {
      patch.setErrors({ username: [err] });
      return;
    }
    if (value.trim() === current) {
      patch.setErrors({ username: ['Ese ya es tu nombre.'] });
      return;
    }
    await patch.run({ username: value.trim() }, 'Nombre de entrenador actualizado.');
  };

  return (
    <section className="panel">
      <h2 className="panel-title">Nombre de entrenador</h2>
      <form className="form form-inline" onSubmit={submit} noValidate>
        <label className="field">
          <span>Nombre</span>
          <input value={value} maxLength={50} autoComplete="username" onChange={(e) => setValue(e.target.value)} />
          <FieldError errors={patch.errors.username} />
        </label>
        <button type="submit" className="button" disabled={patch.busy}>
          Guardar nombre
        </button>
      </form>
      {patch.error && !patch.errors.username ? <Notice kind="error">{patch.error}</Notice> : null}
    </section>
  );
}

function MailSection({ current }: { current: string }) {
  const patch = usePatch();
  const [mail, setMail] = useState('');
  const [password, setPassword] = useState('');

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const local: Record<string, string[]> = {};
    const err = validateMail(mail);
    if (err) local.mail = [err];
    else if (mail.trim().toLowerCase() === current) local.mail = ['Ese ya es tu correo.'];
    if (!password) local.currentPassword = ['Escribe tu contraseña actual para confirmar el cambio.'];
    patch.setErrors(local);
    if (Object.keys(local).length) return;
    const ok = await patch.run({ mail: mail.trim().toLowerCase(), currentPassword: password }, 'Correo actualizado.');
    if (ok) {
      setMail('');
      setPassword('');
    }
  };

  return (
    <section className="panel">
      <h2 className="panel-title">Correo electrónico</h2>
      <p className="muted">
        Actual: <strong>{current}</strong>. Para cambiarlo hace falta tu contraseña.
      </p>
      <form className="form form-grid" onSubmit={submit} noValidate>
        <label className="field">
          <span>Nuevo correo</span>
          <input type="email" value={mail} maxLength={150} autoComplete="email" onChange={(e) => setMail(e.target.value)} />
          <FieldError errors={patch.errors.mail} />
        </label>
        <label className="field">
          <span>Contraseña actual</span>
          <input
            type="password"
            value={password}
            maxLength={72}
            autoComplete="current-password"
            onChange={(e) => setPassword(e.target.value)}
          />
          <FieldError errors={patch.errors.currentPassword} />
        </label>
        <div className="form-actions">
          <button type="submit" className="button" disabled={patch.busy}>
            Cambiar correo
          </button>
        </div>
      </form>
      {patch.error && !patch.errors.mail && !patch.errors.currentPassword ? <Notice kind="error">{patch.error}</Notice> : null}
    </section>
  );
}

function PasswordSection({ username }: { username: string }) {
  const { login } = useAuth();
  const toast = useToast();
  const patch = usePatch();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [repeat, setRepeat] = useState('');

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const local: Record<string, string[]> = {};
    if (!current) local.currentPassword = ['Escribe tu contraseña actual.'];
    const err = validatePassword(next);
    if (err) local.newPassword = [err];
    else if (next !== repeat) local.repeat = ['Las contraseñas nuevas no coinciden.'];
    else if (next === current) local.newPassword = ['La nueva contraseña debe ser distinta de la actual.'];
    patch.setErrors(local);
    if (Object.keys(local).length) return;

    const ok = await patch.run({ newPassword: next, currentPassword: current }, 'Contraseña cambiada.');
    if (!ok) return;
    // Cambiar la contraseña revoca todas las sesiones (refresh tokens): se vuelve a entrar con la nueva
    try {
      await login(username, next);
    } catch (e2) {
      toast.error(`Contraseña cambiada, pero no se pudo renovar la sesión: ${errorMessage(e2)}`);
    }
    setCurrent('');
    setNext('');
    setRepeat('');
  };

  return (
    <section className="panel">
      <h2 className="panel-title">Contraseña</h2>
      <p className="muted">Al cambiarla se cierran tus sesiones en otros dispositivos.</p>
      <form className="form form-grid" onSubmit={submit} noValidate>
        <label className="field">
          <span>Contraseña actual</span>
          <input type="password" value={current} maxLength={72} autoComplete="current-password" onChange={(e) => setCurrent(e.target.value)} />
          <FieldError errors={patch.errors.currentPassword} />
        </label>
        <label className="field">
          <span>Nueva contraseña</span>
          <input type="password" value={next} maxLength={72} autoComplete="new-password" onChange={(e) => setNext(e.target.value)} />
          <small className="hint">Entre 8 y 72 caracteres.</small>
          <FieldError errors={patch.errors.newPassword} />
        </label>
        <label className="field">
          <span>Repite la nueva</span>
          <input type="password" value={repeat} maxLength={72} autoComplete="new-password" onChange={(e) => setRepeat(e.target.value)} />
          <FieldError errors={patch.errors.repeat} />
        </label>
        <div className="form-actions">
          <button type="submit" className="button" disabled={patch.busy}>
            Cambiar contraseña
          </button>
        </div>
      </form>
      {patch.error && !patch.errors.newPassword && !patch.errors.currentPassword ? <Notice kind="error">{patch.error}</Notice> : null}
    </section>
  );
}

function DeleteSection() {
  const { forget } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState('');
  const [understood, setUnderstood] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const close = () => {
    if (busy) return;
    setOpen(false);
    setPassword('');
    setUnderstood(false);
    setError(null);
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!password || !understood) return;
    setBusy(true);
    setError(null);
    try {
      await meApi.delete(password);
      forget();
      toast.info('Tu cuenta se ha borrado. ¡Hasta pronto!');
      navigate('/login', { replace: true });
    } catch (err) {
      setError(errorMessage(err));
      setBusy(false);
    }
  };

  return (
    <section className="panel panel-danger">
      <h2 className="panel-title">Borrar la cuenta</h2>
      <p className="muted">
        Se borran tus amistades, solicitudes y equipos y se cancelan tus retos pendientes. Tus combates pasados se conservan
        a nombre de «Usuario eliminado». No se puede deshacer.
      </p>
      <button type="button" className="button button-danger" onClick={() => setOpen(true)}>
        Borrar mi cuenta…
      </button>

      {open ? (
        <Modal
          title="Borrar la cuenta"
          onClose={close}
          footer={
            <>
              <button type="button" className="button" onClick={close} disabled={busy}>
                Cancelar
              </button>
              <button type="submit" form="delete-form" className="button button-danger" disabled={busy || !password || !understood}>
                {busy ? 'Borrando…' : 'Borrar definitivamente'}
              </button>
            </>
          }
        >
          <form id="delete-form" className="form" onSubmit={submit} noValidate>
            {error ? <Notice kind="error">{error}</Notice> : null}
            <label className="field">
              <span>Contraseña</span>
              <input
                type="password"
                autoFocus
                value={password}
                maxLength={72}
                autoComplete="current-password"
                onChange={(e) => setPassword(e.target.value)}
              />
            </label>
            <label className="check">
              <input type="checkbox" checked={understood} onChange={(e) => setUnderstood(e.target.checked)} />
              <span>Entiendo que mi cuenta se borra para siempre.</span>
            </label>
            <p className="hint">Si tienes un combate en curso, ríndete o termínalo antes.</p>
          </form>
        </Modal>
      ) : null}
    </section>
  );
}
