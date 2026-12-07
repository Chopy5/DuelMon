package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.AuthResponse;
import gal.usc.etse.es.servicios.model.dto.LoginRequest;
import gal.usc.etse.es.servicios.model.dto.RegisterRequest;
import gal.usc.etse.es.servicios.service.TrainerService;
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

    private final TrainerService trainerService;

    @Autowired
    public AuthController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody @Valid RegisterRequest request) {
        AuthResponse created = trainerService.register(request);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(V1 + "/trainers/{id}")
                .buildAndExpand(created.trainer().id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody @Valid LoginRequest request) {
        return ResponseEntity.ok(trainerService.login(request));
    }
}