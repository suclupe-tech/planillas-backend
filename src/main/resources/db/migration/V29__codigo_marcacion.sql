-- Código con el que el trabajador marca en el reloj biométrico (en ZKBio Zlink: "ID de persona").
-- Opcional y único dentro de cada empresa.
ALTER TABLE trabajador ADD COLUMN codigo_marcacion VARCHAR(20);
CREATE UNIQUE INDEX uk_trabajador_empresa_codigo_marcacion
    ON trabajador (empresa_id, codigo_marcacion)
    WHERE codigo_marcacion IS NOT NULL;
