-- Registro de vacaciones gozadas (DL 713, DS 012-92-TR).
-- Con esto el saldo (días ganados - gozados) se calcula solo y la planilla
-- mensual separa los días de vacaciones del sueldo.
CREATE TABLE vacacion (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT NOT NULL REFERENCES empresa (id),
    trabajador_id BIGINT NOT NULL REFERENCES trabajador (id),
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NOT NULL,
    dias INTEGER NOT NULL,
    observacion VARCHAR(250),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_vacacion_fechas CHECK (fecha_fin >= fecha_inicio),
    CONSTRAINT ck_vacacion_dias CHECK (dias > 0)
);

CREATE INDEX idx_vacacion_trabajador ON vacacion (trabajador_id, fecha_inicio);

-- Pago de los días de vacaciones dentro de la planilla mensual (remunerativo).
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('REMUNERACION_VACACIONAL', 'Remuneración vacacional', 'Pago de los días de vacaciones gozados en el mes (DL 713)', 'INGRESO', NULL, TRUE, TRUE, TRUE);
