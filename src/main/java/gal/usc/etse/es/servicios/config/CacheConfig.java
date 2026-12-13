package gal.usc.etse.es.servicios.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

// Cache de servidor
// Le ponemos a la pokedex pero las consultas estables, no las que usan filtros porque es raro que se repitan los mismos filtros
// En cosas que varían como usuarios y equipos NO
@Configuration
@EnableCaching
public class CacheConfig {
}
