package gal.usc.etse.es.servicios.sync;

import gal.usc.etse.es.servicios.model.dto.MoveResponse;
import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.MoveEffect;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.repository.MoveRepository;
import gal.usc.etse.es.servicios.repository.SpeciesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

// Componen para que se gestione por Spring al iniciar
@Service
public class DexSyncService {   // ApplicationRunner es una interfaz que se ejecuta una única vez, en el arranque del servidor

    private static final Logger log = LoggerFactory.getLogger(DexSyncService.class);

    private final ObjectMapper mapper;
    private final Resource speciesResource;
    private final Resource movesResource;
    private final MoveRepository moveRepository;
    private final SpeciesRepository speciesRepository;

    // Constructor que toma de application.properties las localizaciones de los archivos
    // Ademas se le inyectan los repository
    // No hace falta poner @Autowired si es el unico constructor
    public DexSyncService(ObjectMapper mapper,
                          @Value("${duelmon.data.pokemon}") Resource speciesResource,
                          @Value("${duelmon.data.moves}") Resource movesResource,
                          MoveRepository moveRepository, SpeciesRepository speciesRepository) {
        this.mapper = mapper;
        this.speciesResource = speciesResource;
        this.movesResource = movesResource;
        this.moveRepository = moveRepository;
        this.speciesRepository = speciesRepository;
    }

    // Una sola transacción: si algo falla, la BD queda como estaba y la app no arranca
    @Transactional
    public void sync() {
        DexSeed.MovesFile moves = read(movesResource, DexSeed.MovesFile.class);
        DexSeed.SpeciesFile species = read(speciesResource, DexSeed.SpeciesFile.class);

        List<String> errors = validateDexFiles(species, moves);
        if (!errors.isEmpty()) {
            log.error("Pokédex no válida, no se sincroniza ({} errores):", errors.size());
            errors.forEach(error -> log.error(" - {}", error));
            return;
        }

        Map<String, Move> movesById = upsertMoves(moves);
        upsertSpecies(species, movesById);
        log.info("Dex sincronizado: {} especies, {} movimientos",
                species.pokemon().size(), moves.moves().size());
    }


    // Devuelve un mapper para un recurso
    private <T> T read(Resource resource, Class<T> type) {
        try (InputStream in = resource.getInputStream()) {
            return mapper.readValue(in, type);
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("No se pudo leer " + resource.getFilename(), e);
        }
    }

    // Crea los movimientos nuevos y actualiza los que ya existen
    private Map<String, Move> upsertMoves(DexSeed.MovesFile file) {

        // Cargamos los movimientos que ya hay en la BD en un mapa por id
        // Lo usaremos para saber si cada movimiento del archivo ya existe, y para pasárselos luego a los pokemon
        Map<String, Move> movesMap = new HashMap<>();
        for (Move move : moveRepository.findAll()) {
            movesMap.put(move.getId(), move);
        }

        List<Move> movesToSave = new ArrayList<>();

        // Por cada movimiento del archivo -> nos llega el registro del JSON, no entidad
        for (DexSeed.MoveEntry entry : file.moves()) {

            // Los efectos son opcionales: si no vienen, lista vacía
            List<MoveEffect> effects = entry.effects() == null ? List.of() : entry.effects();
            Move existing = movesMap.get(entry.id());

            if (existing != null) {
                // Ya existe -> lo actualizamos
                // No hace falta guardarlo: Hibernate detecta el cambio (dirty checking) y hace el UPDATE al terminar la transacción
                existing.updateFrom(entry.name(), entry.type(), entry.category(), entry.power(),
                        entry.accuracy(), entry.pp(), entry.priority(), entry.target(), effects);
            } else {
                // No existe -> creamos una entidad para guardar en el repository
                Move move = new Move(
                        entry.id(), entry.name(), entry.type(), entry.category(),
                        entry.power(), entry.accuracy(), entry.pp(), entry.priority(),
                        entry.target(), effects
                );
                movesToSave.add(move);
                movesMap.put(move.getId(), move);   // También al mapa, para que los pokemon puedan usarlo
            }
        }

        // Guardamos solo los movimientos nuevos
        moveRepository.saveAll(movesToSave);

        return movesMap;
    }

