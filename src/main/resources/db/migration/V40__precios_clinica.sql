-- Precios nuevos de los planes de clinica (21 dic 2026). No toca precio_especial.
UPDATE planes SET precio_mensual = 75.00 WHERE codigo = 'CLINICA';
UPDATE planes SET precio_mensual = 100.00 WHERE codigo = 'CLINICA_PLUS';
