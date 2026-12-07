package com.goram.clinic.consulta;

import java.time.Instant;
import java.util.List;

// Lo que ve cualquiera que escanee el QR de una receta: suficiente para que
// una farmacia confirme que el documento es autentico y no fue alterado, sin
// exponer el nombre del paciente ni sus notas clinicas.
public record VerificacionRecetaResponse(
        String codigo,
        Instant emitidaEn,
        String clinicaNombre,
        String doctorNombre,
        String doctorEspecialidad,
        String doctorJvpm,
        String pacienteIniciales,
        List<RecetaItem> medicamentos,
        String pais) {
}
