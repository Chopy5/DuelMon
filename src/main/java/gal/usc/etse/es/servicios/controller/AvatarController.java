package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.AvatarResponse;
import gal.usc.etse.es.servicios.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/avatars")
@Tag(name = "Avatares")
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
            description = "Devuelve el catálogo público de avatares disponibles para los entrenadores, con caché HTTP pública y soporte ETag."
    )
    @ApiResponse(responseCode = "200", description = "Lista de avatares obtenida correctamente")
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<AvatarResponse>> list() {
        return ResponseEntity.ok()
                .cacheControl(AVATAR_CACHE)
                .body(avatarService.list());
    }

    // Avatar por id
    @GetMapping(path = "/{avatarId}", version = "1.0+")
    public ResponseEntity<AvatarResponse> get(@PathVariable String avatarId) {
        return ResponseEntity.ok()
                .cacheControl(AVATAR_CACHE)
                .body(avatarService.get(avatarId));
    }
}
