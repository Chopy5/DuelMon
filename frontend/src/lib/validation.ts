// Las mismas reglas que valida la API (RegisterRequest / UpdateTrainerRequest), para avisar antes de enviar.
// La API vuelve a comprobarlo todo: esto solo ahorra peticiones y da mensajes inmediatos.

const USERNAME_RE = /^[A-Za-z0-9_-]+$/;
const MAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateUsername(value: string): string | null {
  const v = value.trim();
  if (!v) return 'El nombre es obligatorio.';
  if (v.length < 2 || v.length > 50) return 'El nombre debe tener entre 2 y 50 caracteres.';
  if (!USERNAME_RE.test(v)) return 'El nombre de usuario solo admite letras, números, guion y guion bajo.';
  return null;
}

export function validateMail(value: string): string | null {
  const v = value.trim();
  if (!v) return 'El correo es obligatorio.';
  if (v.length < 2 || v.length > 150) return 'El correo debe tener entre 2 y 150 caracteres.';
  if (!MAIL_RE.test(v)) return 'El formato del correo no es válido.';
  return null;
}

// BCrypt solo usa los primeros 72 bytes: la API rechaza contraseñas más largas en UTF-8 (ñ, á... ocupan 2 bytes)
export function utf8Bytes(value: string): number {
  return new TextEncoder().encode(value).length;
}

export function validatePassword(value: string): string | null {
  if (!value || !value.trim()) return 'La contraseña es obligatoria y no puede estar en blanco.';
  if (value.length < 8 || value.length > 72) return 'La contraseña debe tener entre 8 y 72 caracteres.';
  if (utf8Bytes(value) > 72) return 'La contraseña ocupa más de 72 bytes (las tildes y la ñ cuentan doble). Acórtala.';
  return null;
}
