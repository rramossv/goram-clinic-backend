package com.goram.clinic.consulta;

import java.time.Instant;
import java.util.UUID;

public record NotaAclaratoriaResponse(UUID id, String texto, String autorNombre, Instant creadaEn) {

    static NotaAclaratoriaResponse from(NotaAclaratoria n) {
        return new NotaAclaratoriaResponse(n.getId(), n.getTexto(), n.getAutor().getNombre(), n.getCreadaEn());
    }
}