    // Repetimos el mismo proceso para los pokemon
    private void upsertSpecies(DexSeed.SpeciesFile file, Map<String, Move> movesMap) {

        Map<String, Species> pokemonMap = new HashMap<>();
        for (Species species : speciesRepository.findAll()) {
            pokemonMap.put(species.getId(), species);
        }

        // Por cada pokemon leído del archivo -> se actualiza, o se añade a una lista de pokemon a guardar
        List<Species> pokemonToSave = new ArrayList<>();
        for (DexSeed.SpeciesEntry entry : file.pokemon()) {

            // Metemos los movimientos en un LinkedHashSet para que mantengan el mismo orden (no importa por ahora, pero podria en el futuro)
            Set<Move> learnset = new LinkedHashSet<>();
            // Por cada movimiento cogemos su entidad del mapa anterior y lo insertamos en el learnset
            // Su existencia ya se ha comprobado en validateDexFiles
            if (entry.moves() != null) {
                for (String moveId : entry.moves()) {
                    learnset.add(movesMap.get(moveId));
                }
            }

            // Fijamos los tipos
            PokemonType primaryType = entry.types().get(0);
            // El secundario es opcional
            PokemonType secondaryType = entry.types().size() > 1 ? entry.types().get(1) : null;

            Species existing = pokemonMap.get(entry.id());
            if (existing != null) {
                // Ya existe -> dirty checking, igual que con los movimientos
                existing.updateFrom(entry.number(), entry.name(), primaryType, secondaryType,
                        entry.stats(), learnset);
            } else {
                // Añadimos el pokemon a la lista a guardar
                pokemonToSave.add(new Species(
                        entry.id(), entry.number(), entry.name(),
                        primaryType, secondaryType, entry.stats(), learnset
                ));
            }
        }

        // Guardamos solo los pokemon nuevos
        // No se borra nada que haya desaparecido del JSON: más adelante los entrenadores tendrán ejemplares que apuntan a estas especies
        speciesRepository.saveAll(pokemonToSave);
    }

    // Funcion para validar los archivos json a cargar
    // Valida tamaños de los archivos, entradas duplicadas e inconsistencias de referencia
    // Valida además que la lista de tipos tenga 1 o 2 tipos (esto afecta en la conversion a entidades JPA, pero ya lo miramos aqui)
    // Comprobamos que el id no sea null o vacio para evitar comportamientos inesperados
    // No valida valores concretos, tipos o nulos, eso va en las reglas de la entidad JPA y lo detectará Jackson o Postgres
    private List<String> validateDexFiles(DexSeed.SpeciesFile pokemonFile, DexSeed.MovesFile movesFile) {

        List<String> validationErrors = new ArrayList<>();

        // Validamos que los ficheros existen y contienen las listas
        // Si no es así no se puede seguir comprobando, así que devolvemos ya
        if (pokemonFile == null || pokemonFile.pokemon() == null
                || movesFile == null || movesFile.moves() == null) {
            validationErrors.add("Los ficheros de la Pokédex deben contener las listas 'pokemon' y 'moves'");
            return validationErrors;
        }

        // Validamos que los totales declarados coinciden con lo que contienen
        if (pokemonFile.totalPokemon() != pokemonFile.pokemon().size()) {
            validationErrors.add("pokemon.json declara " + pokemonFile.totalPokemon() + " Pokemon pero contiene " + pokemonFile.pokemon().size());
        }

        if (movesFile.totalMoves() != movesFile.moves().size()) {
            validationErrors.add("El fichero de movimientos declara " + movesFile.totalMoves() + " movimientos pero contiene " + movesFile.moves().size());
        }

        // Guardamos los IDs de movimientos ya vistos para detectar duplicados
        Set<String> seenMoveIds = new HashSet<>();

        // Recorremos todos los movimientos del archivo
        for (DexSeed.MoveEntry move : movesFile.moves()) {
            // Comprobamos que tenga id valido
            if (move.id() == null || move.id().isBlank()) {
                validationErrors.add("Hay un movimiento en moves.json sin 'id' definido");
                continue; // Saltamos al siguiente para no meter null en el Set
            }

            // add devuelve false si el id ya estaba, así que detecta el duplicado y lo añade si no
            if (!seenMoveIds.add(move.id())) {
                validationErrors.add("Movimiento duplicado en moves.json: '" + move.id() + "'");
            }
        }

        // Guardamos los IDs y números de Pokémon ya vistos para detectar duplicados
        Set<String> seenPokemonIds = new HashSet<>();
        Set<Integer> seenPokemonNumbers = new HashSet<>();

        // Recorremos todos los pokemon del archivo
        for (DexSeed.SpeciesEntry p : pokemonFile.pokemon()) {

            // Comprobamos que tenga id valido
            if (p.id() == null || p.id().isBlank()) {
                validationErrors.add("Hay un Pokémon en pokemon.json sin 'id' definido");
                continue;
            }

            // Si alguno se repite mostramos error
            if (!seenPokemonIds.add(p.id())) {
                validationErrors.add("Pokémon duplicado en pokemon.json: '" + p.id() + "'");
            }

            // El número de Pokédex es único en la BD: lo comprobamos aquí para dar un error claro
            if (!seenPokemonNumbers.add(p.number())) {
                validationErrors.add("Número de Pokédex repetido en pokemon.json: " + p.number());
            }

            // Si no tiene 1-2 tipos, error
            if (p.types() == null || p.types().isEmpty() || p.types().size() > 2) {
                validationErrors.add("El Pokémon '" + p.id() + "' debe tener 1 o 2 tipos");
            }

            // Nos aseguramos de que todos los movimientos de su learnset existen en moves.json
            if (p.moves() != null) {
                for (String moveId : p.moves()) {
                    if (!seenMoveIds.contains(moveId)) {
                        validationErrors.add(
                                "El Pokémon '" + p.id() + "' referencia el movimiento inexistente '" + moveId + "'"
                        );
                    }
                }
            }
        }

        return validationErrors;
    }
}