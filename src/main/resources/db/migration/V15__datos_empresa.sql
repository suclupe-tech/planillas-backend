-- Datos adicionales de la empresa para la pantalla de configuración y las boletas.
ALTER TABLE empresa
    ADD COLUMN representante_legal VARCHAR(150),
    ADD COLUMN representante_tipo_documento VARCHAR(20),
    ADD COLUMN representante_numero_documento VARCHAR(20),
    -- Logo como data URL (data:image/png;base64,...). Pequeño: se limita a ~200 KB en la API.
    ADD COLUMN logo TEXT;
