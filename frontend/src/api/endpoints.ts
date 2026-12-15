import { publicRequest, request } from './client';
import type {
  AvatarResponse,
  BattleActionRequest,
  BattleEventsResponse,
  BattleInviteResponse,
  BattleView,
  FriendRequestResponse,
  FriendResponse,
  InboxDirection,
  LoginRequest,
  MoveClass,
  MoveResponse,
  MyTrainerResponse,
  PageResponse,
  PokemonType,
  PublicTrainerResponse,
  RegisterRequest,
  SpeciesResponse,
  SpeciesSummary,
  TeamRequest,
  TeamResponse,
  TokenResponse,
  TrainerSummary,
  UpdateTrainerRequest,
  UUID,
} from './types';

// Una función por endpoint de la API (44 en total). Las rutas van sin el prefijo /api/v1.

// ---------- Auth (públicos) ----------
export const authApi = {
  register: (body: RegisterRequest) => publicRequest<MyTrainerResponse>('POST', '/auth/register', body),
  login: (body: LoginRequest) => publicRequest<TokenResponse>('POST', '/auth/login', body),
  refresh: (refreshToken: string) => publicRequest<TokenResponse>('POST', '/auth/refresh', { refreshToken }),
  logout: (refreshToken: string) => publicRequest<void>('POST', '/auth/logout', { refreshToken }),
};

// ---------- Perfil propio ----------
export const meApi = {
  get: () => request<MyTrainerResponse>('GET', '/me'),
  update: (body: UpdateTrainerRequest) => request<MyTrainerResponse>('PATCH', '/me', { body }),
  delete: (password: string) => request<void>('POST', '/me/delete', { body: { password } }),
};

// ---------- Entrenadores ----------
export const trainersApi = {
  search: (name: string) => request<TrainerSummary[]>('GET', '/trainers', { query: { name } }),
  get: (id: UUID) => request<PublicTrainerResponse>('GET', `/trainers/${id}`),
  byUsername: (username: string) =>
    request<TrainerSummary>('GET', `/trainers/by-username/${encodeURIComponent(username)}`),
};

// ---------- Avatares (públicos) ----------
export const avatarsApi = {
  list: () => request<AvatarResponse[]>('GET', '/avatars', { auth: false }),
  get: (id: string) => request<AvatarResponse>('GET', `/avatars/${encodeURIComponent(id)}`, { auth: false }),
};

// ---------- Amistades ----------
export const friendsApi = {
  list: (page = 0, size = 20) => request<PageResponse<FriendResponse>>('GET', '/me/friends', { query: { page, size } }),
  get: (friendId: UUID) => request<FriendResponse>('GET', `/me/friends/${friendId}`),
  remove: (friendId: UUID) => request<void>('DELETE', `/me/friends/${friendId}`),
  listRequests: (direction: InboxDirection, page = 0, size = 20) =>
    request<PageResponse<FriendRequestResponse>>('GET', '/me/friend-requests', { query: { direction, page, size } }),
  getRequest: (requestId: UUID) => request<FriendRequestResponse>('GET', `/me/friend-requests/${requestId}`),
  send: (trainerId: UUID) => request<FriendRequestResponse>('POST', '/me/friend-requests', { body: { trainerId } }),
  accept: (requestId: UUID) => request<FriendResponse>('POST', `/me/friend-requests/${requestId}/accept`),
  decline: (requestId: UUID) => request<void>('POST', `/me/friend-requests/${requestId}/decline`),
  cancel: (requestId: UUID) => request<void>('DELETE', `/me/friend-requests/${requestId}`),
};

// ---------- Equipos ----------
export const teamsApi = {
  list: () => request<TeamResponse[]>('GET', '/me/teams'),
  get: (teamId: UUID) => request<TeamResponse>('GET', `/me/teams/${teamId}`),
  create: (body: TeamRequest) => request<TeamResponse>('POST', '/me/teams', { body }),
  update: (teamId: UUID, body: TeamRequest) => request<TeamResponse>('PUT', `/me/teams/${teamId}`, { body }),
  remove: (teamId: UUID) => request<void>('DELETE', `/me/teams/${teamId}`),
};

