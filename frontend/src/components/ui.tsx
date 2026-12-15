import { useEffect, useRef, useState, type ReactNode } from 'react';
import type { MoveClass, PokemonStats, PokemonType } from '../api/types';
import { CATEGORY_NAMES, STAT_ORDER, STAT_SHORT, TYPE_COLORS, TYPE_NAMES, errorMessage, statColor } from '../lib/format';

export function TypeBadge({ type, small = false }: { type: PokemonType | null | undefined; small?: boolean }) {
  if (!type) return null;
  return (
    <span className={`type-badge${small ? ' type-badge-sm' : ''}`} style={{ background: TYPE_COLORS[type] }}>
      {TYPE_NAMES[type] ?? type}
    </span>
  );
}

export function TypeBadges({ types }: { types: (PokemonType | null | undefined)[] }) {
  return (
    <span className="type-badges">
      {types.filter(Boolean).map((t) => (
        <TypeBadge key={t} type={t} />
      ))}
    </span>
  );
}

export function CategoryBadge({ category }: { category: MoveClass }) {
  return (
    <span className={`cat-badge cat-${category}`} title={CATEGORY_NAMES[category]}>
      {CATEGORY_NAMES[category]}
    </span>
  );
}

export function TrainerAvatar({ url, name, size = 'md' }: { url?: string; name: string; size?: 'sm' | 'md' | 'lg' }) {
  return (
    <span className={`trainer-avatar trainer-avatar-${size}`}>
      {url ? <img src={url} alt="" loading="lazy" /> : null}
      <span className="sr-only">{name}</span>
    </span>
  );
}

export function PokeIcon({ url, name }: { url?: string; name?: string }) {
  if (!url) return <span className="poke-icon poke-icon-empty" aria-hidden="true" />;
  return <img className="poke-icon" src={url} alt={name ?? ''} title={name} loading="lazy" />;
}

export function Loading({ text = 'Cargando…' }: { text?: string }) {
  return (
    <div className="loading" role="status">
      <span className="loading-ball" aria-hidden="true" />
      {text}
    </div>
  );
}

export function ErrorBox({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <div className="message message-error" role="alert">
      <span>{errorMessage(error)}</span>
      {onRetry ? (
        <button type="button" className="button button-sm" onClick={onRetry}>
          Reintentar
        </button>
      ) : null}
    </div>
  );
}

export function Notice({ kind = 'info', children }: { kind?: 'info' | 'error' | 'success' | 'warning'; children: ReactNode }) {
  return <div className={`message message-${kind}`}>{children}</div>;
}

export function FieldError({ errors }: { errors?: string[] }) {
  if (!errors || errors.length === 0) return null;
  return (
    <ul className="field-error">
      {errors.map((m) => (
        <li key={m}>{m}</li>
      ))}
    </ul>
  );
}

export function Pager({ page, totalPages, onPage }: { page: number; totalPages: number; onPage: (p: number) => void }) {
  if (totalPages <= 1) return null;
  return (
    <div className="pager">
      <button type="button" className="button button-sm" disabled={page <= 0} onClick={() => onPage(page - 1)}>
        ‹ Anterior
      </button>
      <span>
        Página {page + 1} de {totalPages}
      </span>
      <button type="button" className="button button-sm" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)}>
        Siguiente ›
      </button>
    </div>
  );
}

export function StatBars({ stats, final }: { stats: PokemonStats; final?: PokemonStats | null }) {
  const total = STAT_ORDER.reduce((s, k) => s + stats[k], 0);
  return (
    <table className="statbars">
      <tbody>
        {STAT_ORDER.map((k) => (
          <tr key={k}>
            <th scope="row">{STAT_SHORT[k]}</th>
            <td className="statbars-value">{stats[k]}</td>
            <td className="statbars-bar">
              <span style={{ width: `${Math.min(100, (stats[k] / 200) * 100)}%`, background: statColor(stats[k]) }} />
            </td>
            {final ? <td className="statbars-final" title="Estadística final en combate">{final[k]}</td> : null}
          </tr>
        ))}
        <tr className="statbars-total">
          <th scope="row">Total</th>
          <td className="statbars-value">{total}</td>
          <td />
          {final ? <td /> : null}
        </tr>
      </tbody>
    </table>
  );
}

