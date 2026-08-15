-- Planes NO llevan tenant_id: es catalogo compartido del SaaS, no dato de una
-- clinica especifica. Sin RLS a proposito.
CREATE TABLE planes (
    id                                UUID PRIMARY KEY,
    codigo                            VARCHAR(30) NOT NULL,
    nombre                            VARCHAR(100) NOT NULL,
    precio_mensual                    NUMERIC(10,2) NOT NULL,
    incluye_facturacion_electronica   BOOLEAN NOT NULL DEFAULT false,
    limite_usuarios                   INTEGER,
    limite_pacientes                  INTEGER,
    activo                            BOOLEAN NOT NULL DEFAULT true,
    creado_en                         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_planes_codigo UNIQUE (codigo),
    CONSTRAINT ck_planes_precio CHECK (precio_mensual >= 0)
);

-- limite_usuarios / limite_pacientes en NULL = sin limite (plan Clinica).
-- Nota: estos limites se guardan pero todavia no se HACEN CUMPLIR en el resto
-- del sistema (no se pidio en esta fase); es un campo informativo por ahora.
INSERT INTO planes (id, codigo, nombre, precio_mensual, incluye_facturacion_electronica, limite_usuarios, limite_pacientes) VALUES
    (gen_random_uuid(), 'BASICO', 'Basico', 25.00, false, 3, 500),
    (gen_random_uuid(), 'PROFESIONAL', 'Profesional', 45.00, true, 8, 2000),
    (gen_random_uuid(), 'CLINICA', 'Clinica', 75.00, true, NULL, NULL);
