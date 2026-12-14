package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.config.RateLimited;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.temporal.ChronoUnit;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.API;
import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    @Autowired
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @PostMapping(path = "/register", version = "1.0+")
    public ResponseEntity<MyTrainerResponse> register(@RequestBody @Valid RegisterRequest request) {
        MyTrainerResponse created = authService.register(request);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(V1 + "/trainers/{id}")    // Cuando tocase pasar a V2 creariamos un nuevo metodo con V2 (un poco feo pero bueno)
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);  // Devuelve 201 con location del nuevo creado
    }

    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @PostMapping(path = "/login", version = "1.0+")
    public ResponseEntity<TokenResponse> login(@RequestBody @Valid LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @RateLimited(capacity = 30, duration = 1, unit = ChronoUnit.MINUTES)
    @PostMapping(path = "/refresh", version = "1.0+")
    public ResponseEntity<TokenResponse> refresh(@RequestBody @Valid RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }


    @RateLimited(capacity = 30, duration = 1, unit = ChronoUnit.MINUTES)
    @PostMapping(path = "/logout", version = "1.0+")
    public ResponseEntity<Void> logout(@RequestBody @Valid RefreshRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}