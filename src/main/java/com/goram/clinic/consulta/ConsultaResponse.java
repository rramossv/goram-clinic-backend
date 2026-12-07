package com.goram.clinic.consulta;

import com.goram.clinic.cita.Cita;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ConsultaResponse(
        UUID id,
        UUID citaId,
        Instant citaFechaHora,
        UUID pacienteId,
        String pacienteNombre,
        UUID doctorId,
        String doctorNombre,
        String motivoConsulta,
        String notas,
        String examenFisico,
        Short presionSistolica,
        Short presionDiastolica,
        Short frecuenciaCardiaca,
        Short frecuenciaRespiratoria,
        BigDecimal temperatura,
        Short saturacionO2,
        BigDecimal pesoKg,
        BigDecimal tallaCm,
        Short glucosaMgDl,
        List<DiagnosticoItem> diagnosticos,
        String diagnostico,
        List<RecetaItem> recetaItems,
        String receta,
        String indicaciones,
        LocalDate proximoControl,
        String codigoVerificacion,
        Instant creadoEn,
        Instant actualizadoEn,
        String pronostico,
        Instant firmadaEn,
        List<NotaAclaratoriaResponse> aclaraciones) {

    public static ConsultaResponse from(Consulta consulta) {
        return from(consulta, List.of());
    }

    public static ConsultaResponse from(Consulta consulta, List<NotaAclaratoriaResponse> aclaraciones) {
        Cita cita = consulta.getCita();
        return new ConsultaResponse(
                consulta.getId(),
                cita.getId(),
                cita.getFechaHora(),
                cita.getPaciente().getId(),
                cita.getPaciente().getNombre(),
                cita.getDoctor().getId(),
                cita.getDoctor().getNombre(),
                consulta.getMotivoConsulta(),
                consulta.getNotas(),
                consulta.getExamenFisico(),
                consulta.getPresionSistolica(),
                consulta.getPresionDiastolica(),
                consulta.getFrecuenciaCardiaca(),
                consulta.getFrecuenciaRespiratoria(),
                consulta.getTemperatura(),
                consulta.getSaturacionO2(),
                consulta.getPesoKg(),
                consulta.getTallaCm(),
                consulta.getGlucosaMgDl(),
                consulta.getDiagnosticos(),
                consulta.getDiagnostico(),
                consulta.getRecetaItems(),
                consulta.getReceta(),
                consulta.getIndicaciones(),
                consulta.getProximoControl(),
                consulta.getCodigoVerificacion(),
                consulta.getCreadoEn(),
                consulta.getActualizadoEn(),
                consulta.getPronostico(),
                consulta.getFirmadaEn(),
                aclaraciones);
    }
}
