package com.goram.clinic.usuario;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByActivoTrue();

    Optional<Usuario> findByPasswordResetToken(String passwordResetToken);
}
