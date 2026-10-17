package com.goram.clinic.agenda;

import com.goram.clinic.common.ConflictException;

// Se puede agendar igual si el usuario lo confirma (una urgencia, un paciente
// que solo puede a esa hora): la interfaz pregunta y reenvia con la confirmacion.
public class FueraDeHorarioException extends ConflictException {

    public FueraDeHorarioException(String message) {
        super(message);
    }
}
