-- Las observaciones calculadas (p. ej. la indemnización vacacional, una línea por año vencido)
-- pueden superar 250 caracteres. El límite para lo que se escribe a mano sigue en el formulario.
ALTER TABLE detalle_planilla ALTER COLUMN observacion TYPE TEXT;
