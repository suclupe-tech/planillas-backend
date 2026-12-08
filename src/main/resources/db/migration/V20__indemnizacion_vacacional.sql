-- Indemnización vacacional (DL 713, art. 23): una remuneración por las vacaciones
-- no gozadas dentro del año siguiente a su adquisición. No es remunerativa:
-- no paga AFP/ONP ni EsSalud.
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('INDEMNIZACION_VACACIONAL', 'Indemnización vacacional', 'Vacaciones no gozadas dentro del plazo legal (DL 713, art. 23)', 'INGRESO', NULL, FALSE, FALSE, FALSE);
