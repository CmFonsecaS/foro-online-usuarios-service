package cl.duoc.usuarios.dto;

/**
 * El codigo solo se incluye cuando el envio de correo esta en modo simulado
 * (app.recuperacion.simulada=true, pensado para la demostracion local).
 */
public record RecuperacionResponse(
    String mensaje,
    String codigoSimulado
) {
}
