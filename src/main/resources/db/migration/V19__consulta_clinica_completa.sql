-- Consulta clinica completa: motivo, signos vitales, diagnosticos CIE-10,
-- receta por lineas, indicaciones y proximo control. Las columnas de texto
-- de V5 (notas, diagnostico, receta) se conservan: notas = evolucion/examen,
-- diagnostico = impresion clinica libre, receta = recetas antiguas en texto.

-- consultas tiene RLS forzada: sin esto el UPDATE de abajo no toca filas.
SELECT set_config('app.is_super_admin', 'true', true);
ALTER TABLE consultas ADD COLUMN motivo_consulta TEXT;
ALTER TABLE consultas ADD COLUMN examen_fisico TEXT;
ALTER TABLE consultas ADD COLUMN presion_sistolica SMALLINT;
ALTER TABLE consultas ADD COLUMN presion_diastolica SMALLINT;
ALTER TABLE consultas ADD COLUMN frecuencia_cardiaca SMALLINT;
ALTER TABLE consultas ADD COLUMN frecuencia_respiratoria SMALLINT;
ALTER TABLE consultas ADD COLUMN temperatura NUMERIC(4,1);
ALTER TABLE consultas ADD COLUMN saturacion_o2 SMALLINT;
ALTER TABLE consultas ADD COLUMN peso_kg NUMERIC(5,2);
ALTER TABLE consultas ADD COLUMN talla_cm NUMERIC(5,1);
ALTER TABLE consultas ADD COLUMN glucosa_mg_dl SMALLINT;
-- [{"codigo":"J02.9","descripcion":"Faringitis aguda, no especificada"}]
ALTER TABLE consultas ADD COLUMN diagnosticos JSONB NOT NULL DEFAULT '[]'::jsonb;
-- [{"medicamento":"...","dosis":"...","frecuencia":"...","duracion":"...","indicaciones":"..."}]
ALTER TABLE consultas ADD COLUMN receta_items JSONB NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE consultas ADD COLUMN indicaciones TEXT;
ALTER TABLE consultas ADD COLUMN proximo_control DATE;
ALTER TABLE consultas ADD COLUMN actualizado_en TIMESTAMPTZ;

-- Codigo corto impreso en la receta (y en su QR) para que una farmacia
-- verifique que el documento existe. Se rellena para las consultas viejas.
ALTER TABLE consultas ADD COLUMN codigo_verificacion VARCHAR(12);
UPDATE consultas
   SET codigo_verificacion = upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 10))
 WHERE codigo_verificacion IS NULL;
ALTER TABLE consultas ALTER COLUMN codigo_verificacion SET NOT NULL;
CREATE UNIQUE INDEX uq_consultas_codigo_verificacion ON consultas(codigo_verificacion);

CREATE INDEX idx_consultas_creado_en ON consultas(tenant_id, creado_en DESC);

-- Datos que la ficha medica necesita a la vista.
ALTER TABLE pacientes ADD COLUMN tipo_sangre VARCHAR(3);
ALTER TABLE pacientes ADD COLUMN medicamentos_actuales TEXT;
ALTER TABLE pacientes ADD CONSTRAINT ck_pacientes_tipo_sangre
    CHECK (tipo_sangre IN ('O+', 'O-', 'A+', 'A-', 'B+', 'B-', 'AB+', 'AB-'));

-- Membrete profesional del medico: sale en recetas, constancias e
-- incapacidades. La firma es una imagen pequena (data URL) que el propio
-- medico sube; no es una firma electronica con validez legal.
ALTER TABLE usuarios ADD COLUMN especialidad VARCHAR(120);
ALTER TABLE usuarios ADD COLUMN jvpm VARCHAR(20);
ALTER TABLE usuarios ADD COLUMN firma_imagen TEXT;

-- Logo de la clinica para el membrete de los documentos impresos.
ALTER TABLE tenants ADD COLUMN logo_imagen TEXT;

-- Plantillas de consulta: un medico guarda una consulta tipica (control de
-- hipertension, infeccion respiratoria...) y la reutiliza con un clic.
CREATE TABLE plantillas_consulta (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenants(id),
    nombre      VARCHAR(120) NOT NULL,
    datos       JSONB NOT NULL,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_plantillas_consulta_tenant_id ON plantillas_consulta(tenant_id);

ALTER TABLE plantillas_consulta ENABLE ROW LEVEL SECURITY;
ALTER TABLE plantillas_consulta FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_plantillas_consulta ON plantillas_consulta
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