// Ventana modal accesible (Escape cierra, foco dentro)
export function Modal({
  title,
  onClose,
  children,
  footer,
  wide = false,
}: {
  title: string;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
  wide?: boolean;
}) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const prev = document.activeElement as HTMLElement | null;
    ref.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('keydown', onKey);
      prev?.focus?.();
    };
  }, [onClose]);

  return (
    <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className={`modal${wide ? ' modal-wide' : ''}`} role="dialog" aria-modal="true" aria-label={title} tabIndex={-1} ref={ref}>
        <div className="modal-head">
          <h2>{title}</h2>
          <button type="button" className="modal-close" aria-label="Cerrar" onClick={onClose}>
            ×
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {footer ? <div className="modal-foot">{footer}</div> : null}
      </div>
    </div>
  );
}

// Icono de categoría al estilo de los simuladores: explosión (físico), ondas (especial), espiral (estado)
const STAR = Array.from({ length: 16 }, (_, i) => {
  const r = i % 2 === 0 ? 5.6 : 2.6;
  const a = (Math.PI * 2 * i) / 16 - Math.PI / 2;
  return `${(16 + r * Math.cos(a) * 1.25).toFixed(2)},${(7 + r * Math.sin(a)).toFixed(2)}`;
}).join(' ');

export function CategoryIcon({ category }: { category: MoveClass }) {
  const label = CATEGORY_NAMES[category];
  return (
    <svg className="cat-icon" viewBox="0 0 32 14" width="32" height="14" role="img" aria-label={label}>
      <title>{label}</title>
      {category === 'physical' ? (
        <>
          <rect x="0.5" y="0.5" width="31" height="13" rx="2.5" fill="#e8653e" stroke="#8c2f15" />
          <polygon points={STAR} fill="#fff1a8" stroke="#d9481f" strokeWidth="0.6" />
          <circle cx="16" cy="7" r="1.6" fill="#f7a43c" />
        </>
      ) : category === 'special' ? (
        <>
          <rect x="0.5" y="0.5" width="31" height="13" rx="2.5" fill="#6e83c6" stroke="#33427a" />
          <ellipse cx="16" cy="7" rx="10" ry="4.6" fill="none" stroke="#e9eeff" strokeWidth="1.1" />
          <ellipse cx="16" cy="7" rx="6.2" ry="2.9" fill="none" stroke="#e9eeff" strokeWidth="1.1" />
          <ellipse cx="16" cy="7" rx="2.4" ry="1.3" fill="#ffffff" />
        </>
      ) : (
        <>
          <rect x="0.5" y="0.5" width="31" height="13" rx="2.5" fill="#c4c4c4" stroke="#6f6f6f" />
          <circle cx="16" cy="7" r="4.8" fill="#ffffff" stroke="#6f6f6f" strokeWidth="0.8" />
          <path d="M16 2.2 A4.8 4.8 0 0 1 16 11.8 A2.4 2.4 0 0 1 16 7 A2.4 2.4 0 0 0 16 2.2 Z" fill="#7a7a7a" />
        </>
      )}
    </svg>
  );
}

// Resalta el principio del nombre que coincide con lo buscado (como los buscadores del teambuilder)
export function Highlight({ text, prefix }: { text: string; prefix?: string }) {
  const p = (prefix ?? '').trim();
  if (!p) return <>{text}</>;
  const norm = (s: string) => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  const t = norm(text);
  const q = norm(p).replace(/[\s_-]+/g, ' ');
  // También coincide "mr-m" con "Mr. Mime": se compara ignorando signos
  const strip = (s: string) => s.replace(/[^a-z0-9]/g, '');
  if (!strip(t).startsWith(strip(q))) return <>{text}</>;
  let count = 0;
  let end = 0;
  const target = strip(q).length;
  while (end < text.length && count < target) {
    if (/[a-z0-9]/.test(norm(text[end]))) count++;
    end++;
  }
  return (
    <>
      <mark className="hl">{text.slice(0, end)}</mark>
      {text.slice(end)}
    </>
  );
}

// Ficha flotante al pasar el ratón o al enfocar con el teclado (como las de los combates de los simuladores)
export function Tooltip({ content, children, className = '' }: { content: ReactNode; children: ReactNode; className?: string }) {
  const [open, setOpen] = useState(false);
  return (
    <span
      className={`tip-wrap ${className}`}
      onMouseEnter={() => setOpen(true)}
      onMouseLeave={() => setOpen(false)}
      onFocus={() => setOpen(true)}
      onBlur={() => setOpen(false)}
    >
      {children}
      {open ? (
        <span className="tip" role="tooltip">
          {content}
        </span>
      ) : null}
    </span>
  );
}
