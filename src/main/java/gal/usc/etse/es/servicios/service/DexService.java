package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.exceptions.MoveNotFoundException;
import gal.usc.etse.es.servicios.exceptions.PokemonNotFoundException;
import gal.usc.etse.es.servicios.model.dto.PageResponse;
import gal.usc.etse.es.servicios.model.dto.SpeciesSummary;
import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.dto.MoveResponse;
import gal.usc.etse.es.servicios.model.dto.SpeciesResponse;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.repository.MoveRepository;
import gal.usc.etse.es.servicios.repository.SpeciesRepository;
import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Format;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

// Clase de servicio de pokedex
@Service
@Transactional(readOnly = true)
public class DexService {

    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    private final SpeciesRepository speciesRepository;
    private final MoveRepository moveRepository;

    private final String baseSpriteUrl;
    private final String baseCryUrl;

    @Autowired
    public DexService(SpeciesRepository pokemonRepository, MoveRepository moveRepository,
                      @Value("${duelmon.app.base-url}") String baseUrl, @Value("${duelmon.sprites.base-url}") String spriteUrl, @Value("${duelmon.cries.base-url}") String cryUrl) {
        this.speciesRepository = pokemonRepository;
        this.moveRepository = moveRepository;
        this.baseSpriteUrl = baseUrl + spriteUrl;
        this.baseCryUrl = baseUrl + cryUrl;
    }


    // --POKEMON--

    // Para búsquedas de pokemon por filtros -> devuelve resumen de cada
    public List<SpeciesSummary> searchSpecies(@Nullable String query, @Nullable PokemonType type) {

        String prefix = FormatUtils.toSlug(query);

        return speciesRepository.search(prefix, type).stream()
                .map(s -> SpeciesSummary.from(s, baseSpriteUrl))
                .toList();
    }

    // Método para obtener un pokemon concreto -> distingue si se pasó número o slug
    private Species dispatchPokemon(String pokemonIdentifier) {

        String clean = pokemonIdentifier.trim();

        // Si son dígitos, lo convierte a entero
        if (DIGITS.matcher(clean).matches()) {
            int number;
            try {
                number = Integer.parseInt(clean);
            } catch (NumberFormatException e) {
                throw new InvalidInputException("El número del Pokémon no es válido: " + clean);
            }
            return speciesRepository.findWithLearnsetByNumber(number)
                    .orElseThrow(() -> new PokemonNotFoundException("Pokémon no encontrado con número: " + number));
        }

        // Si no eran dígitos, lo pasa a slug
        String id = FormatUtils.toSlug(clean);

        // toSlug puede devolver "" tras quitar caracteres, entonces hay que comprobar si se ha vaciado
        // Evitamos hacer búsqueda con un id vacío, porque le devolvería al usuario Movimiento no encontrado con ID: "", UNA MIERDA VAMOS
        if (id.isEmpty()) {
            throw new InvalidInputException("El identificador del Pokémon no es válido: '" + pokemonIdentifier + "'");
        }
        return speciesRepository.findWithLearnsetById(id)
                .orElseThrow(() -> new PokemonNotFoundException("Pokémon no encontrado con ID: " + id));
    }

    // Método para obtener un pokemon concreto -> puede hacerlo por id o por numero
    public SpeciesResponse getPokemon(String pokemonIdentifier) {
        return SpeciesResponse.from(dispatchPokemon(pokemonIdentifier), baseSpriteUrl, baseCryUrl);
    }


    // --MOVIMIENTOS--

    // Movimiento por id -> se pasa nombre y se convierte a formato slug para el id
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

    public List<MoveResponse> searchPokemonMoves(String pokemonIdentifier, @Nullable String prefix, @Nullable PokemonType type, @Nullable MoveClass category) {

        // Obtenemos el pokemon
        Species pokemon = dispatchPokemon(pokemonIdentifier);
        String idPrefix = FormatUtils.toSlug(prefix);

        return pokemon.getLearnset().stream()
                .filter(m -> idPrefix.isEmpty() || m.getId().startsWith(idPrefix))
                .filter(m -> type == null || m.getType() == type)
                .filter(m -> category == null || m.getCategory() == category)
                .sorted(Comparator.comparing(Move::getId))  // Ordenamos por id
                .map(MoveResponse::from)
                .toList();
    }

    // Para búsquedas de movimientos de un pokemon
    public List<MoveResponse> searchMoves(@Nullable String prefix, @Nullable PokemonType type, @Nullable MoveClass category) {
        String idPrefix = FormatUtils.toSlug(prefix);

        return moveRepository.search(idPrefix, type, category).stream()
                .map(MoveResponse::from)
                .toList();
    }
}