package com.goram.clinic.cita;

public enum EstadoCita {
    PROGRAMADA,
    CONFIRMADA,
    // el paciente llego y esta en sala de espera
    EN_ESPERA,
    // el medico abrio la consulta
    EN_CONSULTA,
    COMPLETADA,
    CANCELADA,
    NO_ASISTIO
}
