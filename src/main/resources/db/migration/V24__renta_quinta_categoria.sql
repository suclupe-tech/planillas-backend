-- Renta de quinta categoría: qué ingresos pagan impuesto y el concepto de la retención.
-- Paga quinta todo ingreso del trabajador salvo la CTS y las indemnizaciones laborales
-- (LIR art. 18 inc. c; SUNAT: la indemnización vacacional no está gravada).
ALTER TABLE concepto_planilla ADD COLUMN afecta_quinta BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE concepto_planilla SET afecta_quinta = TRUE
WHERE tipo = 'INGRESO'
  AND codigo NOT IN ('CTS', 'CTS_TRUNCA', 'INDEMNIZACION_VACACIONAL', 'INDEMNIZACION_DESPIDO');

INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES ('RENTA_QUINTA', 'Renta de 5ta categoría', 'Retención del impuesto a la renta de quinta categoría', 'DESCUENTO', NULL, FALSE, FALSE, FALSE);
