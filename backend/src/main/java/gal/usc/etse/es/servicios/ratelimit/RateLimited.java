package gal.usc.etse.es.servicios.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.temporal.ChronoUnit;

@Target({ElementType.METHOD, ElementType.TYPE}) // Encima de metodos o clases
@Retention(RetentionPolicy.RUNTIME) // Runtime, minetras las aplicacion se ejecuta
public @interface RateLimited {

    // Valores default
    long capacity() default 60; // numero peticiones ventana
    long duration() default 1;  // dutacion ventana
    ChronoUnit unit() default ChronoUnit.MINUTES;   // Unidad temporal
}
