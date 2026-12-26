-- Una planilla abierta ya generada queda "desactualizada" cuando cambia algo que mueve su pago
-- (asistencias, horario, feriados, vacaciones, datos de pago). Se limpia al volver a generarla,
-- y mientras esté desactualizada no se puede cerrar.
ALTER TABLE periodo_planilla
    ADD COLUMN desactualizada_desde TIMESTAMP,
    ADD COLUMN cambios_pendientes INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN ultimo_cambio VARCHAR(300),
    ADD CONSTRAINT ck_periodo_cambios_pendientes CHECK (cambios_pendientes >= 0),
    ADD CONSTRAINT ck_periodo_desactualizada CHECK ((desactualizada_desde IS NULL) = (cambios_pendientes = 0));
