-- Parámetros legales con fecha de vigencia (tasas, topes, RMV, UIT).
-- Cuando un valor cambia se agrega una fila nueva; las planillas antiguas
-- siguen calculándose con el valor vigente en su mes.
-- Porcentajes en "puntos" (10 = 10 %).
CREATE TABLE parametro_legal (
    id BIGSERIAL PRIMARY KEY,

    codigo VARCHAR(60) NOT NULL,
    valor NUMERIC(14,4) NOT NULL,
    vigente_desde DATE NOT NULL,

    fuente VARCHAR(250),
    verificado BOOLEAN NOT NULL DEFAULT FALSE,
    observacion VARCHAR(250),

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_parametro_legal_codigo_vigencia UNIQUE (codigo, vigente_desde),
    CONSTRAINT ck_parametro_legal_valor CHECK (valor >= 0)
);

-- Valores iniciales. verificado = FALSE: investigados en fuentes secundarias,
-- deben confirmarse con la fuente oficial (SBS, El Peruano) antes de producción.
INSERT INTO parametro_legal (codigo, valor, vigente_desde, fuente, verificado, observacion) VALUES
('UIT', 5350.00, '2025-01-01', 'El Peruano (noticia MEF)', FALSE, NULL),
('UIT', 5500.00, '2026-01-01', 'DS 301-2025-EF, El Peruano', TRUE, NULL),

('RMV', 1130.00, '2025-01-01', 'Fuentes secundarias', FALSE, NULL),
('RMV', 1230.00, '2026-10-01', 'DS 015-2026-TR (fuentes secundarias)', FALSE, NULL),

('ASIGNACION_FAMILIAR_PORCENTAJE', 10.00, '1990-01-01', 'Ley 25129', FALSE, 'Porcentaje de la RMV'),
('ONP_TASA', 13.00, '2000-01-01', 'Fuentes secundarias', FALSE, 'Fecha de inicio referencial'),
('ESSALUD_TASA', 9.00, '2000-01-01', 'Fuentes secundarias', FALSE, 'Fecha de inicio referencial'),
('AFP_APORTE_OBLIGATORIO', 10.00, '2000-01-01', 'Fuentes secundarias', FALSE, 'Fecha de inicio referencial'),

('AFP_PRIMA_SEGURO', 1.37, '2026-01-01', 'Fuentes secundarias (una indica 1.36)', FALSE, 'Confirmar en SBS'),

('AFP_REMUNERACION_MAXIMA_ASEGURABLE', 12209.11, '2026-01-01', 'Fuentes secundarias', FALSE, 'Tope para la prima de seguro'),
('AFP_REMUNERACION_MAXIMA_ASEGURABLE', 12598.91, '2026-04-01', 'Fuentes secundarias', FALSE, 'Tope para la prima de seguro'),
('AFP_REMUNERACION_MAXIMA_ASEGURABLE', 12672.65, '2026-07-01', 'Fuentes secundarias', FALSE, 'Tope para la prima de seguro'),
('AFP_REMUNERACION_MAXIMA_ASEGURABLE', 12732.70, '2026-10-01', 'Fuentes secundarias', FALSE, 'Tope para la prima de seguro'),

('AFP_COMISION_FLUJO_HABITAT', 1.47, '2026-01-01', 'Fuentes secundarias', FALSE, 'Mes de inicio por confirmar'),
('AFP_COMISION_FLUJO_INTEGRA', 1.55, '2026-01-01', 'Fuentes secundarias', FALSE, 'Mes de inicio por confirmar'),
('AFP_COMISION_FLUJO_PRIMA', 1.60, '2026-01-01', 'Fuentes secundarias', FALSE, 'Mes de inicio por confirmar'),
('AFP_COMISION_FLUJO_PROFUTURO', 1.69, '2026-01-01', 'Fuentes secundarias', FALSE, 'Mes de inicio por confirmar'),

('AFP_COMISION_MIXTA_FLUJO', 0.00, '2023-02-01', 'Fuentes secundarias', FALSE, 'Componente sobre remuneración de la comisión mixta');

-- Conceptos separados de AFP: la boleta debe mostrar cada descuento por separado.
-- (El concepto 'AFP' anterior se mantiene por compatibilidad con datos existentes.)
INSERT INTO concepto_planilla (codigo, nombre, descripcion, tipo, formula, es_remunerativo, afecta_afp_onp, afecta_essalud)
VALUES
('AFP_APORTE_OBLIGATORIO', 'AFP - Aporte obligatorio', 'Aporte al fondo de pensiones del trabajador', 'DESCUENTO', NULL, FALSE, FALSE, FALSE),
('AFP_PRIMA_SEGURO', 'AFP - Prima de seguro', 'Seguro de invalidez, sobrevivencia y gastos de sepelio', 'DESCUENTO', NULL, FALSE, FALSE, FALSE),
('AFP_COMISION', 'AFP - Comisión', 'Comisión de la AFP sobre la remuneración', 'DESCUENTO', NULL, FALSE, FALSE, FALSE);
