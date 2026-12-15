import { Link } from 'react-router-dom';

export default function NotFoundPage() {
  return (
    <div className="page page-narrow">
      <section className="panel">
        <h1 className="panel-title">Página no encontrada</h1>
        <p>Esta dirección no existe en DuelMon.</p>
        <Link to="/" className="button">
          Ir al inicio
        </Link>
      </section>
    </div>
  );
}
