-- Acuerdo escrito para acumular el descanso de un año de servicio con el del siguiente (DL 713, art. 18).
CREATE TABLE acumulacion_vacaciones (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT NOT NULL REFERENCES empresa (id),
    trabajador_id BIGINT NOT NULL REFERENCES trabajador (id),
    anio_servicio INTEGER NOT NULL,
    fecha_acuerdo DATE NOT NULL,
    observacion VARCHAR(250),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_acumulacion_anio CHECK (anio_servicio > 0),
    CONSTRAINT ux_acumulacion_trabajador_anio UNIQUE (trabajador_id, anio_servicio)
);
