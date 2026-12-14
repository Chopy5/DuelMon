package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.DuplicateResourceException;
import gal.usc.etse.es.servicios.exceptions.InvalidCredentialsException;
import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.model.entity.RefreshToken;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.service.AvatarService;
import gal.usc.etse.es.servicios.repository.RefreshTokenRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.security.JwtService;
import gal.usc.etse.es.servicios.security.TokenHasher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TrainerRepository trainerRepository;
    private final PasswordEncoder passwordEncoder;
    private final Duration refreshTtl;
    private final AvatarService avatarService;
    private final String baseAvatarUrl;
    private final TokenHasher tokenHasher;

    public AuthService(AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       RefreshTokenRepository refreshTokenRepository,
                       TrainerRepository trainerRepository,
                       PasswordEncoder passwordEncoder,
                       @Value("${duelmon.auth.refresh-ttl:7d}") Duration refreshTtl,
                       AvatarService avatarService,
                       @Value("${duelmon.app.base-url}${duelmon.avatars.base-url}") String baseAvatarUrl,
                       TokenHasher tokenHasher) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.trainerRepository = trainerRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTtl = refreshTtl;
        this.avatarService = avatarService;
        this.baseAvatarUrl = baseAvatarUrl;
        this.tokenHasher = tokenHasher;
    }

    @ConcurrencyLimit(limit = 8, policy = ConcurrencyLimit.ThrottlePolicy.BLOCK)    // Operación pesada BCrypt
    // Para registrarse -> devuelve el entrenador, no tokens (eso cuando login)
    @Transactional
    public MyTrainerResponse register(RegisterRequest request) {

        // Que se ajuste a los 72 bytes de BCrypt
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidInputException("La contraseña es demasiado larga");
        }

        // Limpiamos usuario y correo
        String username = request.username().trim();
        String mail = request.mail().trim().toLowerCase(Locale.ROOT);

        // Comprobamos que no hubiese usuarios con ese usuario o correo
        if (trainerRepository.existsByMail(mail)) {
            throw new DuplicateResourceException("Ese correo ya está registrado");
        }

        // Usuario como mantenemos la case del cliente pero comparamos todo en lower
        if (trainerRepository.existsByUsernameLower(username.toLowerCase(Locale.ROOT))) {
            throw new DuplicateResourceException("Ese nombre de usuario ya existe");
        }

        Avatar avatar = avatarService.getDefault();

        // Construimos el usuario, con la contraseña cifrada
        Trainer trainer = new Trainer(username, mail, passwordEncoder.encode(request.password()), avatar);

        // Guardamos el entrenador
        Trainer saved = trainerRepository.save(trainer);

        return MyTrainerResponse.from(saved, baseAvatarUrl);
    }

    // Para iniciar sesión -> devuelve los tokens solo
    @ConcurrencyLimit(limit = 8, policy = ConcurrencyLimit.ThrottlePolicy.BLOCK)    // Operación pesada BCrypt
    @Transactional
    public TokenResponse login(LoginRequest request) {

        // Que no se pase de longitud
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidCredentialsException("Credenciales incorrectas");
        }

        Authentication auth;
        try {
            // AuthenticationManager autentica al usuario -> con TrainerUserDetailsService obtiene el usuario, luego comprueba que no esté desactivado y la contraseña hash
            auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.identifier().trim(), request.password()));
        } catch (AuthenticationException e) {
            throw new InvalidCredentialsException("Credenciales incorrectas");  // No le damos más detalles, no queremos revelar quién tiene cuenta y quien no
        }

        // Con usuario valido, obtenemos sus roles
        List<String> roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))          // descarta FACTOR_PASSWORD, es algo que mete Spring para MFA, pero no lo vamos a meter
                .map(a -> a.substring("ROLE_".length()))
                .toList();

        return issueTokens(auth.getName(), roles);
    }

    // Para generar un refresh token opaco
    private String generateRefreshToken(String trainerId) {
        Trainer trainer = trainerRepository.findById(UUID.fromString(trainerId)).orElseThrow();

        // NO METEMOS SESIÓN ÚNICA, QUE PUEDA USAR VARIOS DISPOSITIVOS
        // refreshTokenRepository.deleteByUsuario(usuario);

        String tokenId = UUID.randomUUID().toString();
        // En el tema usan setters -> nosotros mejor no lo exponemos y hacemos todo con constructor
        // Hasheamos el UID del token al meterlo en la BD
        RefreshToken rt = new RefreshToken(tokenHasher.sha256(tokenId), trainer, Instant.now().plus(refreshTtl));

        refreshTokenRepository.save(rt);
        return tokenId; // Al cliente le devolvemos el token sin hashear
    }

    // Valida un refresh token y emite un par nuevo aplicando rotación (invalida el usado anterior)
    @Transactional
    public TokenResponse refresh(String receivedToken) {

        // Hasheamos el token
        String hash = tokenHasher.sha256(receivedToken);

        // Buscamos token refresh en la BD y que no esté revocado
        RefreshToken rt = refreshTokenRepository.findByTokenAndRevokedFalse(hash)
                .orElseThrow(() -> new InvalidCredentialsException("Refresh token inválido o revocado"));

        // Comprobamos que el token no esté caducado -> OJO QUE ESTOS NO SE BORRAN -> SE BORRAN CON CRON CADA X TIEMPO
        if (rt.isExpired()) {
            throw new InvalidCredentialsException("Refresh token caducado. Inicia sesión de nuevo");
        }


        // Como aqui no tenemos token que validar por tanto no se mira que el usuario no se haya borrado
        // Tenemos que comprobarlo a mano
        Trainer trainer = rt.getTrainer();
        if (trainer.isDeleted()) {
            refreshTokenRepository.deleteByToken(hash);
            throw new InvalidCredentialsException("Refresh token inválido o revocado");
        }


        // Si delete borra algo, devuelve 1 fila borrada
        // Si devuelve 0 es que alguien ya había consumido el token (evitamos carreras y lo rechazamos)
        if (refreshTokenRepository.deleteByToken(hash) == 0) {
            throw new InvalidCredentialsException("Refresh token inválido o revocado");
        }

        // El access token no se revoca -> no se guarda en ningun sitio, serviria hasta que caducase, por eso es corto

        // Generamos nuevos tokens
        return issueTokens(trainer.getId().toString(), List.of(trainer.getRole())); // Coge el rol del entrenador
    }

    // Revoca el refresh token al cerrar sesión
    @Transactional
    public void logout(String receivedToken) {
        // Hasheamos el token
        String hash = tokenHasher.sha256(receivedToken);
        refreshTokenRepository.deleteByToken(hash);
    }

    // Metodo para emitir un par de tokens
    private TokenResponse issueTokens(String trainerId, List<String> roles) {

        // Generamos el access token JWT -> lleva UUID y roles, y la firma del servidor
        String accessToken = jwtService.generateToken(trainerId, roles);

        // Generamos el refresh token y lo guardamos en la base de datos -> tiene un UUID aleatorio generado
        String refreshToken = generateRefreshToken(trainerId);
        return new TokenResponse(accessToken, refreshToken);
    }
}
