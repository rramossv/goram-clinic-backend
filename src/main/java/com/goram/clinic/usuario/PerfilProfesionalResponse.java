package com.goram.clinic.usuario;

import java.util.UUID;

// Lo que va en el membrete de recetas, constancias e incapacidades.
public record PerfilProfesionalResponse(
        UUID usuarioId,
        String nombre,
        String especialidad,
        String jvpm,
        String firmaImagen,
        String selloImagen,
        String institucionTitulo,
        String cedulaEspecialidad) {

    public static PerfilProfesionalResponse from(Usuario usuario) {
        return new PerfilProfesionalResponse(
                usuario.getId(),
                usuario.getNombre(),
                usuario.getEspecialidad(),
                usuario.getJvpm(),
                usuario.getFirmaImagen(),
                usuario.getSelloImagen(),
                usuario.getInstitucionTitulo(),
                usuario.getCedulaEspecialidad());
    }
}
