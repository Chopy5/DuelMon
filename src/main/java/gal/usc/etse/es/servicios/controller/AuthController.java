package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping(V1 + "/auth")
public class AuthController {

    private final AuthService authService;

    @Autowired
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<MyTrainerResponse> register(@RequestBody @Valid RegisterRequest request) {
        MyTrainerResponse created = authService.register(request);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(V1 + "/trainers/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);  // Devuelve 201 con location del nuevo creado
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@RequestBody @Valid LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@RequestBody @Valid RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }


    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody @Valid RefreshRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}