package com.goram.clinic.usuario;

import java.util.UUID;

public record UsuarioResumen(
        UUID id, String nombre, String email, String rol, boolean activo, boolean atiendePacientes) {

    public static UsuarioResumen from(Usuario usuario) {
        return new UsuarioResumen(
                usuario.getId(), usuario.getNombre(), usuario.getEmail(), usuario.getRol().name(),
                usuario.isActivo(), usuario.isAtiendePacientes());
    }
}
