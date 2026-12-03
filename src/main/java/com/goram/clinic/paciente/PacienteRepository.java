package com.goram.clinic.paciente;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PacienteRepository extends JpaRepository<Paciente, UUID> {

    List<Paciente> findAllByOrderByNombreAsc();

    long countByActivoTrue();

    // agenda en linea: el mismo paciente si coincide el nombre y el correo o el telefono
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM pacientes WHERE activo "
            + "AND lower(trim(nombre)) = lower(trim(:nombre)) "
            + "AND (lower(email) = lower(:email) OR regexp_replace(coalesce(telefono, ''), '[^0-9]', '', 'g') = :digitos) "
            + "ORDER BY creado_en LIMIT 1", nativeQuery = true)
    java.util.Optional<Paciente> buscarParaAgendaEnLinea(String nombre, String email, String digitos);
}
