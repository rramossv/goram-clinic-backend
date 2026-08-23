ALTER TABLE usuarios ADD COLUMN password_reset_token VARCHAR(255);
ALTER TABLE usuarios ADD COLUMN password_reset_expira_en TIMESTAMPTZ;

-- Unico solo entre valores no nulos: varios usuarios pueden tener el campo
-- en NULL (sin solicitud activa) sin chocar entre si.
CREATE UNIQUE INDEX idx_usuarios_password_reset_token ON usuarios(password_reset_token)
    WHERE password_reset_token IS NOT NULL;
