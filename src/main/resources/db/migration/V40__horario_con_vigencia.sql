-- Historial del horario: cada cambio es una versión nueva que rige desde una fecha. Las asistencias se
-- calculan con la versión vigente en su fecha, así editar una asistencia antigua no usa el horario de hoy.
-- Los horarios ya guardados rigen "desde el inicio" (2000-01-01). Sin ninguna versión para una fecha se usa
-- el horario por defecto: lunes a sábado 8 h con 60 min de refrigerio y domingo de descanso.
ALTER TABLE horario_empresa ADD COLUMN vigente_desde DATE NOT NULL DEFAULT DATE '2000-01-01';
ALTER TABLE horario_empresa ALTER COLUMN vigente_desde DROP DEFAULT;
ALTER TABLE horario_empresa ADD CONSTRAINT ck_horario_vigente_desde CHECK (vigente_desde >= DATE '2000-01-01');
ALTER TABLE horario_empresa DROP CONSTRAINT uk_horario_empresa_dia;
ALTER TABLE horario_empresa ADD CONSTRAINT uk_horario_empresa_vigencia_dia UNIQUE (empresa_id, vigente_desde, dia_semana);
