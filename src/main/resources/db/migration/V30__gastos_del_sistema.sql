-- Gastos de operar GoRam Clinic (servidor, dominio, etc.) para que el panel
-- del dueno muestre ingresos, gastos y ganancia del mes. No pertenece a
-- ninguna clinica: solo lo ve el SUPER_ADMIN, sin RLS.
CREATE TABLE gastos_sistema (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    concepto   VARCHAR(120)  NOT NULL,
    monto      NUMERIC(10,2) NOT NULL CHECK (monto >= 0),
    frecuencia VARCHAR(10)   NOT NULL CHECK (frecuencia IN ('MENSUAL', 'ANUAL')),
    creado_en  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

INSERT INTO gastos_sistema (concepto, monto, frecuencia) VALUES
    ('Servidor DigitalOcean', 14.40, 'MENSUAL'),
    ('Dominio goramsv.com', 10.00, 'ANUAL');
