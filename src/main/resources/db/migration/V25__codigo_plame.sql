-- Código del concepto en la Tabla 22 de SUNAT (PDT PLAME), para exportar el archivo .rem.
-- Fuente: SUNAT, "Tabla N.° 22 - Definición de conceptos PLAME".
ALTER TABLE concepto_planilla ADD COLUMN codigo_plame VARCHAR(4);

UPDATE concepto_planilla SET codigo_plame = CASE codigo
    WHEN 'SUELDO_BASICO' THEN '0121'
    WHEN 'ASIGNACION_FAMILIAR' THEN '0201'
    WHEN 'HORAS_EXTRA' THEN '0105'                  -- la parte al 35 % se exporta como 0106
    WHEN 'BONIFICACION' THEN '0306'
    WHEN 'COMISION' THEN '0104'
    WHEN 'REMUNERACION_VACACIONAL' THEN '0118'
    WHEN 'VACACIONES_NO_GOZADAS' THEN '0118'
    WHEN 'VACACIONES_TRUNCAS' THEN '0114'
    WHEN 'INDEMNIZACION_VACACIONAL' THEN '0504'
    WHEN 'INDEMNIZACION_DESPIDO' THEN '0501'        -- plazo fijo se exporta como 0503
    WHEN 'GRATIFICACION' THEN '0406'
    WHEN 'GRATIFICACION_TRUNCA' THEN '0407'
    WHEN 'BONIFICACION_EXTRAORDINARIA' THEN '0312'  -- en liquidación se exporta como 0313
    WHEN 'CTS' THEN '0904'
    WHEN 'CTS_TRUNCA' THEN '0904'
    WHEN 'ADELANTO' THEN '0701'
    WHEN 'DESCUENTO_TARDANZA' THEN '0704'
    WHEN 'RENTA_QUINTA' THEN '0605'
    WHEN 'AFP_APORTE_OBLIGATORIO' THEN '0608'
    WHEN 'AFP_PRIMA_SEGURO' THEN '0606'
    WHEN 'AFP_COMISION' THEN '0601'
    WHEN 'ONP' THEN '0607'                          -- PLAME lo calcula: no va en el .rem
    WHEN 'ESSALUD' THEN '0804'                      -- PLAME lo calcula: no va en el .rem
    ELSE NULL END
WHERE empresa_id IS NULL;

-- Conceptos de empresa ya creados: un valor general según su tipo (se puede cambiar).
UPDATE concepto_planilla SET codigo_plame = CASE WHEN tipo = 'INGRESO' THEN '0306' ELSE '0706' END
WHERE empresa_id IS NOT NULL;
