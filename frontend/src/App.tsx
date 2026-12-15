import type { ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth/AuthContext';
import Layout from './components/Layout';
import { Loading } from './components/ui';
import LoginPage from './pages/LoginPage';
import HomePage from './pages/HomePage';
import ProfilePage from './pages/ProfilePage';
import TrainersPage from './pages/TrainersPage';
import TrainerPage from './pages/TrainerPage';
import TeamsPage from './pages/TeamsPage';
import TeamEditorPage from './pages/TeamEditorPage';
import DexPage from './pages/DexPage';
import SpeciesPage from './pages/SpeciesPage';
import BattlePage from './battle/BattlePage';
import NotFoundPage from './pages/NotFoundPage';

function RequireAuth({ children }: { children: ReactNode }) {
  const { status } = useAuth();
  const location = useLocation();
  if (status === 'loading') return <Loading text="Recuperando tu sesión…" />;
  if (status === 'anonymous') return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  return <>{children}</>;
}

export default function App() {
  const { status } = useAuth();

  return (
    <Routes>
      <Route path="/login" element={status === 'authenticated' ? <Navigate to="/" replace /> : <LoginPage />} />
      <Route element={<Layout />}>
        {/* La Pokédex es pública: se puede consultar sin cuenta */}
        <Route path="/dex" element={<DexPage />} />
        <Route path="/dex/species/:speciesId" element={<SpeciesPage />} />
        <Route path="/" element={<RequireAuth><HomePage /></RequireAuth>} />
        <Route path="/profile" element={<RequireAuth><ProfilePage /></RequireAuth>} />
        <Route path="/trainers" element={<RequireAuth><TrainersPage /></RequireAuth>} />
        <Route path="/trainers/:trainerId" element={<RequireAuth><TrainerPage /></RequireAuth>} />
        <Route path="/teams" element={<RequireAuth><TeamsPage /></RequireAuth>} />
        <Route path="/teams/new" element={<RequireAuth><TeamEditorPage /></RequireAuth>} />
        <Route path="/teams/:teamId" element={<RequireAuth><TeamEditorPage /></RequireAuth>} />
        <Route path="/battles/:battleId" element={<RequireAuth><BattlePage /></RequireAuth>} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
