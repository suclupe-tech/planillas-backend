-- Horario semanal de cada empresa: jornada y refrigerio por día (1 = lunes ... 7 = domingo).
-- Si una empresa no tiene filas se usa el horario por defecto: lunes a sábado 8 h con 60 min
-- de refrigerio y domingo de descanso.
CREATE TABLE horario_empresa (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT NOT NULL REFERENCES empresa(id),
    dia_semana SMALLINT NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    horas_jornada NUMERIC(4,2) NOT NULL CHECK (horas_jornada BETWEEN 0 AND 24),
    minutos_refrigerio INTEGER NOT NULL CHECK (minutos_refrigerio BETWEEN 0 AND 240),
    CONSTRAINT uk_horario_empresa_dia UNIQUE (empresa_id, dia_semana)
);
