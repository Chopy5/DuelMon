// Tipos del contrato de la API de DuelMon (/api/v1), escritos a partir de los DTO del backend.
// Los enums viajan como slug en minúsculas y kebab-case (SUPER_EFFECTIVE -> "super-effective").

export type UUID = string;
export type Instant = string; // ISO-8601 UTC

// ---------- Enums ----------
export type PokemonType =
  | 'normal' | 'fire' | 'water' | 'grass' | 'electric' | 'ice' | 'fighting' | 'poison'
  | 'ground' | 'flying' | 'psychic' | 'bug' | 'rock' | 'ghost' | 'dragon';
export type MoveClass = 'physical' | 'special' | 'status';
export type Target = 'self' | 'foe' | 'ally-side' | 'foe-side';
export type StatType = 'hp' | 'atk' | 'def' | 'spa' | 'spd' | 'spe';
export type PrimaryStatusType = 'burn' | 'freeze' | 'paralysis' | 'poison' | 'sleep' | 'toxic';
export type VolatileStatusType = 'confusion' | 'leech-seed';
export type SideConditionType = 'light-screen' | 'reflect';
export type BattleMode = 'random' | 'user-teams';
export type InviteStatus = 'pending' | 'accepted' | 'declined' | 'cancelled' | 'expired';
export type InboxDirection = 'IN' | 'OUT';
export type BattlePhase = 'waiting-actions' | 'waiting-switch' | 'finished';
export type PlayerSlot = 'p1' | 'p2';

// ---------- Auth ----------
export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
}
export interface RegisterRequest {
  username: string;
  mail: string;
  password: string;
}
export interface LoginRequest {
  identifier: string;
  password: string;
}

// ---------- Entrenadores ----------
export interface AvatarResponse {
  id: string;
  url: string;
}
export interface TrainerStatResponse {
  mode: BattleMode;
  wins: number;
  losses: number;
  elo: number;
}
export interface MyTrainerResponse {
  id: UUID;
  username: string;
  mail: string;
  coins: number;
  registeredAt: Instant;
  stats: TrainerStatResponse[];
  avatar: AvatarResponse;
}
export interface PublicTrainerResponse {
  id: UUID;
  username: string;
  registeredAt: Instant;
  stats: TrainerStatResponse[];
  avatar: AvatarResponse;
}
export interface TrainerSummary {
  id: UUID;
  username: string;
  avatar: AvatarResponse;
}
// PATCH /me: todo opcional; null/ausente = no tocar
export interface UpdateTrainerRequest {
  username?: string;
  mail?: string;
  newPassword?: string;
  currentPassword?: string;
  avatar?: string;
}

// ---------- Paginación ----------
export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---------- Amistades ----------
export interface FriendResponse {
  trainer: TrainerSummary;
  since: Instant;
}
export interface FriendRequestResponse {
  id: UUID;
  sender: TrainerSummary;
  receiver: TrainerSummary;
  createdAt: Instant;
  expiresAt: Instant;
}

// ---------- Invitaciones de combate ----------
export interface TrainerRef {
  id: UUID;
  username: string;
}
export interface BattleInviteResponse {
  id: UUID;
  sender: TrainerRef;
  receiver: TrainerRef;
  status: InviteStatus;
  createdAt: Instant;
  expiresAt: Instant;
  battleId: UUID | null;
}

// ---------- Dex ----------
export interface PokemonStats {
  hp: number;
  atk: number;
  def: number;
  spa: number;
  spd: number;
  spe: number;
}
export interface Sprite {
  front: string[]; // 2 fotogramas
  back: string[]; // 2 fotogramas
  icon: string;
}
export interface Cry {
  base: string;
}
export interface SpeciesSummary {
  id: string;
  number: number;
  name: string;
  primaryType: PokemonType;
  secondaryType: PokemonType | null;
  stats: PokemonStats;
  baseStatTotal: number;
  sprites: Sprite;
}
export interface SpeciesResponse {
  id: string;
  number: number;
  name: string;
  primaryType: PokemonType;
  secondaryType: PokemonType | null;
  stats: PokemonStats;
  moves: string[];
  sprites: Sprite;
  cries: Cry;
}

export type MoveEffect =
  | { type: 'stat-change'; stat: StatType; stages: number; chance: number; target: Target }
  | { type: 'primary-status'; status: PrimaryStatusType; chance: number; immuneTypes: PokemonType[] | null }
  | { type: 'volatile-status'; status: VolatileStatusType; chance: number; immuneTypes: PokemonType[] | null }
  | { type: 'flinch'; chance: number }
  | { type: 'multi-hit'; minHits: number; maxHits: number }
  | { type: 'recoil'; fraction: number }
  | { type: 'drain'; fraction: number }
  | { type: 'heal'; fraction: number }
  | { type: 'fixed-damage'; value: string; immuneTypes: PokemonType[] | null }
  | { type: 'side-condition'; condition: SideConditionType; duration: number }
  | { type: 'ohko'; immuneTypes: PokemonType[] | null }
  | { type: 'high-crit' }
  | { type: 'charge' }
  | { type: 'recharge' }
  | { type: 'self-faint' };

export interface MoveResponse {
  id: string;
  name: string;
  type: PokemonType;
  category: MoveClass;
  power: number | null;
  accuracy: number | null;
  pp: number;
  priority: number;
  target: Target;
  effects: MoveEffect[];
}

