package gal.usc.etse.es.servicios.sync;

import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.repository.AvatarRepository;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AvatarSyncService {

    private final AvatarRepository avatarRepository;

    public AvatarSyncService(AvatarRepository avatarRepository) {
        this.avatarRepository = avatarRepository;
    }

    @Transactional
    public void sync() {
        List<String> ids = readAvatarIds();

        // Comprobamos que tenga el avatar por defecto -> sino falla
        if (!ids.contains(Avatar.DEFAULT_ID)) {
            throw new IllegalStateException("Falta el avatar por defecto: " + Avatar.DEFAULT_ID + ".png");
        }

        // Cogemos los que ya existen
        Set<String> existing =  avatarRepository.findAll().stream()
                .map(Avatar::getId)
                .collect(Collectors.toSet());

        // Insertamos solo los que no existen
        List<Avatar> news = ids.stream()
                .filter(id -> !existing.contains(id))
                .map(Avatar::new)   // Por cada id nuevo crea un objeto avatar
                .toList();

        // Guarda los avatares nuevos
        avatarRepository.saveAll(news);

    }

    // Para leer los nombres de los archivos de la carpeta /avatars
    private List<String> readAvatarIds() {
        try {
            // Obtenemos las rutas de todos
            Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath*:static/avatars/*.png");

            // Extraemos los nombres de las rutas
            return Arrays.stream(files)
                    .map(file -> StringUtils.stripFilenameExtension(file.getFilename()))
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer la carpeta de avatares", e);
        }
    }
}
