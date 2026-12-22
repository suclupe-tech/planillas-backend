-- Feriados: nacionales (empresa_id NULL) y propios de cada empresa (regionales, locales).
-- Trabajar un feriado sin descanso sustitutorio se paga con sobretasa del 100 % (D.Leg. 713, art. 9),
-- igual que el día de descanso semanal. Los "días no laborables" NO son feriados (se compensan).
CREATE TABLE feriado (
    id         BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT REFERENCES empresa (id),
    fecha      DATE         NOT NULL,
    nombre     VARCHAR(120) NOT NULL
);

CREATE UNIQUE INDEX ux_feriado_nacional ON feriado (fecha) WHERE empresa_id IS NULL;
CREATE UNIQUE INDEX ux_feriado_empresa ON feriado (empresa_id, fecha) WHERE empresa_id IS NOT NULL;

-- Calendario oficial 2026 (gob.pe/feriados) y 2027 (mismas fechas fijas; Semana Santa 25 y 26 de marzo).
INSERT INTO feriado (fecha, nombre) VALUES
('2026-01-01', 'Año Nuevo'),
('2026-04-02', 'Jueves Santo'),
('2026-04-03', 'Viernes Santo'),
('2026-05-01', 'Día del Trabajo'),
('2026-06-07', 'Batalla de Arica y Día de la Bandera'),
('2026-06-29', 'San Pedro y San Pablo'),
('2026-07-23', 'Día de la Fuerza Aérea del Perú'),
('2026-07-28', 'Fiestas Patrias'),
('2026-07-29', 'Fiestas Patrias'),
('2026-08-06', 'Batalla de Junín'),
('2026-08-30', 'Santa Rosa de Lima'),
('2026-10-08', 'Combate de Angamos'),
('2026-11-01', 'Día de Todos los Santos'),
('2026-12-08', 'Inmaculada Concepción'),
('2026-12-09', 'Batalla de Ayacucho'),
('2026-12-25', 'Navidad'),
('2027-01-01', 'Año Nuevo'),
('2027-03-25', 'Jueves Santo'),
('2027-03-26', 'Viernes Santo'),
('2027-05-01', 'Día del Trabajo'),
('2027-06-07', 'Batalla de Arica y Día de la Bandera'),
('2027-06-29', 'San Pedro y San Pablo'),
('2027-07-23', 'Día de la Fuerza Aérea del Perú'),
('2027-07-28', 'Fiestas Patrias'),
('2027-07-29', 'Fiestas Patrias'),
('2027-08-06', 'Batalla de Junín'),
('2027-08-30', 'Santa Rosa de Lima'),
('2027-10-08', 'Combate de Angamos'),
('2027-11-01', 'Día de Todos los Santos'),
('2027-12-08', 'Inmaculada Concepción'),
('2027-12-09', 'Batalla de Ayacucho'),
('2027-12-25', 'Navidad');

UPDATE concepto_planilla
SET nombre      = 'Trabajo en día de descanso o feriado',
    descripcion = 'Horas trabajadas en el día de descanso semanal o en un feriado, con sobretasa del 100 %'
WHERE codigo = 'TRABAJO_DESCANSO';
