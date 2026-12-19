package cl.duoc.usuarios.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import cl.duoc.usuarios.TokensDePrueba;
import cl.duoc.usuarios.config.SecurityConfig;
import cl.duoc.usuarios.dto.ActualizarUsuarioRequest;
import cl.duoc.usuarios.dto.CambiarPasswordRequest;
import cl.duoc.usuarios.dto.CrearUsuarioRequest;
import cl.duoc.usuarios.dto.LoginRequest;
import cl.duoc.usuarios.dto.LoginResponse;
import cl.duoc.usuarios.dto.RecuperacionResponse;
import cl.duoc.usuarios.dto.RestablecerPasswordRequest;
import cl.duoc.usuarios.dto.UsuarioResponse;
import cl.duoc.usuarios.exception.AccesoDenegadoException;
import cl.duoc.usuarios.exception.ConflictoException;
import cl.duoc.usuarios.exception.RecursoNoEncontradoException;
import cl.duoc.usuarios.service.AuthService;
import cl.duoc.usuarios.service.RecuperacionService;
import cl.duoc.usuarios.service.UsuarioService;

@WebMvcTest(properties = {
    "app.jwt.secret=" + TokensDePrueba.SECRETO,
    "app.cors.allowed-origins=http://localhost:4200"
})
@Import(SecurityConfig.class)
class UsuariosControllersTest {

    private static final String ADMIN = TokensDePrueba.bearer(1L, "admin@foro.test", "ADMIN");
    private static final String ANA = TokensDePrueba.bearer(2L, "ana@foro.test", "USUARIO");
    private static final String PASSWORD = "DemoForo2026!";

    private static final String DATOS_JSON = """
            {"nombre": "Ana Garcia", "email": "ana@foro.test"}""";
    private static final ActualizarUsuarioRequest DATOS =
            new ActualizarUsuarioRequest("Ana Garcia", "ana@foro.test");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private RecuperacionService recuperacionService;
    @MockitoBean
    private UsuarioService usuarioService;

    // ===== Autenticacion =====

