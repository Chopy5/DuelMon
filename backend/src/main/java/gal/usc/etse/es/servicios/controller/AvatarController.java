package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.AvatarResponse;
import gal.usc.etse.es.servicios.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_AVATARS;

@RestController
@RequestMapping("/avatars")
@Tag(name = TAG_AVATARS)
@SecurityRequirements // Público: sin candado en la documentación (permitAll en SecurityConfig)
public class AvatarController {
    private final AvatarService avatarService;
    // Caché con etags
    private static final CacheControl AVATAR_CACHE = CacheControl.noCache().cachePublic();

    @Autowired
    public AvatarController(AvatarService avatarService) {
        this.avatarService = avatarService;
    }

    // Devuelve lista de avatares
    @Operation(
            summary = "Listar avatares disponibles",
            description = "Catálogo público de avatares (se usa también en el registro, antes de tener sesión). `url` apunta al fichero estático en `/static/avatars/...`."
    )
    @ApiResponse(responseCode = "200", description = "Lista de avatares obtenida correctamente")
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<AvatarResponse>> list() {
        return ResponseEntity.ok()
                .cacheControl(AVATAR_CACHE)
                .body(avatarService.list());
    }

    // Avatar por id
    @Operation(
            summary = "Obtener un avatar",
            description = "Datos de un avatar concreto por su id (público)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Avatar encontrado"),
            @ApiResponse(responseCode = "404", description = "No existe ningún avatar con ese id (`not-found`)")
    })
    @GetMapping(path = "/{avatarId}", version = "1.0+")
    public ResponseEntity<AvatarResponse> get(
            @Parameter(description = "Id del avatar", example = "red")
            @PathVariable String avatarId) {
        return ResponseEntity.ok()
                .cacheControl(AVATAR_CACHE)
                .body(avatarService.get(avatarId));
    }
}