// ---------- Equipos ----------
export interface TeamMoveResponse {
  id: string;
  name: string;
  type: PokemonType;
  category: MoveClass;
  power: number | null;
  accuracy: number | null;
  pp: number;
  priority: number;
}
export interface TeamPokemonResponse {
  speciesId: string;
  number: number;
  name: string;
  primaryType: PokemonType;
  secondaryType: PokemonType | null;
  baseStats: PokemonStats;
  finalStats: PokemonStats;
  sprites: Sprite;
  cries: Cry;
  moves: TeamMoveResponse[];
}
export interface TeamResponse {
  id: UUID;
  ownerId: UUID;
  name: string;
  createdAt: Instant;
  updatedAt: Instant;
  pokemon: TeamPokemonResponse[];
}
export interface TeamRequest {
  name: string;
  pokemon: { speciesId: string; moves: string[] }[];
}

// ---------- Combate ----------
export interface StatStage {
  stat: StatType;
  stages: number;
}
export interface MoveView {
  id: string;
  name: string;
  type: PokemonType;
  category: MoveClass;
  power: number | null;
  pp: number;
  maxPp: number;
}
export interface OwnPokemon {
  speciesId: string;
  name: string;
  types: PokemonType[];
  hp: number;
  maxHp: number;
  status: PrimaryStatusType | null;
  stages: StatStage[];
  volatileStatuses: VolatileStatusType[];
  active: boolean;
  fainted: boolean;
  moves: MoveView[];
}
export interface OpponentPokemon {
  speciesId: string;
  name: string;
  types: PokemonType[];
  hpPercent: number;
  status: PrimaryStatusType | null;
  stages: StatStage[];
  volatileStatuses: VolatileStatusType[];
}
export interface BattleView {
  battleId: UUID;
  phase: BattlePhase;
  turn: number;
  lastSeq: number;
  you: PlayerSlot;
  actionRequired: boolean;
  waitingForOpponent: boolean;
  winner: PlayerSlot | null;
  own: { team: OwnPokemon[]; activeIndex: number; conditions: SideConditionType[] };
  opponent: { active: OpponentPokemon; remaining: number; teamSize: number; conditions: SideConditionType[] };
}

export type DamageCause = 'move' | 'recoil' | 'confusion' | 'burn' | 'poison' | 'toxic' | 'leech-seed';
export type HealCause = 'move' | 'drain' | 'leech-seed';
export type EffectivenessLevel = 'super-effective' | 'not-very-effective' | 'no-effect';
export type CannotMoveReason = 'sleep' | 'freeze' | 'paralysis' | 'flinch' | 'recharge';
export type EndReason = 'all-fainted' | 'forfeit' | 'timeout';

export type BattleEvent =
  | { type: 'battle-started'; player1: UUID; player2: UUID }
  | { type: 'turn-started'; turn: number }
  | { type: 'battle-ended'; winner: PlayerSlot | null; reason: EndReason }
  | { type: 'switched-in'; side: PlayerSlot; speciesId: string; name: string; hpPercent: number }
  | { type: 'fainted'; side: PlayerSlot }
  | { type: 'switch-required'; side: PlayerSlot }
  | { type: 'move-used'; side: PlayerSlot; moveId: string; moveName: string }
  | { type: 'move-missed'; side: PlayerSlot }
  | { type: 'move-failed'; side: PlayerSlot }
  | { type: 'cannot-move'; side: PlayerSlot; reason: CannotMoveReason }
  | { type: 'charging'; side: PlayerSlot; moveId: string }
  | { type: 'multi-hit-count'; hits: number }
  | { type: 'critical-hit'; target: PlayerSlot }
  | { type: 'move-effectiveness'; target: PlayerSlot; level: EffectivenessLevel }
  | { type: 'damaged'; side: PlayerSlot; hpPercent: number; cause: DamageCause }
  | { type: 'healed'; side: PlayerSlot; hpPercent: number; cause: HealCause }
  | { type: 'stat-changed'; side: PlayerSlot; stat: StatType; stages: number }
  | { type: 'status-inflicted'; side: PlayerSlot; status: PrimaryStatusType }
  | { type: 'status-cured'; side: PlayerSlot; status: PrimaryStatusType }
  | { type: 'volatile-started'; side: PlayerSlot; status: VolatileStatusType }
  | { type: 'volatile-ended'; side: PlayerSlot; status: VolatileStatusType }
  | { type: 'side-condition-started'; side: PlayerSlot; condition: SideConditionType }
  | { type: 'side-condition-ended'; side: PlayerSlot; condition: SideConditionType };

export interface BattleEventEntry {
  seq: number;
  turn: number;
  event: BattleEvent;
}
export interface BattleEventsResponse {
  lastSeq: number;
  phase: BattlePhase;
  turn: number;
  actionRequired: boolean;
  winner: PlayerSlot | null;
  events: BattleEventEntry[];
}
export interface BattleActionRequest {
  type: 'move' | 'switch';
  index: number;
  turn: number;
}

// ---------- Errores (RFC 9457) ----------
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  timestamp?: string;
  invalidFields?: Record<string, string[]>;
  invalidParams?: Record<string, string[]>;
  errors?: string[];
}
