-- Como cobra IVA cada clinica:
--   INCLUIDO  el precio de lista ya trae el 13 % (lo normal con pacientes particulares)
--   AGREGADO  el 13 % se suma al precio de lista
--   NO_APLICA la clinica no esta inscrita en IVA: no se cobra
-- Las facturas guardan el modo con que se calcularon para reimprimirlas igual.
-- Nota: la rama "laboratorio" trae su propia V23; al unirla se renumera a V24.
ALTER TABLE tenants ADD COLUMN modo_iva VARCHAR(20) NOT NULL DEFAULT 'INCLUIDO'
    CONSTRAINT ck_tenants_modo_iva CHECK (modo_iva IN ('INCLUIDO', 'AGREGADO', 'NO_APLICA'));

-- las facturas existentes se calcularon sumando el IVA
ALTER TABLE facturas ADD COLUMN modo_iva VARCHAR(20) NOT NULL DEFAULT 'AGREGADO'
    CONSTRAINT ck_facturas_modo_iva CHECK (modo_iva IN ('INCLUIDO', 'AGREGADO', 'NO_APLICA'));
