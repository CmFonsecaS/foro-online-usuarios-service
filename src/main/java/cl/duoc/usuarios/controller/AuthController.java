package cl.duoc.usuarios.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import cl.duoc.usuarios.dto.LoginRequest;
import cl.duoc.usuarios.dto.LoginResponse;
import cl.duoc.usuarios.dto.RecuperacionResponse;
import cl.duoc.usuarios.dto.RecuperarPasswordRequest;
import cl.duoc.usuarios.dto.RestablecerPasswordRequest;
import cl.duoc.usuarios.service.AuthService;
import cl.duoc.usuarios.service.RecuperacionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final RecuperacionService recuperacionService;

    public AuthController(AuthService authService, RecuperacionService recuperacionService) {
        this.authService = authService;
        this.recuperacionService = recuperacionService;
    }

    // POST: iniciar sesion y obtener JWT
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        try {
            return authService.login(request);
        } catch (BadCredentialsException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales incorrectas");
        }
    }

    // POST: solicitar el codigo para recuperar la contrasena
    @PostMapping("/recuperar")
    public RecuperacionResponse recuperar(@Valid @RequestBody RecuperarPasswordRequest request) {
        return recuperacionService.solicitarCodigo(request.email());
    }

    // POST: definir una nueva contrasena con el codigo recibido
    @PostMapping("/restablecer")
    public ResponseEntity<Void> restablecer(@Valid @RequestBody RestablecerPasswordRequest request) {
        recuperacionService.restablecerPassword(request);
        return ResponseEntity.noContent().build();
    }
}
