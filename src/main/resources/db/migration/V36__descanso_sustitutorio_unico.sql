-- Un día libre compensa un solo día trabajado, y nunca es el mismo día trabajado.
-- Si hubiera datos antiguos que lo incumplen, se quita el sustitutorio repetido (vuelve a pagarse el 100 %).
UPDATE asistencias SET fecha_descanso_sustitutorio = NULL WHERE fecha_descanso_sustitutorio = fecha;
UPDATE asistencias a SET fecha_descanso_sustitutorio = NULL
 WHERE fecha_descanso_sustitutorio IS NOT NULL
   AND EXISTS (SELECT 1 FROM asistencias b
                WHERE b.trabajador_id = a.trabajador_id
                  AND b.fecha_descanso_sustitutorio = a.fecha_descanso_sustitutorio
                  AND b.id < a.id);

ALTER TABLE asistencias ADD CONSTRAINT ck_asistencia_sustitutorio_distinto
    CHECK (fecha_descanso_sustitutorio IS NULL OR fecha_descanso_sustitutorio <> fecha);
CREATE UNIQUE INDEX ux_asistencia_sustitutorio
    ON asistencias (trabajador_id, fecha_descanso_sustitutorio)
    WHERE fecha_descanso_sustitutorio IS NOT NULL;
