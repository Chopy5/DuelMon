package gal.usc.etse.es.servicios.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

// Servicio que genera los access tokens
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final Duration expiration;

    public JwtService(JwtEncoder jwtEncoder,
                      @Value("${duelmon.auth.access-ttl}") Duration expiration) {
        this.jwtEncoder = jwtEncoder;
        this.expiration = expiration;
    }

    // Metodo para generar un access token
    public String generateToken(String trainerId, List<String> roles) {
        Instant now = Instant.now();

        // Crea los claims del token
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("duelmon-api")
                .issuedAt(now)
                .expiresAt(now.plus(expiration))
                .subject(trainerId)
                .claim("roles", roles)
                .build();


        // La cabecera del token indica el algoritmo con el que se firma -> debe ser el mismo que el del decoder
        var header = JwsHeader.with(MacAlgorithm.HS256).build();

        // Codifica el token con cabecera y claims juntos -> saca el texto final
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }



}

