-- Avisos de vencimiento enviados por correo: uno por empresa, tipo y fecha "pagado hasta".
-- Así cada aviso sale una sola vez aunque el servidor se reinicie o se duerma.
CREATE TABLE aviso_suscripcion (
    id           BIGSERIAL PRIMARY KEY,
    empresa_id   BIGINT      NOT NULL REFERENCES empresa (id) ON DELETE CASCADE,
    tipo         VARCHAR(20) NOT NULL,
    pagado_hasta DATE        NOT NULL,
    enviado_at   TIMESTAMP   NOT NULL DEFAULT now(),
    CONSTRAINT uk_aviso_suscripcion UNIQUE (empresa_id, tipo, pagado_hasta)
);
