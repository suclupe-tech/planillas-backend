-- Gratificaciones de julio y diciembre (Ley 27735) y bonificación extraordinaria (Ley 30334).
--
-- Ambos conceptos son INGRESO pero no pagan AFP/ONP ni EsSalud (Ley 30334),
-- por eso afecta_afp_onp y afecta_essalud van en FALSE.
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('GRATIFICACION', 'Gratificación', 'Gratificación legal de julio o diciembre (Ley 27735)', 'INGRESO', NULL, TRUE, FALSE, FALSE),
('BONIFICACION_EXTRAORDINARIA', 'Bonificación extraordinaria', 'Equivale al aporte a EsSalud que no se descuenta de la gratificación (Ley 30334)', 'INGRESO', NULL, FALSE, FALSE, FALSE);

-- Porcentaje de la gratificación que se paga como bonificación extraordinaria.
-- 9 % = tasa de EsSalud. Si el trabajador tiene EPS es 6.75 % (aún no soportado).
INSERT INTO parametro_legal (codigo, valor, vigente_desde, fuente, verificado, observacion) VALUES
('BONIFICACION_EXTRAORDINARIA_PORCENTAJE', 9.00, '2015-01-01', 'Ley 30334', FALSE, 'Con EPS: 6.75 %');
