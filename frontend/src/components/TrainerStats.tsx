import type { TrainerStatResponse } from '../api/types';
import { MODE_NAMES } from '../lib/format';

export default function TrainerStats({ stats }: { stats: TrainerStatResponse[] }) {
  if (stats.length === 0) return <p className="muted">Todavía no hay estadísticas.</p>;
  return (
    <table className="table table-compact stats-table">
      <thead>
        <tr>
          <th scope="col">Modo</th>
          <th scope="col">Victorias</th>
          <th scope="col">Derrotas</th>
          <th scope="col">% victorias</th>
          <th scope="col">ELO</th>
        </tr>
      </thead>
      <tbody>
        {stats.map((s) => {
          const played = s.wins + s.losses;
          return (
            <tr key={s.mode}>
              <td>{MODE_NAMES[s.mode] ?? s.mode}</td>
              <td>{s.wins}</td>
              <td>{s.losses}</td>
              <td>{played ? `${Math.round((s.wins / played) * 100)} %` : '—'}</td>
              <td className="elo">{s.elo}</td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}
