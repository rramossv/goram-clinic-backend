-- Nueva estructura de planes por tipo de practica (no por tamano):
--   Consultorio      $30  1 doctor, sin DTE
--   Consultorio Pro  $40  1 doctor, con DTE
--   Clinica          $50  hasta 5 doctores, con DTE
--   Clinica Plus     $80  sin limites, con DTE
-- Lo que diferencia los planes es cuantos MEDICOS atienden y si hay DTE; el
-- limite de pacientes se quita en todos (castigaba al que crece).

ALTER TABLE planes ADD COLUMN limite_doctores INTEGER;

-- Basico y Profesional se desactivan (no se borran): dejan de ofrecerse pero
-- las suscripciones que los referencian siguen siendo validas.
UPDATE planes SET activo = false WHERE codigo IN ('BASICO', 'PROFESIONAL');

UPDATE planes SET precio_mensual = 30.00, incluye_facturacion_electronica = false,
    limite_usuarios = 2, limite_pacientes = NULL, limite_doctores = 1
WHERE codigo = 'CONSULTORIO';

UPDATE planes SET nombre = 'Clinica', precio_mensual = 50.00, incluye_facturacion_electronica = true,
    limite_usuarios = 10, limite_pacientes = NULL, limite_doctores = 5
WHERE codigo = 'CLINICA';

INSERT INTO planes (id, codigo, nombre, precio_mensual, incluye_facturacion_electronica, limite_usuarios, limite_pacientes, limite_doctores) VALUES
    (gen_random_uuid(), 'CONSULTORIO_PRO', 'Consultorio Pro', 40.00, true, 2, NULL, 1),
    (gen_random_uuid(), 'CLINICA_PLUS', 'Clinica Plus', 80.00, true, NULL, NULL, NULL);
