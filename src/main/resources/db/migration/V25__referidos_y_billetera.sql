-- Programa de referidos: cada clinica tiene un codigo para invitar; cuando una
-- clinica invitada paga su primer mes, la que invito recibe saldo en su
-- billetera, que se descuenta solo de sus siguientes cobros. El saldo no se
-- retira en efectivo.

ALTER TABLE tenants ADD COLUMN codigo_referido VARCHAR(12);
UPDATE tenants SET codigo_referido = upper(substr(md5(id::text || random()::text), 1, 6));
ALTER TABLE tenants ALTER COLUMN codigo_referido SET NOT NULL;
ALTER TABLE tenants ADD CONSTRAINT uq_tenants_codigo_referido UNIQUE (codigo_referido);

ALTER TABLE tenants ADD COLUMN referido_por UUID REFERENCES tenants(id);
-- lo que gana esta clinica por cada invitada que paga; GoRam lo ajusta por clinica
ALTER TABLE tenants ADD COLUMN premio_referido NUMERIC(10, 2) NOT NULL DEFAULT 3.00 CHECK (premio_referido >= 0);

-- parte del cobro que salio de la billetera (pagos.monto es lo cobrado a la tarjeta)
ALTER TABLE pagos ADD COLUMN cubierto_billetera NUMERIC(10, 2) NOT NULL DEFAULT 0;

-- una fila por clinica invitada, visible para la clinica que invito
CREATE TABLE referidos (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    referido_tenant_id  UUID NOT NULL UNIQUE REFERENCES tenants(id),
    nombre_clinica      VARCHAR(255) NOT NULL,
    creado_en           TIMESTAMPTZ NOT NULL DEFAULT now(),
    premiado_en         TIMESTAMPTZ,
    monto_premio        NUMERIC(10, 2)
);
CREATE INDEX idx_referidos_tenant ON referidos(tenant_id, creado_en DESC);

-- el saldo es la suma de los movimientos: no hay un total aparte que se desfase
CREATE TABLE movimientos_billetera (
    id           BIGSERIAL PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenants(id),
    monto        NUMERIC(10, 2) NOT NULL,
    tipo         VARCHAR(20) NOT NULL,
    descripcion  VARCHAR(255) NOT NULL,
    pago_id      UUID REFERENCES pagos(id),
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_movimientos_billetera_tenant ON movimientos_billetera(tenant_id, creado_en DESC);

ALTER TABLE referidos ENABLE ROW LEVEL SECURITY;
ALTER TABLE referidos FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_referidos ON referidos
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE movimientos_billetera ENABLE ROW LEVEL SECURITY;
ALTER TABLE movimientos_billetera FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_movimientos_billetera ON movimientos_billetera
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

-- Premia a quien invito a p_referido, una sola vez. Se llama dentro de la
-- transaccion del pago de la clinica invitada, cuyo contexto RLS no ve filas de
-- la clinica que invito; por eso eleva el contexto solo durante esta funcion y
-- lo restaura al salir. Devuelve el monto acreditado o NULL si no corresponde.
CREATE FUNCTION acreditar_referido(p_referido UUID, p_pago UUID) RETURNS NUMERIC
LANGUAGE plpgsql AS $$
DECLARE
    v_previo  TEXT := coalesce(current_setting('app.is_super_admin', true), 'false');
    v_ref     referidos%ROWTYPE;
    v_monto   NUMERIC(10, 2);
    v_hay     BOOLEAN;
BEGIN
    PERFORM set_config('app.is_super_admin', 'true', true);

    SELECT * INTO v_ref FROM referidos
     WHERE referido_tenant_id = p_referido AND premiado_en IS NULL
     FOR UPDATE;
    v_hay := FOUND;

    IF v_hay THEN
        SELECT premio_referido INTO v_monto FROM tenants WHERE id = v_ref.tenant_id;
        UPDATE referidos SET premiado_en = now(), monto_premio = v_monto WHERE id = v_ref.id;
        IF v_monto > 0 THEN
            INSERT INTO movimientos_billetera (tenant_id, monto, tipo, descripcion, pago_id)
            VALUES (v_ref.tenant_id, v_monto, 'PREMIO_REFERIDO', v_ref.nombre_clinica || ' se suscribió con su enlace', p_pago);
        END IF;
    END IF;

    PERFORM set_config('app.is_super_admin', v_previo, true);
    RETURN CASE WHEN v_hay THEN v_monto END;
EXCEPTION WHEN OTHERS THEN
    PERFORM set_config('app.is_super_admin', v_previo, true);
    RAISE;
END $$;

-- el historial de la billetera solo se agrega, igual que la auditoria
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'goram_app') THEN
        REVOKE UPDATE, DELETE, TRUNCATE ON movimientos_billetera FROM goram_app;
        GRANT SELECT, INSERT ON movimientos_billetera TO goram_app;
        GRANT USAGE, SELECT ON SEQUENCE movimientos_billetera_id_seq TO goram_app;
        GRANT SELECT, INSERT, UPDATE, DELETE ON referidos TO goram_app;
        GRANT EXECUTE ON FUNCTION acreditar_referido(UUID, UUID) TO goram_app;
    END IF;
END $$;
