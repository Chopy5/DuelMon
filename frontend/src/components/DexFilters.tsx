import type { MoveClass, PokemonType } from '../api/types';
import { CATEGORY_NAMES, TYPE_NAMES } from '../lib/format';
import { useDexCategories, useDexTypes } from '../lib/species';

// Barra de búsqueda + selector de tipo (+ categoría). Los valores vienen de /dex/types y /dex/move-categories.
export default function DexFilters({
  prefix,
  type,
  category,
  onPrefix,
  onType,
  onCategory,
  placeholder,
  autoFocus = false,
}: {
  prefix: string;
  type: PokemonType | '';
  category?: MoveClass | '';
  onPrefix: (v: string) => void;
  onType: (v: PokemonType | '') => void;
  onCategory?: (v: MoveClass | '') => void;
  placeholder: string;
  autoFocus?: boolean;
}) {
  const types = useDexTypes();
  const categories = useDexCategories();

  return (
    <div className="dex-filters" role="search">
      <input
        type="search"
        className="dex-search"
        placeholder={placeholder}
        value={prefix}
        maxLength={50}
        autoFocus={autoFocus}
        aria-label="Buscar por nombre"
        onChange={(e) => onPrefix(e.target.value)}
      />
      <select value={type} onChange={(e) => onType(e.target.value as PokemonType | '')} aria-label="Filtrar por tipo">
        <option value="">Todos los tipos</option>
        {(types.data ?? []).map((t) => (
          <option key={t} value={t}>
            {TYPE_NAMES[t] ?? t}
          </option>
        ))}
      </select>
      {onCategory ? (
        <select
          value={category ?? ''}
          onChange={(e) => onCategory(e.target.value as MoveClass | '')}
          aria-label="Filtrar por categoría"
        >
          <option value="">Todas las categorías</option>
          {(categories.data ?? []).map((c) => (
            <option key={c} value={c}>
              {CATEGORY_NAMES[c] ?? c}
            </option>
          ))}
        </select>
      ) : null}
    </div>
  );
}
