-- Fecha hasta la que la empresa cliente tiene pagada su suscripción.
-- NULL = sin control de pago (la empresa de la plataforma, la de la demo y las que ya existían).
ALTER TABLE empresa ADD COLUMN pagado_hasta DATE;
