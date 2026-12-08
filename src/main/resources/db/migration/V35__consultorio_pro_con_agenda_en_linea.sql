-- Consultorio Pro vuelve: el medico que trabaja solo con agenda en linea
-- (los pacientes se agendan y confirman solos). $50 al mes, 1 medico.
UPDATE planes
SET precio_mensual = 50.00,
    activo = true,
    incluye_agenda_en_linea = true,
    limite_doctores = 1,
    limite_usuarios = 2
WHERE codigo = 'CONSULTORIO_PRO';
