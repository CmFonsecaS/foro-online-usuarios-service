package cl.duoc.usuarios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import cl.duoc.usuarios.dto.RestablecerPasswordRequest;
import cl.duoc.usuarios.model.Usuario;
import cl.duoc.usuarios.repository.UsuarioRepository;
import cl.duoc.usuarios.service.RecuperacionServiceImpl;

class RecuperacionServiceTest {

    private static final String EMAIL = "ana@foro.test";
    private static final String NUEVA = "NuevaClave2026!";

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UsuarioRepository repository;
    private Usuario ana;

    @BeforeEach
    void setUp() {
        ana = new Usuario();
        ana.setEmail(EMAIL);
        ana.setEstado("ACTIVO");
        ana.setPasswordHash(encoder.encode("DemoForo2026!"));

        repository = mock(UsuarioRepository.class);
        when(repository.findByEmail(EMAIL)).thenReturn(Optional.of(ana));
        when(repository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void codigoCorrectoCambiaLaPasswordYSirveUnaSolaVez() {
        var service = servicio(true);
        String codigo = service.solicitarCodigo(" Ana@Foro.test ").codigoSimulado();
        assertNotNull(codigo);

        service.restablecerPassword(new RestablecerPasswordRequest(EMAIL, codigo, NUEVA));

        assertTrue(encoder.matches(NUEVA, ana.getPasswordHash()));
        assertThrows(ResponseStatusException.class, () -> service.restablecerPassword(
                new RestablecerPasswordRequest(EMAIL, codigo, NUEVA)));
    }

    @Test
    void sinSimulacionNoSeExponeElCodigo() {
        assertNull(servicio(false).solicitarCodigo(EMAIL).codigoSimulado());
    }

    @Test
    void correoInexistenteRecibeLaMismaRespuesta() {
        var service = servicio(false);

        assertEquals(service.solicitarCodigo(EMAIL), service.solicitarCodigo("nadie@foro.test"));
    }

    @Test
    void trasCincoIntentosFallidosElCodigoSeInvalida() {
        var service = servicio(true);
        String codigo = service.solicitarCodigo(EMAIL).codigoSimulado();
        String incorrecto = codigo.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            assertThrows(ResponseStatusException.class, () -> service.restablecerPassword(
                    new RestablecerPasswordRequest(EMAIL, incorrecto, NUEVA)));
        }

        assertThrows(ResponseStatusException.class, () -> service.restablecerPassword(
                new RestablecerPasswordRequest(EMAIL, codigo, NUEVA)));
    }

    private RecuperacionServiceImpl servicio(boolean simulada) {
        return new RecuperacionServiceImpl(repository, encoder, simulada);
    }
}
