import { PokeIcon } from '../components/ui';

// Una casilla por miembro del equipo: los Pokémon ya vistos con su icono (en blanco y negro si están
// debilitados) y los que aún no han salido como una Poké Ball, igual que en los simuladores
export type PanelCell =
  | { kind: 'mon'; key: string; icon?: string; name: string; fainted: boolean; active?: boolean }
  | { kind: 'ball'; key: string };

export default function SidePanel({
  name,
  avatarUrl,
  cells,
  align,
}: {
  name: string;
  avatarUrl?: string;
  cells: PanelCell[];
  align: 'top' | 'bottom';
}) {
  return (
    <aside className={`side-panel side-panel-${align}`} aria-label={`Equipo de ${name}`}>
      <div className="side-name">{name}</div>
      <div className="side-avatar">{avatarUrl ? <img src={avatarUrl} alt="" /> : null}</div>
      <div className="side-team">
        {cells.map((c) =>
          c.kind === 'mon' ? (
            <span
              key={c.key}
              className={`side-cell side-mon${c.fainted ? ' fainted' : ''}${c.active ? ' active' : ''}`}
              title={`${c.name}${c.fainted ? ' (debilitado)' : c.active ? ' (en combate)' : ''}`}
            >
              <PokeIcon url={c.icon} name={c.name} />
            </span>
          ) : (
            <span key={c.key} className="side-cell side-unknown" title="Aún no ha salido">
              <span className="ball ok" />
            </span>
          ),
        )}
      </div>
    </aside>
  );
}
