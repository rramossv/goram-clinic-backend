-- Embudo del registro (campana de anuncios): cada paso del formulario y cada
-- intento fallido, para saber en que paso se va la gente. No pertenece a
-- ninguna clinica (la mayoria aun no existe): solo lo ve el SUPER_ADMIN, sin
-- RLS. Nunca guarda la contrasena ni el correo: solo paso, tipo de error,
-- campo, UTM y tipo de dispositivo.
CREATE TABLE registro_eventos (
    id          BIGSERIAL PRIMARY KEY,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- id al azar de la visita al formulario (une los pasos de una misma persona)
    intento     VARCHAR(64),
    -- ABRIO, EMPEZO, ENVIO, ERROR, ERROR_CLIENTE, ERROR_RED, COMPLETO
    paso        VARCHAR(20)  NOT NULL,
    tipo_error  VARCHAR(40),
    campo       VARCHAR(40),
    origen      VARCHAR(500),
    -- instagram, facebook, android, iphone, escritorio
    dispositivo VARCHAR(20),
    prueba      BOOLEAN NOT NULL DEFAULT FALSE,
    tenant_id   UUID
);

CREATE INDEX registro_eventos_creado_en_idx ON registro_eventos (creado_en);
