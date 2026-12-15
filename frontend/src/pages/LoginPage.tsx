import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { FieldError, Notice } from '../components/ui';
import Logo from '../components/Logo';
import { errorMessage, fieldErrors } from '../lib/format';
import { validateMail, validatePassword, validateUsername } from '../lib/validation';

type Mode = 'login' | 'register';

export default function LoginPage() {
  const { login, register, expired } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/';

  const [mode, setMode] = useState<Mode>('login');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [errors, setErrors] = useState<Record<string, string[]>>({});

  // Formulario de acceso
  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');

  // Formulario de registro
  const [username, setUsername] = useState('');
  const [mail, setMail] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [repeat, setRepeat] = useState('');

  const switchMode = (m: Mode) => {
    setMode(m);
    setError(null);
    setErrors({});
  };

  const onLogin = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setErrors({});
    if (!identifier.trim() || !password) {
      setError('Escribe tu usuario (o correo) y tu contraseña.');
      return;
    }
    setBusy(true);
    try {
      await login(identifier, password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(errorMessage(err));
      setErrors(fieldErrors(err));
    } finally {
      setBusy(false);
    }
  };

  const onRegister = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    const local: Record<string, string[]> = {};
    const u = validateUsername(username);
    const m = validateMail(mail);
    const p = validatePassword(newPassword);
    if (u) local.username = [u];
    if (m) local.mail = [m];
    if (p) local.password = [p];
    else if (newPassword !== repeat) local.repeat = ['Las contraseñas no coinciden.'];
    setErrors(local);
    if (Object.keys(local).length) return;

    setBusy(true);
    try {
      await register({ username: username.trim(), mail: mail.trim().toLowerCase(), password: newPassword });
      navigate('/', { replace: true });
    } catch (err) {
      setError(errorMessage(err));
      setErrors(fieldErrors(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="login-screen">
      <div className="login-card">
        <h1 className="login-title">
          <Logo height={96} />
        </h1>
        <p className="login-sub">Combates Pokémon por turnos entre entrenadores.</p>

        <div className="segmented" role="tablist" aria-label="Acceso">
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'login'}
            className={mode === 'login' ? 'active' : ''}
            onClick={() => switchMode('login')}
          >
            Iniciar sesión
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'register'}
            className={mode === 'register' ? 'active' : ''}
            onClick={() => switchMode('register')}
          >
            Crear cuenta
          </button>
        </div>

        {expired && mode === 'login' && !error ? (
          <Notice kind="warning">Tu sesión ha caducado. Vuelve a iniciar sesión.</Notice>
        ) : null}
        {error ? <Notice kind="error">{error}</Notice> : null}

        {mode === 'login' ? (
          <form onSubmit={onLogin} className="form" noValidate>
            <label className="field">
              <span>Usuario o correo</span>
              <input
                autoFocus
                autoComplete="username"
                value={identifier}
                maxLength={150}
                onChange={(e) => setIdentifier(e.target.value)}
              />
              <FieldError errors={errors.identifier} />
            </label>
            <label className="field">
              <span>Contraseña</span>
              <input
                type="password"
                autoComplete="current-password"
                value={password}
                maxLength={72}
                onChange={(e) => setPassword(e.target.value)}
              />
              <FieldError errors={errors.password} />
            </label>
            <button type="submit" className="button button-primary button-big" disabled={busy}>
              {busy ? 'Entrando…' : 'Entrar'}
            </button>
          </form>
        ) : (
          <form onSubmit={onRegister} className="form" noValidate>
            <label className="field">
              <span>Nombre de entrenador</span>
              <input
                autoFocus
                autoComplete="username"
                value={username}
                maxLength={50}
                onChange={(e) => setUsername(e.target.value)}
              />
              <small className="hint">De 2 a 50 caracteres: letras, números, guion y guion bajo.</small>
              <FieldError errors={errors.username} />
            </label>
            <label className="field">
              <span>Correo electrónico</span>
              <input type="email" autoComplete="email" value={mail} maxLength={150} onChange={(e) => setMail(e.target.value)} />
              <FieldError errors={errors.mail} />
            </label>
            <label className="field">
              <span>Contraseña</span>
              <input
                type="password"
                autoComplete="new-password"
                value={newPassword}
                maxLength={72}
                onChange={(e) => setNewPassword(e.target.value)}
              />
              <small className="hint">Entre 8 y 72 caracteres.</small>
              <FieldError errors={errors.password} />
            </label>
            <label className="field">
              <span>Repite la contraseña</span>
              <input type="password" autoComplete="new-password" value={repeat} maxLength={72} onChange={(e) => setRepeat(e.target.value)} />
              <FieldError errors={errors.repeat} />
            </label>
            <button type="submit" className="button button-primary button-big" disabled={busy}>
              {busy ? 'Creando cuenta…' : 'Crear cuenta y entrar'}
            </button>
          </form>
        )}

        <p className="login-foot">
          <Link to="/dex">Consultar la Pokédex sin cuenta</Link>
        </p>
      </div>
    </div>
  );
}
