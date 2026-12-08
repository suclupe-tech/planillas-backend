-- DATOS DE PRUEBA — SOLO PARA DESARROLLO. NO EJECUTAR EN PRODUCCIÓN.
--
-- Rellena con valores inventados los datos previsionales de los trabajadores
-- existentes, para poder probar el cálculo de planilla.
-- No es una migración de Flyway: se ejecuta a mano (pgAdmin o psql).
--
--   psql -U postgres -d db_planillapro -f scripts/datos-prueba.sql

BEGIN;

-- Dos de cada tres trabajadores en AFP, repartidos entre las 4 AFP.
UPDATE trabajador
SET sistema_pension   = 'AFP',
    afp               = (ARRAY['HABITAT', 'INTEGRA', 'PRIMA', 'PROFUTURO'])[1 + (id % 4)],
    tipo_comision_afp = CASE WHEN id % 2 = 0 THEN 'FLUJO' ELSE 'MIXTA' END,
    cuspp             = LPAD(id::text, 12, '0')
WHERE id % 3 <> 0;

-- El resto en ONP.
UPDATE trabajador
SET sistema_pension   = 'ONP',
    afp               = NULL,
    tipo_comision_afp = NULL,
    cuspp             = NULL
WHERE id % 3 = 0;

-- La mitad con asignación familiar (hijos menores de edad).
UPDATE trabajador
SET tiene_asignacion_familiar = (id % 2 = 0);

COMMIT;

-- Ver el resultado:
SELECT id, nombres, apellidos, sistema_pension, afp, tipo_comision_afp, tiene_asignacion_familiar
FROM trabajador
ORDER BY id;
