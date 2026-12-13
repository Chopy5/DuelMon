package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.model.dto.AvatarResponse;
import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.repository.AvatarRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class AvatarService {
    private final AvatarRepository avatarRepository;
    private final String baseAvatarUrl;

    public AvatarService(AvatarRepository avatarRepository,
                         @Value("${duelmon.app.base-url}${duelmon.avatars.base-url}") String baseAvatarUrl) {
        this.avatarRepository = avatarRepository;
        this.baseAvatarUrl = baseAvatarUrl;
    }

    // Encontrar avataer por id
    // Realmente el ID es el avatar basicamente, pero aqui añadimos la excepcion, y si en algun momento añadiesemos algo a los avatares seria asi
    public Avatar findById(String id) {
        return avatarRepository.findById(id)
                .orElseThrow(() -> new InvalidInputException("Ese avatar no existe"));
    }

    // Obtener avatar default
    public Avatar getDefault() {
        return avatarRepository.findById(Avatar.DEFAULT_ID)
                .orElseThrow(() -> new IllegalStateException("Falta el avatar por defecto en la BD"));
    }

    // Listar avatares todos
    // No paginamos porque es un catálogo reducido y ligero
    @Cacheable(cacheNames = "avatars")
    public List<AvatarResponse> list() {
        return avatarRepository.findAll(Sort.by("id")).stream()
                .map(a -> AvatarResponse.from(baseAvatarUrl, a.getId()))
                .toList();
    }
}
