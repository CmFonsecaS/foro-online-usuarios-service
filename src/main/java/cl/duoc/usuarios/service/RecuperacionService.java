package cl.duoc.usuarios.service;

import cl.duoc.usuarios.dto.RecuperacionResponse;
import cl.duoc.usuarios.dto.RestablecerPasswordRequest;

public interface RecuperacionService {

    RecuperacionResponse solicitarCodigo(String email);

    void restablecerPassword(RestablecerPasswordRequest request);
}
