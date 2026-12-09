-- Remuneraciones variables (horas extra, comisiones, bonificaciones): entran a la base de
-- CTS, gratificación, vacaciones e indemnizaciones si se pagaron en 3 o más meses de los
-- últimos 6 (o del semestre); se promedian: suma ÷ 6.
ALTER TABLE concepto_planilla ADD COLUMN es_variable BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE concepto_planilla SET es_variable = TRUE WHERE codigo IN ('HORAS_EXTRA', 'BONIFICACION');

INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud, es_variable)
VALUES
('COMISION', 'Comisiones', 'Comisiones por ventas u objetivos (remuneración variable)', 'INGRESO', NULL, TRUE, TRUE, TRUE, TRUE);
