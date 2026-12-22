-- Si el trabajador recibe otro día libre a cambio (descanso sustitutorio) por trabajar su día de
-- descanso o un feriado, no corresponde la sobretasa del 100 % (D.Leg. 713, arts. 3 y 9).
ALTER TABLE asistencias ADD COLUMN fecha_descanso_sustitutorio DATE;
