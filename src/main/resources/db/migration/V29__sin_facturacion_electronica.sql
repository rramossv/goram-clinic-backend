-- GoRam Clinic deja de ofrecer facturacion electronica (DTE). Ningun plan la
-- incluye y Consultorio Pro ($40), que solo se diferenciaba por el DTE, deja
-- de venderse. Las clinicas que lo tenian pasan a Consultorio ($30).
UPDATE planes SET incluye_facturacion_electronica = false;

-- suscripciones tiene FORCE ROW LEVEL SECURITY (ver V14)
SELECT set_config('app.is_super_admin', 'true', true);

UPDATE suscripciones
SET plan_id = (SELECT id FROM planes WHERE codigo = 'CONSULTORIO')
WHERE plan_id = (SELECT id FROM planes WHERE codigo = 'CONSULTORIO_PRO')
  AND EXISTS (SELECT 1 FROM planes WHERE codigo = 'CONSULTORIO');

UPDATE planes SET activo = false WHERE codigo = 'CONSULTORIO_PRO';
