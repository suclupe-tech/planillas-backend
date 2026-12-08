-- Régimen laboral de la empresa (REMYPE): define qué beneficios aplican.
ALTER TABLE empresa
    ADD COLUMN regimen_laboral VARCHAR(20) NOT NULL DEFAULT 'GENERAL';

ALTER TABLE empresa
    ADD CONSTRAINT ck_empresa_regimen_laboral
    CHECK (regimen_laboral IN ('GENERAL', 'PEQUENA_EMPRESA', 'MICRO_EMPRESA'));

-- Datos previsionales del trabajador: necesarios para calcular AFP/ONP.
ALTER TABLE trabajador
    ADD COLUMN sistema_pension VARCHAR(10) NOT NULL DEFAULT 'ONP',
    ADD COLUMN afp VARCHAR(20),
    ADD COLUMN tipo_comision_afp VARCHAR(10),
    ADD COLUMN cuspp VARCHAR(12),
    ADD COLUMN tiene_asignacion_familiar BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE trabajador
    ADD CONSTRAINT ck_trabajador_sistema_pension
    CHECK (sistema_pension IN ('AFP', 'ONP'));

ALTER TABLE trabajador
    ADD CONSTRAINT ck_trabajador_afp
    CHECK (afp IS NULL OR afp IN ('HABITAT', 'INTEGRA', 'PRIMA', 'PROFUTURO'));

ALTER TABLE trabajador
    ADD CONSTRAINT ck_trabajador_tipo_comision_afp
    CHECK (tipo_comision_afp IS NULL OR tipo_comision_afp IN ('FLUJO', 'MIXTA'));

-- Si está en AFP, debe indicar cuál y su tipo de comisión. Si está en ONP, no.
ALTER TABLE trabajador
    ADD CONSTRAINT ck_trabajador_datos_afp
    CHECK (
        (sistema_pension = 'AFP' AND afp IS NOT NULL AND tipo_comision_afp IS NOT NULL)
        OR (sistema_pension = 'ONP' AND afp IS NULL AND tipo_comision_afp IS NULL AND cuspp IS NULL)
    );
