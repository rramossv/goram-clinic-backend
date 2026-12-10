package com.goram.clinic.expediente;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ArchivoPacienteRepository extends JpaRepository<ArchivoPaciente, UUID> {

    /** Datos del archivo sin el contenido, para la lista. */
    interface Resumen {
        UUID getId();

        String getDescripcion();

        String getNombreArchivo();

        String getTipoContenido();

        Integer getTamanoBytes();

        Instant getCreadoEn();

        String getSubidoPorNombre();
    }

    @Query("""
            select a.id as id, a.descripcion as descripcion, a.nombreArchivo as nombreArchivo,
                   a.tipoContenido as tipoContenido, a.tamanoBytes as tamanoBytes, a.creadoEn as creadoEn,
                   (select u.nombre from Usuario u where u.id = a.subidoPor) as subidoPorNombre
            from ArchivoPaciente a where a.paciente.id = :pacienteId order by a.creadoEn desc""")
    List<Resumen> resumenes(UUID pacienteId);

    long countByPacienteId(UUID pacienteId);
}
