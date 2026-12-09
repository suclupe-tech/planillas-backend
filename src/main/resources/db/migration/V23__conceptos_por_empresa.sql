-- Conceptos propios de cada empresa (bonos, descuentos). empresa_id NULL = concepto del sistema,
-- visible para todas las empresas y no editable.
ALTER TABLE concepto_planilla ADD COLUMN empresa_id BIGINT REFERENCES empresa(id);
CREATE INDEX idx_concepto_planilla_empresa ON concepto_planilla (empresa_id);

-- "AFP" genérico quedó sin uso (se reemplazó por AFP_APORTE_OBLIGATORIO, AFP_PRIMA_SEGURO y AFP_COMISION).
UPDATE concepto_planilla SET estado = 'INACTIVO' WHERE codigo = 'AFP' AND empresa_id IS NULL;
