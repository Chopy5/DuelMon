package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.AvatarResponse;
import gal.usc.etse.es.servicios.repository.AvatarRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/avatars")
public class AvatarController {
    private final AvatarRepository avatarRepository;
    private final String baseAvatarUrl;

    @Autowired
    public AvatarController(AvatarRepository avatarRepository,
                            @Value("${duelmon.app.base-url}${duelmon.avatars.base-url}") String baseAvatarUrl) {
        this.avatarRepository = avatarRepository;
        this.baseAvatarUrl = baseAvatarUrl;
    }

    // Devuelve lista de avatares
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<AvatarResponse>> list() {
        return ResponseEntity.ok(avatarRepository.findAll(Sort.by("id")).stream()
                .map(a -> AvatarResponse.from(baseAvatarUrl, a.getId()))
                .toList());
    }
}
