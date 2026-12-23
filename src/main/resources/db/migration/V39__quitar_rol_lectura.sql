-- LECTURA existía desde V3 pero nunca tuvo permisos definidos ni se podía asignar.
-- Si algún usuario lo tuviera, la migración se detiene en vez de dejarlo sin rol.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM usuario u JOIN rol r ON r.id = u.rol_id WHERE r.nombre = 'LECTURA') THEN
        RAISE EXCEPTION 'Hay usuarios con el rol LECTURA: asígneles otro rol antes de quitarlo';
    END IF;
END $$;

DELETE FROM rol WHERE nombre = 'LECTURA';
