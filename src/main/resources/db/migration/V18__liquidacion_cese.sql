-- Liquidación de beneficios sociales por cese.
--
-- Cada liquidación es un periodo de planilla de tipo LIQUIDACION de un solo trabajador
-- (así reutiliza boleta, PDF, cierre y auditoría). Por eso periodo_planilla guarda el trabajador
-- y la regla de unicidad lo incluye.

ALTER TABLE periodo_planilla ADD COLUMN trabajador_id BIGINT;
ALTER TABLE periodo_planilla
    ADD CONSTRAINT fk_periodo_planilla_trabajador FOREIGN KEY (trabajador_id) REFERENCES trabajador (id);

ALTER TABLE periodo_planilla DROP CONSTRAINT uk_periodo_planilla_empresa_fechas;
CREATE UNIQUE INDEX uk_periodo_planilla_empresa_fechas
    ON periodo_planilla (empresa_id, tipo, fecha_inicio, fecha_fin, COALESCE(trabajador_id, 0));

ALTER TABLE trabajador ADD COLUMN motivo_cese VARCHAR(40);

-- Datos que se ingresan al liquidar y no salen de otro lado.
CREATE TABLE liquidacion_cese (
    id BIGSERIAL PRIMARY KEY,
    periodo_planilla_id BIGINT NOT NULL UNIQUE REFERENCES periodo_planilla (id),
    -- Sin UNIQUE: un trabajador recontratado puede cesar otra vez.
    trabajador_id BIGINT NOT NULL REFERENCES trabajador (id),
    fecha_cese DATE NOT NULL,
    motivo_cese VARCHAR(40) NOT NULL,
    dias_vacaciones_pendientes NUMERIC(6,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_liquidacion_dias_vacaciones CHECK (dias_vacaciones_pendientes >= 0)
);

-- Conceptos truncos. Las vacaciones son remunerativas: pagan AFP/ONP y EsSalud.
-- CTS y gratificación truncas no (DL 650, Ley 27735 / 30334).
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('CTS_TRUNCA', 'CTS trunca', 'CTS del semestre en curso al cese (DL 650)', 'INGRESO', NULL, FALSE, FALSE, FALSE),
('GRATIFICACION_TRUNCA', 'Gratificación trunca', 'Gratificación proporcional del semestre en curso al cese (Ley 27735)', 'INGRESO', NULL, TRUE, FALSE, FALSE),
('VACACIONES_TRUNCAS', 'Vacaciones truncas', 'Vacaciones proporcionales al récord incompleto (DL 713)', 'INGRESO', NULL, TRUE, TRUE, TRUE),
('VACACIONES_NO_GOZADAS', 'Vacaciones no gozadas', 'Días de vacaciones ganados y no gozados al cese (DL 713)', 'INGRESO', NULL, TRUE, TRUE, TRUE);
