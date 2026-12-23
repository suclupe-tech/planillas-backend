-- Cambio de contraseña propio y obligatorio, e integridad de los datos de usuario.

-- true: el usuario debe cambiar su contraseña antes de usar el sistema
-- (la asignó otra persona: alta de usuario, alta de empresa o restablecimiento).
ALTER TABLE usuario ADD COLUMN debe_cambiar_password BOOLEAN NOT NULL DEFAULT FALSE;

-- Momento del último cambio: los tokens emitidos antes dejan de ser válidos.
ALTER TABLE usuario ADD COLUMN password_cambiado_at TIMESTAMP;

-- El email es la identidad para ingresar: se guarda siempre en minúsculas y sin espacios,
-- y no puede repetirse aunque cambien mayúsculas ("Ana@x.pe" = "ana@x.pe").
UPDATE usuario SET email = lower(btrim(email)) WHERE email <> lower(btrim(email));
CREATE UNIQUE INDEX ux_usuario_email_lower ON usuario (lower(email));
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_email_normalizado CHECK (email = lower(btrim(email)) AND email <> '');

ALTER TABLE usuario ADD CONSTRAINT ck_usuario_estado CHECK (estado IN ('ACTIVO', 'INACTIVO'));
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_nombres CHECK (btrim(nombres) <> '' AND btrim(apellidos) <> '');
