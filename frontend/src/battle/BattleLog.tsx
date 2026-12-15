import { useEffect, useRef } from 'react';
import type { LogLine } from './scene';

// Registro del combate: cabecera por turno y una línea por evento, siempre desplazado al final
export default function BattleLog({ lines }: { lines: LogLine[] }) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = ref.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [lines.length]);

  return (
    <div className="battle-log" ref={ref} aria-live="polite" aria-label="Registro del combate">
      {lines.length === 0 ? <p className="muted">El combate está a punto de empezar…</p> : null}
      {lines.map((l) =>
        l.kind === 'turn' ? (
          <h3 key={l.id} className="log-turn">
            {l.text}
          </h3>
        ) : (
          <p key={l.id} className={`log-line log-${l.kind}`}>
            {l.strong && l.text.includes(l.strong) ? (
              <>
                {l.text.slice(0, l.text.indexOf(l.strong))}
                <strong>{l.strong}</strong>
                {l.text.slice(l.text.indexOf(l.strong) + l.strong.length)}
              </>
            ) : (
              l.text
            )}
          </p>
        ),
      )}
    </div>
  );
}
