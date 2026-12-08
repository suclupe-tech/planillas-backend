-- Horas extra (DS 007-2002-TR, art. 10; DS 008-2002-TR).
-- Valor hora = remuneración mensual / 30 / jornada diaria.
-- Por día: las 2 primeras horas extra se pagan con 25 % de sobretasa
-- y desde la tercera con 35 %. Se pagan desde el registro de asistencia.
INSERT INTO parametro_legal (codigo, valor, vigente_desde, fuente, verificado, observacion) VALUES
('HORAS_EXTRA_SOBRETASA_PRIMER_TRAMO', 25.00, '2002-07-04', 'DS 007-2002-TR, art. 10', FALSE, 'Sobretasa mínima de las 2 primeras horas extra del día'),
('HORAS_EXTRA_SOBRETASA_SEGUNDO_TRAMO', 35.00, '2002-07-04', 'DS 007-2002-TR, art. 10', FALSE, 'Sobretasa mínima desde la tercera hora extra del día'),
('HORAS_EXTRA_HORAS_PRIMER_TRAMO', 2.00, '2002-07-04', 'DS 007-2002-TR, art. 10', FALSE, NULL),
('JORNADA_DIARIA_HORAS', 8.00, '2002-07-04', 'Constitución, art. 25', FALSE, 'Jornada ordinaria máxima diaria');
