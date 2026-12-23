-- La auditoría se consulta siempre por empresa y de la más reciente a la más antigua, por páginas.
CREATE INDEX IF NOT EXISTS idx_auditoria_planilla_empresa_fecha
    ON auditoria_planilla (empresa_id, fecha_hora DESC, id DESC);
