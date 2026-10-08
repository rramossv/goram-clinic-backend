-- Plan para doctores con consultorio propio: un solo medico que ademas es el
-- administrador, con espacio para una asistente. Incluye DTE (a diferencia de
-- Basico) porque el doctor independiente que factura es el cliente objetivo.
INSERT INTO planes (id, codigo, nombre, precio_mensual, incluye_facturacion_electronica, limite_usuarios, limite_pacientes) VALUES
    (gen_random_uuid(), 'CONSULTORIO', 'Consultorio', 35.00, true, 2, 1000);

-- Un ADMIN_CLINICA que tambien atiende pacientes (el doctor de un consultorio
-- individual, o el dueno-medico de una clinica). Se modela como indicador y no
-- como segundo rol para no tocar el modelo de un-rol-por-usuario del JWT.
-- Para usuarios con rol DOCTOR es redundante: siempre atienden.
ALTER TABLE usuarios ADD COLUMN atiende_pacientes BOOLEAN NOT NULL DEFAULT false;
-- usuarios tiene FORCE ROW LEVEL SECURITY: sin este bypass (local a la
-- transaccion de la migracion) el UPDATE no veria ninguna fila.
SELECT set_config('app.is_super_admin', 'true', true);
UPDATE usuarios SET atiende_pacientes = true WHERE rol = 'DOCTOR';

-- Modo de la interfaz, independiente del plan: un doctor solo puede estar en
-- Basico (sin DTE) o en Consultorio (con DTE) y ver la misma UI simplificada.
ALTER TABLE tenants ADD COLUMN tipo_practica VARCHAR(20) NOT NULL DEFAULT 'CLINICA';
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_tipo_practica CHECK (tipo_practica IN ('INDIVIDUAL', 'CLINICA'));
