package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.AvatarResponse;
import gal.usc.etse.es.servicios.repository.AvatarRepository;
import gal.usc.etse.es.servicios.service.AvatarService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/avatars")
public class AvatarController {
    private final AvatarService avatarService;
    // Caché con etags
    private static final CacheControl AVATAR_CACHE = CacheControl.noCache().cachePublic();

    @Autowired
    public AvatarController(AvatarService avatarService) {
        this.avatarService = avatarService;
    }

    // Devuelve lista de avatares
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<AvatarResponse>> list() {
        return ResponseEntity.ok()
                .cacheControl(AVATAR_CACHE)
                .body(avatarService.list());
    }
}
