-- Wompi El Salvador cobra con enlaces de pago: el pago nace PENDIENTE con su
-- enlace y pasa a EXITOSO cuando Wompi confirma (webhook o regreso firmado).
ALTER TABLE pagos DROP CONSTRAINT ck_pagos_estado;
ALTER TABLE pagos ADD CONSTRAINT ck_pagos_estado CHECK (estado IN ('EXITOSO', 'FALLIDO', 'PENDIENTE'));
ALTER TABLE pagos ADD COLUMN enlace_id VARCHAR(100);
ALTER TABLE pagos ADD COLUMN enlace_url VARCHAR(500);
ALTER TABLE pagos ADD COLUMN confirmado_en TIMESTAMPTZ;

-- una transaccion de Wompi confirma un solo pago, nunca dos
CREATE UNIQUE INDEX ux_pagos_transaccion_wompi ON pagos (referencia_pasarela) WHERE metodo = 'WOMPI' AND estado = 'EXITOSO';

-- Precio especial por clinica (amigos, convenios): reemplaza al precio del
-- plan mientras no se cambie de plan. NULL = precio normal.
ALTER TABLE tenants ADD COLUMN precio_especial NUMERIC(10, 2)
    CONSTRAINT ck_tenants_precio_especial CHECK (precio_especial IS NULL OR precio_especial >= 0);
