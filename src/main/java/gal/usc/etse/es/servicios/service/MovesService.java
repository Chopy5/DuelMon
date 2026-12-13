package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.exceptions.MoveNotFoundException;
import gal.usc.etse.es.servicios.model.dto.MoveResponse;
import gal.usc.etse.es.servicios.model.dto.PageResponse;
import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.repository.MoveRepository;
import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class MovesService {

    private final MoveRepository moveRepository;
    private final SpeciesService speciesService;

    public MovesService(MoveRepository moveRepository, SpeciesService speciesService) {
        this.moveRepository = moveRepository;
        this.speciesService = speciesService;
    }

    // Movimiento por id -> se pasa nombre y se convierte a formato slug para el id
    @Cacheable(cacheNames = "moves")
    public MoveResponse getMove(String moveId) {
        String id = FormatUtils.toSlug(moveId);

        // toSlug puede devolver "" tras quitar caracteres, entonces hay que comprobar si se ha vaciado
        // Evitamos hacer búsqueda con un id vacío, porque le devolvería al usuario Movimiento no encontrado con ID: "", UNA MIERDA VAMOS
        if (id.isEmpty()) {
            throw new InvalidInputException("El ID del movimiento no es válido: '" + moveId + "'");
        }

        Move entity = moveRepository.findById(id)
                .orElseThrow(() -> new MoveNotFoundException("Movimiento no encontrado con ID: " + id));

        return MoveResponse.from(entity);
    }

    // Para búsquedas de movimientos de un pokemon
    // No paginamos, hay pocos movimientos
    // No cacheamos poruqe con los filtros es raro que se repitan consultas
    public List<MoveResponse> searchPokemonMoves(String pokemonIdentifier, @Nullable String prefix, @Nullable PokemonType type, @Nullable MoveClass category) {

        // Obtenemos el pokemon
        Species pokemon = speciesService.dispatchPokemon(pokemonIdentifier);
        String idPrefix = FormatUtils.toSlug(prefix);

        return pokemon.getLearnset().stream()
                .filter(m -> idPrefix.isEmpty() || m.getId().startsWith(idPrefix))
                .filter(m -> type == null || m.getType() == type)
                .filter(m -> category == null || m.getCategory() == category)
                .sorted(Comparator.comparing(Move::getId))  // Ordenamos por id
                .map(MoveResponse::from)
                .toList();
    }

    /*
    public List<MoveResponse> searchMoves(@Nullable String prefix, @Nullable PokemonType type, @Nullable MoveClass category) {
        String idPrefix = FormatUtils.toSlug(prefix);

        return moveRepository.search(idPrefix, type, category).stream()
                .map(MoveResponse::from)
                .toList();
    }*/

    // Para experimentar, hacemos este con QBE
    // No cacheamos poruqe con los filtros es raro que se repitan consultas
    public PageResponse<MoveResponse> searchMoves(@Nullable String prefix, @Nullable PokemonType type, @Nullable MoveClass category, Pageable pageable) {
        String idPrefix = FormatUtils.toSlug(prefix);

        idPrefix = idPrefix.isEmpty() ? null : idPrefix;


        Move moveFilter = new Move(idPrefix,null, type, category,
                null, null, 0, 0, null, List.of());

        ExampleMatcher matcher = ExampleMatcher.matching()
                .withIgnorePaths("pp", "priority", "effects")
                .withMatcher("id", m -> m.startsWith());

        // Creamos pageable nuevo pero ordenando por id
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("id"));

        return PageResponse.of(moveRepository.findAll(Example.of(moveFilter, matcher), sorted), MoveResponse::from);

    }
}
