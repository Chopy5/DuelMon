package gal.usc.etse.es.servicios.controller;
import gal.usc.etse.es.servicios.model.dto.PageResponse;
import gal.usc.etse.es.servicios.model.dto.SpeciesResponse;
import gal.usc.etse.es.servicios.model.dto.SpeciesSummary;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.dto.MoveResponse;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.service.MovesService;
import gal.usc.etse.es.servicios.service.SpeciesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/dex") //RequestMapping define la ruta base para toda la clase
@Tag(name = "Pokédex")
public class DexController {

    // Longitud máxima de un identificador
    private static final int ID_MAX = 50;

    // Usamos Etags para la pokedex -> cliente guarda la copia pero pregunta al servidor antes de usarla por si hay una mas nueva
    private static final CacheControl DEX_CACHE = CacheControl.noCache().cachePublic();

    private static final int PAGE_SIZE_MAX = 100;

    private final SpeciesService speciesService;
    private final MovesService movesService;
    //Autowired especifica que la clase necesita una instancia de un Service en este caso
    //Al arrancar, Spring hace una pasada por todo el codigo comprobando las anotaciones, generando un registro de definiciones
    //En esta caso, la anotacion @Service sigue el patron Singleton
    //entonces Spring la instanciara y se la pasara a los constructores que la necesiten y usen @Autowired


    // NO TENEMOS DEFAULTVALUE "" en los prefijos porque los nulls los gestiona el servicio

    @Autowired //No se necesita si hay un solo constructor pero bueno
    public DexController(SpeciesService speciesService, MovesService movesService) {
        this.speciesService = speciesService;
        this.movesService = movesService;
    }

