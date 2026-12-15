import { useQuery } from '@tanstack/react-query';
import { dexApi } from '../api/endpoints';
import type { SpeciesSummary } from '../api/types';

// Índice de todas las especies (id -> resumen con sprites). El dex es fijo y pequeño: se pide una vez.
export function useSpeciesIndex() {
  return useQuery({
    queryKey: ['dex', 'species', 'all'],
    queryFn: dexApi.allSpecies,
    staleTime: Infinity,
    select: (list: SpeciesSummary[]) => new Map(list.map((s) => [s.id, s])),
  });
}

export function useDexTypes() {
  return useQuery({ queryKey: ['dex', 'types'], queryFn: dexApi.types, staleTime: Infinity });
}

export function useDexCategories() {
  return useQuery({ queryKey: ['dex', 'categories'], queryFn: dexApi.categories, staleTime: Infinity });
}

// Detalle de una especie (incluye la URL del grito)
export function useSpecies(id: string | null | undefined) {
  return useQuery({
    queryKey: ['dex', 'species', id],
    queryFn: () => dexApi.speciesById(id as string),
    enabled: !!id,
    staleTime: Infinity,
  });
}
