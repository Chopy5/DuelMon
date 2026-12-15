package gal.usc.etse.es.servicios.sync; // O el paquete donde lo tengas

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// Component para que se gestione por Spring al iniciar
@Component
public class DexDataLoader implements ApplicationRunner { // Se ejecuta una única vez en el arranque del servidor

    private final DexSyncService dexSyncService;
    private final AvatarSyncService avatarSyncService;

    @Autowired
    public DexDataLoader(DexSyncService dexSyncService, AvatarSyncService avatarSyncService) {
        this.dexSyncService = dexSyncService;
        this.avatarSyncService =  avatarSyncService;
    }

    // Llama inicialmente al servicio de sincronización de pokedex
    @Override
    public void run(ApplicationArguments args) {
        // Delegamos la sincronización en el servicio
        dexSyncService.sync();
        avatarSyncService.sync();
    }
}