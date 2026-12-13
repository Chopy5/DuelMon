package gal.usc.etse.es.servicios.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.caffeine.CaffeineCacheManager;

import java.time.Duration;

// Cache de servidor
// Le ponemos a la pokedex pero las consultas estables, no las que usan filtros porque es raro que se repitan los mismos filtros
// En cosas que varían como usuarios y equipos NO
@Configuration
@EnableCaching
public class CacheConfig {
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();

        // Catálogo -> 200 entradas, 1h

        // Pokemon
        manager.registerCustomCache("species", Caffeine.newBuilder()
                .maximumSize(200)
                .expireAfterWrite(Duration.ofHours(1))
                .build());

        // Movimientos
        manager.registerCustomCache("moves", Caffeine.newBuilder()
                .maximumSize(200)
                .expireAfterWrite(Duration.ofHours(1))
                .build());

        // Avatares
        manager.registerCustomCache("avatars", Caffeine.newBuilder()
                .maximumSize(200)
                .expireAfterWrite(Duration.ofHours(1))
                .build());

        return manager;
    }

}
