import { useSyncExternalStore } from 'react';
import { getVolume, isMusicOn, isMuted, setMusicOn, setMuted, setVolume, subscribeSound } from '../lib/sound';
import { unlockAudio } from './audio';

export type Speed = 'normal' | 'fast' | 'instant';

export default function SoundSettings({ speed, onSpeed }: { speed: Speed; onSpeed: (s: Speed) => void }) {
  const volume = useSyncExternalStore(subscribeSound, getVolume);
  const muted = useSyncExternalStore(subscribeSound, isMuted);
  const music = useSyncExternalStore(subscribeSound, isMusicOn);

  return (
    <div className="sound-settings">
      <button
        type="button"
        className={`button button-sm${muted ? '' : ' button-on'}`}
        aria-pressed={!muted}
        onClick={() => {
          unlockAudio();
          setMuted(!muted);
        }}
        title="Silenciar todo"
      >
        {muted ? 'Sonido: no' : 'Sonido: sí'}
      </button>
      <button
        type="button"
        className={`button button-sm${music ? ' button-on' : ''}`}
        aria-pressed={music}
        disabled={muted}
        onClick={() => {
          unlockAudio();
          setMusicOn(!music);
        }}
      >
        {music ? 'Música: sí' : 'Música: no'}
      </button>
      <label className="volume">
        <span className="sr-only">Volumen</span>
        <input
          type="range"
          min={0}
          max={1}
          step={0.05}
          value={volume}
          disabled={muted}
          onChange={(e) => setVolume(Number(e.target.value))}
          aria-label="Volumen"
        />
      </label>
      <label className="speed">
        <span>Animaciones</span>
        <select value={speed} onChange={(e) => onSpeed(e.target.value as Speed)}>
          <option value="normal">Normales</option>
          <option value="fast">Rápidas</option>
          <option value="instant">Sin animación</option>
        </select>
      </label>
    </div>
  );
}