    @Test
    void loginCorrectoDevuelveElToken() throws Exception {
        when(authService.login(new LoginRequest("ana@foro.test", PASSWORD)))
                .thenReturn(new LoginResponse("token", "Bearer", 3600, "USUARIO"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ana@foro.test\", \"password\": \"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("token"))
                .andExpect(jsonPath("$.rol").value("USUARIO"));
    }

    @Test
    void loginIncorrectoDevuelve401() throws Exception {
        when(authService.login(new LoginRequest("ana@foro.test", "otra")))
                .thenThrow(new BadCredentialsException("Credenciales incorrectas"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ana@foro.test\", \"password\": \"otra\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciales incorrectas"));
    }

    @Test
    void recuperaYRestableceLaContrasena() throws Exception {
        when(recuperacionService.solicitarCodigo("ana@foro.test"))
                .thenReturn(new RecuperacionResponse("Revisa tu correo", null));

        mvc.perform(post("/api/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ana@foro.test\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mensaje").value("Revisa tu correo"));
        mvc.perform(post("/api/auth/restablecer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ana@foro.test\", \"codigo\": \"123456\", \"passwordNueva\": \""
                        + PASSWORD + "\"}"))
                .andExpect(status().isNoContent());
        verify(recuperacionService).restablecerPassword(
                new RestablecerPasswordRequest("ana@foro.test", "123456", PASSWORD));
    }

    // ===== Registro y perfil =====

    @Test
    void elRegistroEsPublico() throws Exception {
        when(usuarioService.crearUsuario(new CrearUsuarioRequest("Ana Garcia", "ana@foro.test", PASSWORD)))
                .thenReturn(ana("USUARIO", "ACTIVO"));

        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\": \"Ana Garcia\", \"email\": \"ana@foro.test\", \"password\": \""
                        + PASSWORD + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.idUsuario").value(2));
    }

    @Test
    void registroInvalidoDevuelve400ConElDetalle() throws Exception {
        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\": \"Ana Garcia\", \"email\": \"no-es-correo\", \"password\": \"corta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("El correo no tiene un formato valido"))
                .andExpect(jsonPath("$.errors.password").exists());
        verifyNoInteractions(usuarioService);
    }

    @Test
    void elPerfilCorrespondeAlUsuarioDelToken() throws Exception {
        when(usuarioService.obtenerPorEmail("ana@foro.test")).thenReturn(ana("USUARIO", "ACTIVO"));
        when(usuarioService.actualizarPerfil("ana@foro.test", DATOS)).thenReturn(ana("USUARIO", "ACTIVO"));

        mvc.perform(get("/api/usuarios/me").header("Authorization", ANA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("ana@foro.test"));
        mvc.perform(put("/api/usuarios/me").header("Authorization", ANA)
                .contentType(MediaType.APPLICATION_JSON).content(DATOS_JSON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Ana Garcia"));
        mvc.perform(put("/api/usuarios/me/password").header("Authorization", ANA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"passwordActual\": \"Anterior1!\", \"passwordNueva\": \"" + PASSWORD + "\"}"))
                .andExpect(status().isNoContent());
        verify(usuarioService).cambiarPassword("ana@foro.test",
                new CambiarPasswordRequest("Anterior1!", PASSWORD));
    }

    // ===== Administracion de usuarios =====

    @Test
    void soloElAdministradorGestionaUsuarios() throws Exception {
        mvc.perform(get("/api/usuarios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios").header("Authorization", ANA)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/usuarios/3").header("Authorization", ANA)).andExpect(status().isForbidden());
        verifyNoInteractions(usuarioService);
    }

    @Test
    void elAdministradorGestionaUsuarios() throws Exception {
        when(usuarioService.listarUsuarios()).thenReturn(List.of(ana("USUARIO", "ACTIVO")));
        when(usuarioService.obtenerUsuarioPorId(2L)).thenReturn(ana("USUARIO", "ACTIVO"));
        when(usuarioService.actualizarUsuario(2L, DATOS)).thenReturn(ana("USUARIO", "ACTIVO"));
        when(usuarioService.cambiarRol(2L, "MODERADOR")).thenReturn(ana("MODERADOR", "ACTIVO"));
        when(usuarioService.cambiarEstado(2L, "INACTIVO")).thenReturn(ana("USUARIO", "INACTIVO"));

        mvc.perform(get("/api/usuarios").header("Authorization", ADMIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/usuarios/2").header("Authorization", ADMIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idUsuario").value(2));
        mvc.perform(put("/api/usuarios/2").header("Authorization", ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content(DATOS_JSON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Ana Garcia"));
        mvc.perform(patch("/api/usuarios/2/rol").header("Authorization", ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content("{\"rol\": \"MODERADOR\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("MODERADOR"));
        mvc.perform(patch("/api/usuarios/2/estado").header("Authorization", ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estado\": \"INACTIVO\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("INACTIVO"));
        mvc.perform(delete("/api/usuarios/2").header("Authorization", ADMIN))
                .andExpect(status().isNoContent());
        verify(usuarioService).eliminarUsuario(2L);
    }

    // ===== Errores en formato JSON =====

    @Test
    void formatoInvalidoDevuelve400() throws Exception {
        mvc.perform(get("/api/usuarios/abc").header("Authorization", ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Solicitud con formato invalido"));
    }

    @Test
    void lasExcepcionesSeTraducenACodigosHttp() throws Exception {
        comprobarError(new RecursoNoEncontradoException("No existe"), HttpStatus.NOT_FOUND, "No existe");
        comprobarError(new ConflictoException("Duplicado"), HttpStatus.CONFLICT, "Duplicado");
        comprobarError(new AccesoDenegadoException("Sin permiso"), HttpStatus.FORBIDDEN, "Sin permiso");
        comprobarError(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalido"),
                HttpStatus.BAD_REQUEST, "Invalido");
        comprobarError(new DataIntegrityViolationException("ORA-00001"), HttpStatus.CONFLICT,
                "La operacion viola una restriccion de integridad de la base de datos");
        comprobarError(new IllegalStateException("detalle interno"), HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocurrio un error inesperado");
    }

    @Test
    void rutaInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/api/no-existe").header("Authorization", ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ruta no encontrada"));
    }

    private void comprobarError(RuntimeException error, HttpStatus esperado, String mensaje) throws Exception {
        doThrow(error).when(usuarioService).obtenerUsuarioPorId(99L);
        mvc.perform(get("/api/usuarios/99").header("Authorization", ADMIN))
                .andExpect(status().is(esperado.value()))
                .andExpect(jsonPath("$.message").value(mensaje));
    }

    private static UsuarioResponse ana(String rol, String estado) {
        return new UsuarioResponse(2L, "Ana Garcia", "ana@foro.test", rol, estado, null);
    }
}
