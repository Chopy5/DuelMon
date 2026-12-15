import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../api/client';
import { battlesApi, dexApi, trainersApi } from '../api/endpoints';
import type { BattleEventEntry, BattleView, MoveResponse, PlayerSlot } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toasts';
import { ErrorBox, Loading, Modal } from '../components/ui';
import { TYPE_COLORS, errorMessage, isStatus } from '../lib/format';
import { playCry } from '../lib/sound';
import { useSpeciesIndex } from '../lib/species';
import { jingle, sfx, unlockAudio } from './audio';
import BattleControls from './BattleControls';
import BattleField, { backgroundFor, type AnimName, type Fx } from './BattleField';
import BattleLog from './BattleLog';
import SidePanel, { type PanelCell } from './SidePanel';
import SoundSettings, { type Speed } from './SoundSettings';
import { useEloChange } from './useEloChange';
import { applyEvent, describe, emptyScene, other, syncWithView, type LogLine, type Scene } from './scene';

const POLL_MS = 1000; // eventos del combate: cada segundo (las rutas de combate no tienen límite de peticiones)
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const SPEED_FACTOR: Record<Speed, number> = { normal: 1, fast: 0.5, instant: 0 };
const STATUS_COLORS: Record<string, string> = {
  burn: '#F08030',
  freeze: '#98D8D8',
  paralysis: '#F8D030',
  poison: '#A040A0',
  toxic: '#7a1f7a',
  sleep: '#a0a0b8',
};

const sleep = (ms: number) => new Promise<void>((r) => window.setTimeout(r, ms));

export default function BattlePage() {
  const { battleId = '' } = useParams();
  if (!UUID_RE.test(battleId)) return <Gone />;
  return <Battle key={battleId} battleId={battleId} />;
}

function Gone() {
  return (
    <div className="page page-narrow">
      <section className="panel">
        <h1 className="panel-title">Combate no disponible</h1>
        <p>Este combate no existe, no participas en él o terminó hace más de 10 minutos.</p>
        <Link to="/" className="button">
          Volver al inicio
        </Link>
      </section>
    </div>
  );
}

