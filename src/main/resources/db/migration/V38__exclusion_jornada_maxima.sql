-- Trabajadores no comprendidos en la jornada máxima: no generan horas extra.
-- D.S. 007-2002-TR, art. 5 (dirección, sin fiscalización inmediata, intermitentes) y
-- D.S. 008-2002-TR, art. 11 (confianza sin control efectivo del tiempo de trabajo).
ALTER TABLE trabajador ADD COLUMN exclusion_jornada VARCHAR(25);
ALTER TABLE trabajador ADD CONSTRAINT ck_trabajador_exclusion_jornada
    CHECK (exclusion_jornada IN ('DIRECCION', 'CONFIANZA', 'SIN_FISCALIZACION', 'INTERMITENTE'));
