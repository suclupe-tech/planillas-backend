-- Indemnización por despido arbitrario (DS 003-97-TR arts. 34, 38 y 76; Ley MYPE).
-- No es remunerativa: no paga AFP/ONP ni EsSalud.
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('INDEMNIZACION_DESPIDO', 'Indemnización por despido arbitrario', 'Despido sin causa justa (DS 003-97-TR, arts. 38 y 76)', 'INGRESO', NULL, FALSE, FALSE, FALSE);

-- Fin del contrato a plazo fijo: la indemnización se calcula por los meses que faltaban.
ALTER TABLE liquidacion_cese ADD COLUMN fecha_fin_contrato DATE;
