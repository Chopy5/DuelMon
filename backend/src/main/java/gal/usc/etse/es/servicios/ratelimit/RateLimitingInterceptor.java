package gal.usc.etse.es.servicios.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import gal.usc.etse.es.servicios.exception.RateLimitExceededException;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RateLimitingInterceptor implements HandlerInterceptor {

  @Value("${duelmon.rate-limit.enabled:true}")
  private boolean enabled;

  // Una caché con IP y buckets -> como un hashmap peo borra entradas viejas??
  private final Cache<String, Bucket> cache =
      Caffeine.newBuilder()
          .maximumSize(50_000)
          .expireAfterAccess(Duration.ofHours(1)) // Se borra tras 1 hora sin uso
          .build();

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {

    // Si el limite esta desactivado
    if (!enabled) {
      return true;
    }

    // Comprueba que sea un metodo de un controller
    if (!(handler instanceof HandlerMethod handlerMethod)) {
      return true;
    }

    // Buscamos la anotación en el método, sino en la clase de controller
    RateLimited found = handlerMethod.getMethodAnnotation(RateLimited.class);
    if (found == null) {
      found = handlerMethod.getBeanType().getAnnotation(RateLimited.class);
    }
    if (found == null) {
      return true; // Endpoint sen límite específico
    }

    final RateLimited config = found;

    // Clave IP cliente + firma del metodo
    String key = request.getRemoteAddr() + ":" + handlerMethod.getMethod().toGenericString();

    // Busca el bucket, y si no existe lo crea con la lambda
    Bucket bucket =
        cache.get(
            key,
            k ->
                Bucket.builder()
                    .addLimit(
                        Bandwidth.builder()
                            .capacity(config.capacity()) // Capacidad
                            .refillGreedy(
                                config.capacity(),
                                Duration.of(
                                    config.duration(),
                                    config
                                        .unit())) // Relleno poco a poco -> fichas repartidas por la
                                                  // ventana
                            .build())
                    .build());

    // Intenta gastar una fiche y comprueba si se hizo
    ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
    if (probe.isConsumed()) { // Si no le queda avisa al cliente con cabecera
      response.addHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
      return true;
    }

    // Le dice tiempo hasta nueva ficha
    long waitSeconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
    response.addHeader("Retry-After", String.valueOf(waitSeconds));

    // Lanza la excepción
    throw new RateLimitExceededException(waitSeconds);
  }

  // Para los tests -> vaciar todos los buckets
  public void reset() {
    cache.invalidateAll();
  }
}
