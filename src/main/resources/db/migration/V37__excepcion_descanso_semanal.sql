-- Trabajadores a quienes no se les exige el descanso sustitutorio ni el pago por descanso semanal
-- trabajado (D.S. 012-92-TR, art. 5). No alcanza a los feriados (art. 9 del D.Leg. 713).
ALTER TABLE trabajador ADD COLUMN excepcion_descanso VARCHAR(25);
ALTER TABLE trabajador ADD CONSTRAINT ck_trabajador_excepcion_descanso
    CHECK (excepcion_descanso IN ('FAMILIAR', 'DIRECCION', 'SIN_FISCALIZACION', 'PARTICIPACION_TARIFA'));