    @Operation(
            summary = "Buscar especies Pokémon",
            description = "Devuelve una lista paginada de especies de la Pokédex filtrable por prefijo de nombre y tipo elemental."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de especies obtenida correctamente"),
            @ApiResponse(responseCode = "400", description = "Tipo elemental con formato inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Parámetros de consulta fuera de rango",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/species", version = "1.0+")  //GetMapping es para rutas de endpoints concretos, en este caso GET
    public ResponseEntity<PageResponse<SpeciesSummary>> searchSpecies(   //Devuelve una list de pokemon, nunca puede ser null -> CASI SIEMPRE
                                                       @Parameter(description = "Prefijo del nombre o identificador de la especie", example = "pika")
                                                       @RequestParam(value = "prefix", required = false) @Size(max = ID_MAX) @Nullable String prefix,
                                                       @Parameter(description = "Filtrar por tipo elemental", example = "electric")
                                                       @RequestParam(value = "type", required = false) @Nullable PokemonType type,
                                                       @Parameter(description = "Número de página (base 0)", example = "0")
                                                       @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                       @Parameter(description = "Tamaño de página (1..100)", example = "100")
                                                       @RequestParam(value = "size", defaultValue = "100") @Min(1) @Max(PAGE_SIZE_MAX) int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("number", "id"));
        return ResponseEntity.ok()
                .cacheControl(DEX_CACHE)
                .body(speciesService.searchSpecies(prefix, type, pageable));
    }

    @Operation(
            summary = "Obtener detalle de una especie Pokémon",
            description = "Devuelve la ficha completa de una especie (estadísticas, tipos, sprites, grito y lista de IDs de movimientos que aprende)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Especie encontrada"),
            @ApiResponse(responseCode = "404", description = "Especie no encontrada",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Identificador no válido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/species/{speciesId}", version = "1.0+")
    public ResponseEntity<SpeciesResponse> getSpecies(
        @Parameter(description = "Identificador textual de la especie", example = "pikachu")
        @PathVariable("speciesId") @NotBlank @Size(max = ID_MAX) String speciesId) {

        return ResponseEntity.ok().cacheControl(DEX_CACHE).body(this.speciesService.getPokemon(speciesId));
    }

    @Operation(
            summary = "Listar movimientos aprendibles por una especie",
            description = "Devuelve los movimientos que puede aprender una especie concreta, filtrables por prefijo, tipo o categoría."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Movimientos obtenidos correctamente"),
            @ApiResponse(responseCode = "400", description = "Parámetro de tipo o categoría con formato inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Especie no encontrada",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Parámetros de ruta o consulta no válidos",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/species/{speciesId}/moves", version = "1.0+")
    public ResponseEntity<List<MoveResponse>> getSpeciesMoves(
        @Parameter(description = "Identificador textual de la especie", example = "pikachu")
        @PathVariable("speciesId") @NotBlank @Size(max = ID_MAX) String speciesId,    // No hace falta poner required = true porque es parte de la ruta, si no está presente ya da 404
        @Parameter(description = "Prefijo del nombre del movimiento", example = "thund")
        @RequestParam(value = "prefix", required = false) @Size(max = ID_MAX) @Nullable String prefix,
        @Parameter(description = "Tipo elemental del movimiento", example = "electric")
        @RequestParam(value = "type", required = false) @Nullable PokemonType type,
        @Parameter(description = "Categoría del movimiento", example = "special")
        @RequestParam(value = "category", required = false) @Nullable MoveClass category) {

        return ResponseEntity.ok().cacheControl(DEX_CACHE).body(this.movesService.searchPokemonMoves(speciesId, prefix, type, category));
    }

    @Operation(
            summary = "Buscar movimientos",
            description = "Devuelve una lista paginada de movimientos disponibles filtrable por prefijo, tipo y categoría."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de movimientos obtenida correctamente"),
            @ApiResponse(responseCode = "400", description = "Parámetro de tipo o categoría con formato inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Parámetros de consulta fuera de rango",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/moves", version = "1.0+")
    public ResponseEntity<PageResponse<MoveResponse>> getMoves(
        @Parameter(description = "Prefijo del nombre del movimiento", example = "thunder")
        @RequestParam(value = "prefix", required = false) @Size(max = ID_MAX) @Nullable String prefix,
        @Parameter(description = "Tipo elemental del movimiento", example = "electric")
        @RequestParam(value = "type", required = false) @Nullable PokemonType type,
        @Parameter(description = "Categoría del movimiento (physical, special o status)", example = "special")
        @RequestParam(value = "category", required = false) @Nullable MoveClass category,
        @Parameter(description = "Número de página (base 0)", example = "0")
        @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
        @Parameter(description = "Tamaño de página (1..100)", example = "100")
        @RequestParam(value = "size", defaultValue = "100") @Min(1) @Max(PAGE_SIZE_MAX) int size) { //special/physical/status

        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        return ResponseEntity.ok().cacheControl(DEX_CACHE).body(this.movesService.searchMoves(prefix, type, category, pageable));
    }

    @Operation(
            summary = "Obtener detalle de un movimiento",
            description = "Devuelve toda la información y efectos de un movimiento por su identificador."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Movimiento encontrado"),
            @ApiResponse(responseCode = "404", description = "Movimiento no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Identificador no válido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/moves/{moveId}", version = "1.0+")
    public ResponseEntity<MoveResponse> getMove(
        @Parameter(description = "Identificador textual del movimiento", example = "thunderbolt")
        @PathVariable("moveId") @NotBlank @Size(max = ID_MAX) String moveId) {

        return ResponseEntity.ok().cacheControl(DEX_CACHE).body(this.movesService.getMove(moveId));
    }

    // Devuelve los tipos existentes -> para desplegables en el front
    @GetMapping(path = "/types", version = "1.0+")
    public ResponseEntity<List<PokemonType>> getTypes() {
        return ResponseEntity.ok().cacheControl(DEX_CACHE).body(List.of(PokemonType.values()));
    }

    // Devuelve las categorias de movimientos existentes -> para desplegables en el front
    @GetMapping(path = "/move-categories", version = "1.0+")
    public ResponseEntity<List<MoveClass>> getMoveCategories() {
        return ResponseEntity.ok().cacheControl(DEX_CACHE).body(List.of(MoveClass.values()));
    }
}
