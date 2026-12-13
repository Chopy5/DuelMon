package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.exceptions.PokemonNotFoundException;
import gal.usc.etse.es.servicios.model.dto.PageResponse;
import gal.usc.etse.es.servicios.model.dto.SpeciesResponse;
import gal.usc.etse.es.servicios.model.dto.SpeciesSummary;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.repository.SpeciesRepository;
import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

// Clase de servicio de pokedex
@Service
@Transactional(readOnly = true)
public class SpeciesService {

    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    private final SpeciesRepository speciesRepository;
    private final String baseSpriteUrl;
    private final String baseCryUrl;

    public SpeciesService(SpeciesRepository speciesRepository,
                          @Value("${duelmon.app.base-url}") String baseUrl,
                          @Value("${duelmon.sprites.base-url}") String spriteUrl,
                          @Value("${duelmon.cries.base-url}") String cryUrl) {
        this.speciesRepository = speciesRepository;
        this.baseSpriteUrl = baseUrl + spriteUrl;
        this.baseCryUrl = baseUrl + cryUrl;
    }

    // Para búsquedas de pokemon por filtros -> devuelve resumen de cada
    // No cacheamos poruqe con los filtros es raro que se repitan consultas
    public PageResponse<SpeciesSummary> searchSpecies(@Nullable String query, @Nullable PokemonType type, Pageable pageable) {

        String prefix = FormatUtils.toSlug(query);


        return PageResponse.of(speciesRepository.search(prefix, type, pageable),
                s -> SpeciesSummary.from(s, baseSpriteUrl));
    }

    // Método para obtener un pokemon concreto -> distingue si se pasó número o slug
    Species dispatchPokemon(String pokemonIdentifier) {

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
    @Cacheable(cacheNames = "species")
    public SpeciesResponse getPokemon(String pokemonIdentifier) {
        return SpeciesResponse.from(dispatchPokemon(pokemonIdentifier), baseSpriteUrl, baseCryUrl);
    }
}
