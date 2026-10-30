package com.goram.clinic.consulta.escriba;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/**
 * Lo que la IA devuelve al ordenar lo dicho en la consulta. Todo es texto y
 * "" significa "no se menciono": asi el esquema no obliga a inventar nada.
 */
public record NotaClinicaIa(
        @JsonPropertyDescription("Motivo de consulta breve, en palabras del paciente. \"\" si no se menciona.")
        String motivoConsulta,
        @JsonPropertyDescription("Historia de la enfermedad actual en estilo clinico, tercera persona: inicio, evolucion, sintomas asociados, tratamientos previos. Solo lo dicho. \"\" si no hay.")
        String historiaEnfermedad,
        @JsonPropertyDescription("Hallazgos del examen fisico que el medico describio en voz alta. \"\" si no describio examen.")
        String examenFisico,
        @JsonPropertyDescription("Signos vitales dichos con numero. Cada campo es solo el numero (ej. \"120\", \"36.8\") o \"\" si no se dijo.")
        Signos signos,
        @JsonPropertyDescription("Diagnosticos o impresiones que el MEDICO expreso. Vacio si no expreso ninguno.")
        List<Diagnostico> diagnosticos,
        @JsonPropertyDescription("Medicamentos que el MEDICO indico en esta consulta. Vacio si no receto.")
        List<Medicamento> medicamentos,
        @JsonPropertyDescription("Indicaciones al paciente: dieta, reposo, signos de alarma, examenes a realizar. \"\" si no hay.")
        String indicaciones,
        @JsonPropertyDescription("Dias hasta el proximo control si el medico lo dijo (ej. \"30\" para un mes). \"\" si no lo dijo.")
        String proximoControlDias,
        @JsonPropertyDescription("Avisos de seguridad para que el medico revise: alergia mencionada frente a un medicamento indicado, dosis que parecen inusuales, datos contradictorios. Vacio si no hay.")
        List<String> advertencias) {

    public record Signos(
            String presionSistolica,
            String presionDiastolica,
            String frecuenciaCardiaca,
            String frecuenciaRespiratoria,
            String temperatura,
            String saturacionO2,
            String pesoKg,
            String tallaCm,
            String glucosaMgDl) {
    }

    public record Diagnostico(
            @JsonPropertyDescription("Codigo CIE-10 solo si es claro (ej. \"E03.9\"); \"\" si hay duda.")
            String codigo,
            @JsonPropertyDescription("Descripcion del diagnostico en espanol.")
            String descripcion) {
    }

    public record Medicamento(
            @JsonPropertyDescription("Nombre y concentracion, ej. \"Levotiroxina 75 mcg tabletas\".")
            String medicamento,
            @JsonPropertyDescription("Cantidad por toma, ej. \"1 tableta\". \"\" si no se dijo.")
            String dosis,
            @JsonPropertyDescription("Ej. \"cada 8 horas\". \"\" si no se dijo.")
            String frecuencia,
            @JsonPropertyDescription("Ej. \"por 7 dias\" o \"uso continuo\". \"\" si no se dijo.")
            String duracion,
            @JsonPropertyDescription("Ej. \"en ayunas\". \"\" si no hay.")
            String indicaciones) {
    }
}
