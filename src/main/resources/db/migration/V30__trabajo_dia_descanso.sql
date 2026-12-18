-- Trabajo en día de descanso (D.Leg. 713, art. 3): si no se compensa con otro día de descanso
-- en la semana, se paga con una sobretasa del 100 %. No es sobretiempo: va separado de las horas extra.
ALTER TABLE asistencias ADD COLUMN horas_descanso NUMERIC(5,2) NOT NULL DEFAULT 0;

INSERT INTO parametro_legal (codigo, valor, vigente_desde, fuente, verificado, observacion) VALUES
('DESCANSO_SOBRETASA', 100.00, '1991-11-08', 'D.Leg. 713, art. 3', FALSE,
 'Sobretasa por trabajar el día de descanso sin descanso sustitutorio');

INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp,
                               afecta_essalud, es_variable, afecta_quinta, codigo_plame)
VALUES ('TRABAJO_DESCANSO', 'Trabajo en día de descanso',
        'Horas trabajadas en el día de descanso semanal, con sobretasa del 100 %', 'INGRESO', NULL,
        TRUE, TRUE, TRUE, TRUE, TRUE, '0107');
