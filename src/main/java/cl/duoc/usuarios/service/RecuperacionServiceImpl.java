package cl.duoc.usuarios.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import cl.duoc.usuarios.dto.RecuperacionResponse;
import cl.duoc.usuarios.dto.RestablecerPasswordRequest;
import cl.duoc.usuarios.model.Usuario;
import cl.duoc.usuarios.repository.UsuarioRepository;

/**
 * Recuperacion de contrasena con un codigo de un solo uso.
 * Los codigos se guardan en memoria: vencen a los 10 minutos y admiten 5 intentos.
 */
@Service
public class RecuperacionServiceImpl implements RecuperacionService {

    private static final Duration VIGENCIA = Duration.ofMinutes(10);
    private static final int MAX_INTENTOS = 5;
    private static final String MENSAJE =
            "Si el correo esta registrado, recibiras un codigo de verificacion";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean simulada;

    private final SecureRandom aleatorio = new SecureRandom();
    private final Map<String, Pendiente> pendientes = new ConcurrentHashMap<>();

    private record Pendiente(String codigo, Instant expira, int intentos) {
    }

    public RecuperacionServiceImpl(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.recuperacion.simulada:false}") boolean simulada) {

        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.simulada = simulada;
    }

    // La respuesta es la misma exista o no la cuenta, para no revelar correos registrados
    @Override
    @Transactional(readOnly = true)
    public RecuperacionResponse solicitarCodigo(String email) {

        String clave = normalizar(email);
        pendientes.values().removeIf(p -> p.expira().isBefore(Instant.now()));

        boolean activo = usuarioRepository.findByEmail(clave)
                .filter(u -> "ACTIVO".equals(u.getEstado()))
                .isPresent();

        if (!activo) {
            return new RecuperacionResponse(MENSAJE, null);
        }

        String codigo = String.format("%06d", aleatorio.nextInt(1_000_000));
        pendientes.put(clave, new Pendiente(codigo, Instant.now().plus(VIGENCIA), 0));

        return new RecuperacionResponse(MENSAJE, simulada ? codigo : null);
    }

    @Override
    @Transactional
    public void restablecerPassword(RestablecerPasswordRequest request) {

        String clave = normalizar(request.email());

        // Cada intento se descuenta de forma atomica; al quinto el codigo se descarta
        Pendiente pendiente = pendientes.computeIfPresent(clave, (k, p) ->
                p.intentos() >= MAX_INTENTOS || p.expira().isBefore(Instant.now())
                        ? null
                        : new Pendiente(p.codigo(), p.expira(), p.intentos() + 1));

        if (pendiente == null || !pendiente.codigo().equals(request.codigo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El codigo no es valido o expiro");
        }

        Usuario usuario = usuarioRepository.findByEmail(clave)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "El codigo no es valido o expiro"));

        usuario.setPasswordHash(passwordEncoder.encode(request.passwordNueva()));
        usuarioRepository.save(usuario);
        pendientes.remove(clave);
    }

    private static String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
