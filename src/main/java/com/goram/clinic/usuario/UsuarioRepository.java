package com.goram.clinic.usuario;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<Usuario> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByActivoTrue();

    long countByActivoTrueAndAtiendePacientesTrue();

    Optional<Usuario> findByPasswordResetToken(String passwordResetToken);

    java.util.List<Usuario> findByTenant_IdAndRolAndActivoTrue(UUID tenantId, Rol rol);

    java.util.List<Usuario> findByTenant_IdAndActivoTrueOrderByNombreAsc(UUID tenantId);
}