function Battle({ battleId }: { battleId: string }) {
  const { me } = useAuth();
  const toast = useToast();
  const queryClient = useQueryClient();
  const speciesIndex = useSpeciesIndex();

  const view = useQuery({
    queryKey: ['battle', battleId],
    queryFn: () => battlesApi.get(battleId),
    retry: false,
    staleTime: 0,
  });

  // ---------- Estado del motor de reproducción ----------
  const [processed, setProcessed] = useState<BattleEventEntry[]>([]);
  const [ready, setReady] = useState(false);
  const [animating, setAnimating] = useState(false);
  const [anims, setAnims] = useState<Record<PlayerSlot, { name: AnimName; n: number }>>({
    p1: { name: '', n: 0 },
    p2: { name: '', n: 0 },
  });
  const [fx, setFx] = useState<Fx[]>([]);
  const [gone, setGone] = useState(false);
  const [speed, setSpeed] = useState<Speed>(() => {
    try {
      const saved = localStorage.getItem('duelmon.speed');
      return saved === 'fast' || saved === 'instant' ? saved : 'normal';
    } catch {
      return 'normal';
    }
  });
  const [confirmForfeit, setConfirmForfeit] = useState(false);
  const [sending, setSending] = useState(false);
  const [choice, setChoice] = useState<string | null>(null);
  // Presentación inicial: los entrenadores en el campo y las barras de Poké Balls antes de sacar a sus Pokémon
  const [intro, setIntro] = useState<'show' | 'leave' | null>(null);
  const [players, setPlayers] = useState<{ player1: string; player2: string } | null>(null);

  const queueRef = useRef<BattleEventEntry[]>([]);
  const runningRef = useRef(false);
  const fetchedSeqRef = useRef(0);
  const mountedRef = useRef(true);
  const fxIdRef = useRef(1);
  const speedRef = useRef(speed);
  const sceneRef = useRef<Scene>(emptyScene());
  const effectivenessRef = useRef<'super-effective' | 'not-very-effective' | null>(null);
  const fieldRef = useRef<HTMLDivElement>(null);
  const pollingRef = useRef(false);
  const backoffUntilRef = useRef(0);
  const skipRef = useRef(false); // «Saltar animación»: el resto de la tanda va sin esperas

  useEffect(() => {
    speedRef.current = speed;
    try {
      localStorage.setItem('duelmon.speed', speed);
    } catch {
      // sin almacenamiento
    }
  }, [speed]);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const you: PlayerSlot = view.data?.you ?? 'p1';

  // Nombres: el rival sale del evento battle-started (UUID de cada jugador)
  const opponentId = players ? (you === 'p1' ? players.player2 : players.player1) : null;
  const opponent = useQuery({
    queryKey: ['trainer', opponentId],
    queryFn: () => trainersApi.get(opponentId!),
    enabled: !!opponentId,
    retry: false,
  });
  const youName = me?.username ?? 'Tú';
  const opponentName = opponent.data?.username ?? (opponent.isError ? 'Usuario eliminado' : 'Rival');
  const names = useMemo(() => ({ you, yourName: youName, opponentName }), [you, youName, opponentName]);

  // Escena y registro: se recalculan reproduciendo los eventos ya mostrados
  const { replayScene, log } = useMemo(() => {
    let scene = emptyScene();
    const lines: LogLine[] = [];
    for (const entry of processed) {
      const line = describe(scene, entry.event, names);
      if (line) lines.push({ id: String(entry.seq), ...line });
      scene = applyEvent(scene, entry.event);
    }
    return { replayScene: scene, log: lines };
  }, [processed, names]);
  sceneRef.current = replayScene;

  // Pokémon del rival que ya han salido (como en los simuladores: solo se conoce lo que se ha visto)
  const opponentSeen = useMemo(() => {
    const opp = other(you);
    const seen: { speciesId: string; name: string; fainted: boolean }[] = [];
    let active: string | null = null;
    for (const { event: e } of processed) {
      if (e.type === 'switched-in' && e.side === opp) {
        active = e.speciesId;
        if (!seen.some((m) => m.speciesId === e.speciesId)) seen.push({ speciesId: e.speciesId, name: e.name, fainted: false });
      } else if (e.type === 'fainted' && e.side === opp && active) {
        const m = seen.find((x) => x.speciesId === active);
        if (m) m.fainted = true;
      }
    }
    return seen;
  }, [processed, you]);

  const lastProcessedSeq = processed.length ? processed[processed.length - 1].seq : 0;
  const synced = !!view.data && !animating && view.data.lastSeq === lastProcessedSeq;
  const scene = synced && view.data ? syncWithView(replayScene, view.data) : replayScene;

  // ---------- Efectos visuales ----------
  const addFx = useCallback((f: Omit<Fx, 'id'>, ttl: number) => {
    const id = fxIdRef.current++;
    setFx((list) => [...list, { ...f, id }]);
    window.setTimeout(() => mountedRef.current && setFx((list) => list.filter((x) => x.id !== id)), ttl);
  }, []);

  const animate = useCallback((side: PlayerSlot, name: AnimName) => {
    setAnims((a) => ({ ...a, [side]: { name, n: a[side].n + 1 } }));
  }, []);

  const shake = useCallback(() => {
    fieldRef.current?.animate(
      [
        { transform: 'translate(0,0)' },
        { transform: 'translate(-6px,2px)' },
        { transform: 'translate(5px,-2px)' },
        { transform: 'translate(-3px,1px)' },
        { transform: 'translate(0,0)' },
      ],
      { duration: 320 },
    );
  }, []);

  const cryOf = useCallback(
    async (speciesId: string) => {
      try {
        const s = await queryClient.fetchQuery({
          queryKey: ['dex', 'species', speciesId],
          queryFn: () => dexApi.speciesById(speciesId),
          staleTime: Infinity,
        });
        return s.cries.base;
      } catch {
        return undefined;
      }
    },
    [queryClient],
  );

  const moveInfo = useCallback(
    async (moveId: string): Promise<MoveResponse | null> => {
      try {
        return await queryClient.fetchQuery({
          queryKey: ['dex', 'move', moveId],
          queryFn: () => dexApi.move(moveId),
          staleTime: Infinity,
        });
      } catch {
        return null;
      }
    },
    [queryClient],
  );

  // Pone en escena un evento y devuelve cuánto hay que esperar antes del siguiente (ms a velocidad normal)
  const stage = useCallback(
    async (entry: BattleEventEntry): Promise<number> => {
      const e = entry.event;
      const before = sceneRef.current;
      const quiet = speedRef.current === 'instant' || skipRef.current;
      // Cambio con el Pokémon anterior aún en pie: primero vuelve a su Poké Ball
      if (!quiet && e.type === 'switched-in' && before[e.side].speciesId && !before[e.side].fainted) {
        animate(e.side, 'withdraw');
        sfx('ball');
        await sleep(480 * SPEED_FACTOR[speedRef.current]);
      }
      setProcessed((p) => [...p, entry]);
      if (quiet) {
        if (e.type === 'battle-ended') {
          jingle(e.winner === you);
        }
        return 0;
      }

      switch (e.type) {
        case 'battle-started':
          return 400;
        case 'turn-started':
          return 300;
        case 'switched-in': {
          animate(e.side, 'enter');
          sfx('ball');
          addFx({ kind: 'flash', color: '#ffffff' }, 300);
          const cry = await cryOf(e.speciesId);
          window.setTimeout(() => playCry(cry), 280);
          return 1100;
        }
        case 'move-used': {
          const move = await moveInfo(e.moveId);
          const color = move ? TYPE_COLORS[move.type] : '#bbbbbb';
          effectivenessRef.current = null;
          addFx({ kind: 'banner', text: e.moveName, color }, 1100);
          animate(e.side, 'attack');
          const selfMove = move?.category === 'status' && (move.target === 'self' || move.target === 'ally-side');
          window.setTimeout(() => {
            if (!mountedRef.current) return;
            if (selfMove) addFx({ kind: 'aura', side: e.side, color }, 800);
            else addFx({ kind: 'projectile', from: e.side, color }, 600);
          }, 220);
          return 950;
        }
        case 'move-effectiveness':
          if (e.level === 'no-effect') {
            addFx({ kind: 'float', side: e.target, text: 'Sin efecto', tone: 'neutral' }, 1100);
            return 700;
          }
          effectivenessRef.current = e.level;
          return 150;
        case 'critical-hit':
          sfx('crit');
          addFx({ kind: 'flash', color: '#fff6c0' }, 250);
          addFx({ kind: 'float', side: e.target, text: '¡Crítico!', tone: 'bad' }, 1000);
          return 450;
        case 'damaged': {
          const lost = Math.max(0, before[e.side].hp - e.hpPercent);
          if (e.cause === 'move') {
            animate(e.side, 'hit');
            const eff = effectivenessRef.current;
            sfx(eff === 'super-effective' ? 'hit-super' : eff === 'not-very-effective' ? 'hit-weak' : 'hit');
            if (eff === 'super-effective') shake();
          } else {
            animate(e.side, 'hurt');
            sfx('hit-weak');
            const color =
              e.cause === 'burn' ? STATUS_COLORS.burn : e.cause === 'poison' || e.cause === 'toxic' ? STATUS_COLORS.poison : e.cause === 'leech-seed' ? TYPE_COLORS.grass : '#ffffff';
            addFx({ kind: 'aura', side: e.side, color }, 700);
          }
          addFx({ kind: 'float', side: e.side, text: `−${lost} %`, tone: 'bad' }, 1100);
          return 850;
        }
        case 'healed': {
          const gained = Math.max(0, e.hpPercent - before[e.side].hp);
          sfx('heal');
          addFx({ kind: 'aura', side: e.side, color: '#7CFC9A' }, 800);
          addFx({ kind: 'float', side: e.side, text: `+${gained} %`, tone: 'good' }, 1100);
          return 800;
        }
        case 'fainted': {
          animate(e.side, 'faint');
          const id = before[e.side].speciesId;
          const cry = id ? await cryOf(id) : undefined;
          playCry(cry, 0.8);
          window.setTimeout(() => sfx('faint'), 250);
          return 1300;
        }
        case 'stat-changed':
          if (e.stages !== 0) {
            sfx(e.stages > 0 ? 'stat-up' : 'stat-down');
            addFx({ kind: 'arrows', side: e.side, up: e.stages > 0 }, 900);
          }
          return 800;
        case 'status-inflicted':
          sfx('status');
          animate(e.side, 'shiver');
          addFx({ kind: 'aura', side: e.side, color: STATUS_COLORS[e.status] ?? '#ffffff' }, 800);
          return 800;
        case 'status-cured':
          sfx('heal');
          return 600;
        case 'volatile-started':
          sfx('status');
          addFx({ kind: 'aura', side: e.side, color: e.status === 'confusion' ? '#F85888' : TYPE_COLORS.grass }, 800);
          return 750;
        case 'volatile-ended':
          return 500;
        case 'side-condition-started':
          sfx('stat-up');
          addFx({ kind: 'aura', side: e.side, color: e.condition === 'reflect' ? '#F8D030' : '#F85888' }, 900);
          return 800;
        case 'side-condition-ended':
          return 500;
        case 'move-missed':
          sfx('miss');
          addFx({ kind: 'float', side: other(e.side), text: '¡Falló!', tone: 'neutral' }, 1000);
          return 750;
        case 'move-failed':
          return 650;
        case 'cannot-move':
          animate(e.side, 'shiver');
          return 800;
        case 'charging':
          sfx('charge');
          addFx({ kind: 'aura', side: e.side, color: '#ffffff' }, 800);
          return 800;
        case 'multi-hit-count':
          return 500;
        case 'switch-required':
          return 200;
        case 'battle-ended':
          jingle(e.winner === you);
          return 300;
      }
    },
    [addFx, animate, cryOf, moveInfo, shake, you],
  );

  // Reproduce la cola de eventos uno a uno
  const pump = useCallback(async () => {
    if (runningRef.current) return;
    runningRef.current = true;
    setAnimating(true);
    setChoice(null);
    while (queueRef.current.length && mountedRef.current) {
      const entry = queueRef.current.shift()!;
      const wait = await stage(entry);
      const factor = skipRef.current ? 0 : SPEED_FACTOR[speedRef.current];
      if (wait > 0 && factor > 0) await sleep(wait * factor);
    }
    runningRef.current = false;
    skipRef.current = false;
    if (!mountedRef.current) return;
    setAnimating(false);
    // Al terminar la tanda, la vista oficial corrige la vida, los estados y qué acción toca
    queryClient.invalidateQueries({ queryKey: ['battle', battleId] });
  }, [battleId, queryClient, stage]);

  // Pide eventos nuevos (after = último seq recibido)
  const poll = useCallback(async () => {
    if (pollingRef.current || runningRef.current || !mountedRef.current) return;
    if (Date.now() < backoffUntilRef.current) return; // la API pidió esperar (429/503 con Retry-After)
    pollingRef.current = true;
    try {
      const res = await battlesApi.events(battleId, fetchedSeqRef.current);
      const fresh = res.events.filter((e) => e.seq > fetchedSeqRef.current);
      if (fresh.length) {
        fetchedSeqRef.current = Math.max(res.lastSeq, fresh[fresh.length - 1].seq);
        queueRef.current.push(...fresh);
        void pump();
      } else {
        const v = queryClient.getQueryData<BattleView>(['battle', battleId]);
        if (v && (v.actionRequired !== res.actionRequired || v.phase !== res.phase || v.turn !== res.turn)) {
          queryClient.invalidateQueries({ queryKey: ['battle', battleId] });
        }
      }
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setGone(true);
      else if (e instanceof ApiError && (e.status === 429 || e.status === 503)) {
        backoffUntilRef.current = Date.now() + (e.retryAfter ?? 5) * 1000;
      }
    } finally {
      pollingRef.current = false;
    }
  }, [battleId, pump, queryClient]);

  // Carga inicial: el historial se muestra de golpe; si el combate acaba de empezar, se anima la salida
  useEffect(() => {
    if (!view.data || ready) return;
    let cancelled = false;
    (async () => {
      try {
        const res = await battlesApi.events(battleId, 0);
        if (cancelled) return;
        fetchedSeqRef.current = res.lastSeq;
        const start = res.events.find((e) => e.event.type === 'battle-started')?.event;
        if (start && start.type === 'battle-started') setPlayers({ player1: start.player1, player2: start.player2 });
        const justStarted = res.events.every((e) =>
          ['battle-started', 'switched-in', 'turn-started'].includes(e.event.type),
        );
        if (justStarted && res.phase !== 'finished') {
          queueRef.current.push(...res.events);
          setReady(true);
          const factor = SPEED_FACTOR[speedRef.current];
          if (factor > 0) {
            runningRef.current = true; // que el sondeo no adelante nada durante la presentación
            setAnimating(true);
            setIntro('show');
            await sleep(2600 * factor);
            if (!mountedRef.current) return;
            setIntro('leave');
            sfx('ball');
            await sleep(450 * factor);
            if (!mountedRef.current) return;
            setIntro(null);
            runningRef.current = false;
          }
          void pump();
        } else {
          setProcessed(res.events);
          setReady(true);
        }
      } catch (e) {
        if (!cancelled) {
          if (e instanceof ApiError && e.status === 404) setGone(true);
          else toast.error(errorMessage(e));
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [view.data, ready, battleId, pump, toast]);

  // Sondeo mientras el combate siga vivo
  const finished = view.data?.phase === 'finished' && synced;
  // Con la pestaña en segundo plano no se sondea; al volver se pide lo pendiente al momento
  useEffect(() => {
    if (!ready || finished || gone) return;
    const id = window.setInterval(() => {
      if (!document.hidden) void poll();
    }, POLL_MS);
    const onVisible = () => {
      if (!document.hidden) void poll();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      window.clearInterval(id);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [ready, finished, gone, poll]);

  // Variación de ELO al terminar (comparando el perfil de antes y de después)
  // El resultado no se muestra: se mantiene el cálculo y la actualización del perfil (ELO de la cabecera y del perfil)
  useEloChange(battleId, ready, finished, finished && view.data?.winner === null);

  // Si la vista va por delante o por detrás de lo reproducido, se pone al día
  useEffect(() => {
    if (!ready || animating || !view.data) return;
    if (view.data.lastSeq > lastProcessedSeq) void poll();
    else if (view.data.lastSeq < lastProcessedSeq && !view.isFetching) {
      queryClient.invalidateQueries({ queryKey: ['battle', battleId] });
    }
  }, [ready, animating, view.data, view.isFetching, lastProcessedSeq, poll, queryClient, battleId]);

  // Al terminar, la pestaña «Combate en curso» de la cabecera debe desaparecer ya
  useEffect(() => {
    if (finished) queryClient.invalidateQueries({ queryKey: ['battle', 'active'] });
  }, [finished, queryClient]);

  // El navegador solo deja sonar audio tras una interacción: se desbloquea con el primer clic
  useEffect(() => {
    if (!ready || view.data?.phase === 'finished') return;
    const unlock = () => unlockAudio();
    window.addEventListener('pointerdown', unlock);
    return () => {
      window.removeEventListener('pointerdown', unlock);
    };
  }, [ready, view.data?.phase]);

  // ---------- Acciones ----------
  const act = async (type: 'move' | 'switch', index: number) => {
    const v = view.data;
    if (!v || sending) return;
    unlockAudio();
    sfx('select');
    setSending(true);
    const active = v.own.team[v.own.activeIndex];
    const target = v.own.team[index];
    const text =
      type === 'move'
        ? `${active?.name} usará ${active?.moves[index]?.name ?? 'Forcejeo'}`
        : v.phase === 'waiting-switch'
          ? `Sacarás a ${target?.name}`
          : `Cambiarás a ${target?.name}`;
    try {
      await battlesApi.action(battleId, { type, index, turn: v.turn });
      setChoice(text);
      // 202: registrada. Se espera a que el rival actúe y llega el resultado por eventos.
      queryClient.setQueryData<BattleView>(['battle', battleId], { ...v, actionRequired: false, waitingForOpponent: true });
      void poll();
    } catch (e) {
      toast.error(errorMessage(e));
      queryClient.invalidateQueries({ queryKey: ['battle', battleId] });
    } finally {
      setSending(false);
    }
  };

  const forfeit = async () => {
    setConfirmForfeit(false);
    try {
      await battlesApi.forfeit(battleId);
      void poll();
    } catch (e) {
      toast.error(isStatus(e, 409) ? 'El combate ya había terminado.' : errorMessage(e));
    }
  };

  // ---------- Render ----------
  if (gone || (view.isError && isStatus(view.error, 404))) return <Gone />;
  if (view.isError) return <ErrorBox error={view.error} onRetry={() => view.refetch()} />;
  if (!view.data || !ready) return <Loading text="Entrando al combate…" />;

  const v = view.data;
  // Tu equipo: todos conocidos, cada uno con su icono
  const ownCells: PanelCell[] = v.own.team.map((p, i) => ({
    kind: 'mon',
    key: `${i}-${p.speciesId}`,
    icon: speciesIndex.data?.get(p.speciesId)?.sprites.icon,
    name: p.name,
    fainted: p.fainted,
    active: i === v.own.activeIndex,
  }));
  // Rival: los vistos con su icono y los que aún no han salido como Poké Ball (no pueden estar debilitados)
  const oppActiveId = scene[other(you)].speciesId;
  const oppCells: PanelCell[] = [
    ...opponentSeen.map(
      (m): PanelCell => ({
        kind: 'mon',
        key: m.speciesId,
        icon: speciesIndex.data?.get(m.speciesId)?.sprites.icon,
        name: m.name,
        fainted: m.fainted,
        active: m.speciesId === oppActiveId && !m.fainted,
      }),
    ),
    ...Array.from({ length: Math.max(0, v.opponent.teamSize - opponentSeen.length) }, (_, i): PanelCell => ({
      kind: 'ball',
      key: `unknown-${i}`,
    })),
  ];
  const lastLine = [...log].reverse().find((l) => l.kind !== 'turn');
  const message = animating && lastLine ? lastLine.text : null;

  return (
    <div className="page battle-page">
      <div className="battle-main">
        <div className="battle-stage">
          <SidePanel name={youName} avatarUrl={me?.avatar.url} cells={ownCells} align="bottom" />
          <div className="battle-stage-field" ref={fieldRef}>
            <BattleField
              scene={scene}
              you={you}
              species={speciesIndex.data}
              anims={anims}
              fx={fx}
              opponentName={opponentName}
              turn={scene.turn}
              message={message}
              background={backgroundFor(battleId)}
              intro={
                intro
                  ? {
                      phase: intro,
                      opponentAvatar: opponent.data?.avatar.url,
                      youCount: v.own.team.length,
                      opponentCount: v.opponent.teamSize,
                    }
                  : null
              }
            />
          </div>
          <SidePanel name={opponentName} avatarUrl={opponent.data?.avatar.url} cells={oppCells} align="top" />
        </div>
        <BattleControls
          view={v}
          synced={synced}
          animating={animating}
          sending={sending}
          youName={youName}
          opponentName={opponentName}
          species={speciesIndex.data}
          onMove={(i) => act('move', i)}
          onSwitch={(i) => act('switch', i)}
          onForfeit={() => setConfirmForfeit(true)}
          choice={choice}
          onSkip={() => {
            skipRef.current = true;
          }}
        />
      </div>
      <aside className="battle-side">
        <SoundSettings speed={speed} onSpeed={setSpeed} />
        <BattleLog lines={log} />
      </aside>

      {confirmForfeit ? (
        <Modal
          title="Rendirse"
          onClose={() => setConfirmForfeit(false)}
          footer={
            <>
              <button type="button" className="button" onClick={() => setConfirmForfeit(false)}>
                Seguir luchando
              </button>
              <button type="button" className="button button-danger" onClick={forfeit}>
                Rendirme
              </button>
            </>
          }
        >
          <p>Si te rindes, {opponentName} gana el combate y cuenta como derrota en tus estadísticas.</p>
        </Modal>
      ) : null}
    </div>
  );
}
