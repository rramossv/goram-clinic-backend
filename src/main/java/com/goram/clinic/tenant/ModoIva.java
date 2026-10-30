package com.goram.clinic.tenant;

/** Como cobra IVA la clinica (ver V23). */
public enum ModoIva {
    /** El precio de lista ya trae el 13 %: el paciente paga exactamente el precio. */
    INCLUIDO,
    /** El 13 % se suma al precio de lista. */
    AGREGADO,
    /** La clinica no esta inscrita en IVA. */
    NO_APLICA
}
