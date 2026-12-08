-- Compensación por tiempo de servicios (TUO DL 650, DS 001-97-TR).
-- Se deposita en la cuenta CTS del trabajador: no paga AFP/ONP ni EsSalud.
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('CTS', 'CTS', 'Compensación por tiempo de servicios, depósito semestral (DL 650)', 'INGRESO', NULL, FALSE, FALSE, FALSE);