// ---------- Invitaciones de combate ----------
export const invitesApi = {
  list: (direction: InboxDirection) => request<BattleInviteResponse[]>('GET', '/me/battle-invites', { query: { direction } }),
  get: (inviteId: UUID) => request<BattleInviteResponse>('GET', `/me/battle-invites/${inviteId}`),
  send: (trainerId: UUID, teamId: UUID) =>
    request<BattleInviteResponse>('POST', '/me/battle-invites', { body: { trainerId, teamId } }),
  accept: (inviteId: UUID, teamId: UUID) =>
    request<BattleInviteResponse>('POST', `/me/battle-invites/${inviteId}/accept`, { body: { teamId } }),
  decline: (inviteId: UUID) => request<void>('POST', `/me/battle-invites/${inviteId}/decline`),
  cancel: (inviteId: UUID) => request<void>('DELETE', `/me/battle-invites/${inviteId}`),
};

// ---------- Combates ----------
export const battlesApi = {
  // 200 con la vista o 204 (undefined) si no hay combate en curso
  active: async () => (await request<BattleView | undefined>('GET', '/battles/active')) ?? null,
  get: (battleId: UUID) => request<BattleView>('GET', `/battles/${battleId}`),
  events: (battleId: UUID, after: number) =>
    request<BattleEventsResponse>('GET', `/battles/${battleId}/events`, { query: { after } }),
  action: (battleId: UUID, body: BattleActionRequest) => request<void>('POST', `/battles/${battleId}/actions`, { body }),
  forfeit: (battleId: UUID) => request<void>('POST', `/battles/${battleId}/forfeit`),
};

// ---------- Pokédex (pública, con ETag: el navegador revalida solo) ----------
export interface SpeciesFilter {
  prefix?: string;
  type?: PokemonType | '';
  page?: number;
  size?: number;
}
export interface MoveFilter {
  prefix?: string;
  type?: PokemonType | '';
  category?: MoveClass | '';
}

export const dexApi = {
  species: (f: SpeciesFilter) =>
    request<PageResponse<SpeciesSummary>>('GET', '/dex/species', {
      auth: false,
      query: { prefix: f.prefix?.trim(), type: f.type, page: f.page ?? 0, size: f.size ?? 100 },
    }),
  speciesById: (speciesId: string) =>
    request<SpeciesResponse>('GET', `/dex/species/${encodeURIComponent(speciesId)}`, { auth: false }),
  speciesMoves: (speciesId: string, f: MoveFilter) =>
    request<MoveResponse[]>('GET', `/dex/species/${encodeURIComponent(speciesId)}/moves`, {
      auth: false,
      query: { prefix: f.prefix?.trim(), type: f.type, category: f.category },
    }),
  moves: (f: MoveFilter & { page?: number; size?: number }) =>
    request<PageResponse<MoveResponse>>('GET', '/dex/moves', {
      auth: false,
      query: { prefix: f.prefix?.trim(), type: f.type, category: f.category, page: f.page ?? 0, size: f.size ?? 100 },
    }),
  move: (moveId: string) => request<MoveResponse>('GET', `/dex/moves/${encodeURIComponent(moveId)}`, { auth: false }),
  types: () => request<PokemonType[]>('GET', '/dex/types', { auth: false }),
  categories: () => request<MoveClass[]>('GET', '/dex/move-categories', { auth: false }),

  // Todas las especies (el dex fijo cabe en 1 página de 100, pero se recorren páginas por si crece)
  allSpecies: async (): Promise<SpeciesSummary[]> => {
    const all: SpeciesSummary[] = [];
    let page = 0;
    for (;;) {
      const res = await dexApi.species({ page, size: 100 });
      all.push(...res.content);
      page++;
      if (page >= res.totalPages) break;
    }
    return all;
  },
};
