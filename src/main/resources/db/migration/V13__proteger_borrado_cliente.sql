-- V13: protege el borrado físico de clientes con ventas registradas (ERRCODE P0001)
-- y habilita la acción ELIMINAR en la bitácora de auditoría.
-- Flyway la ejecuta en una transacción: sin BEGIN/COMMIT. No editar V12 ni recrear vista/fragmentos.

CREATE OR REPLACE FUNCTION fn_cliente_vista() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF EXISTS (SELECT 1 FROM venta WHERE id_cliente = OLD.id_cliente) THEN
            RAISE EXCEPTION 'No se puede eliminar el cliente %: tiene ventas registradas', OLD.id_cliente
                USING ERRCODE = 'P0001';
        END IF;
        DELETE FROM cliente_dni WHERE id_cliente = OLD.id_cliente;
        DELETE FROM cliente_ruc WHERE id_cliente = OLD.id_cliente;
        RETURN OLD;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        NEW.id_cliente := OLD.id_cliente;
    ELSE
        NEW.id_cliente := COALESCE(NEW.id_cliente, nextval('seq_cliente_id'));
    END IF;

    IF NEW.tipo_documento NOT IN ('DNI', 'RUC') THEN
        RAISE EXCEPTION 'tipo_documento invalido: % (solo DNI o RUC)', NEW.tipo_documento
            USING ERRCODE = '23514', CONSTRAINT = 'chk_cliente_documento_valido', TABLE = 'cliente';
    END IF;

    -- Unicidad global entre fragmentos. El bloqueo asesor serializa dos altas simultáneas del
    -- mismo valor que caerían en fragmentos distintos (los índices de cada fragmento no lo ven).
    PERFORM pg_advisory_xact_lock(hashtextextended('cliente.documento:' || NEW.tipo_documento || ':' || NEW.numero_documento, 0));
    IF EXISTS (SELECT 1 FROM cliente_dni WHERE tipo_documento = NEW.tipo_documento
                   AND numero_documento = NEW.numero_documento AND id_cliente <> NEW.id_cliente)
       OR EXISTS (SELECT 1 FROM cliente_ruc WHERE tipo_documento = NEW.tipo_documento
                   AND numero_documento = NEW.numero_documento AND id_cliente <> NEW.id_cliente) THEN
        PERFORM fn_cliente_error_unico('uq_cliente_documento', 'tipo_documento, numero_documento',
                                       NEW.tipo_documento || ', ' || NEW.numero_documento);
    END IF;

    IF NEW.correo IS NOT NULL THEN
        PERFORM pg_advisory_xact_lock(hashtextextended('cliente.correo:' || NEW.correo, 0));
        IF EXISTS (SELECT 1 FROM cliente_dni WHERE correo = NEW.correo AND id_cliente <> NEW.id_cliente)
           OR EXISTS (SELECT 1 FROM cliente_ruc WHERE correo = NEW.correo AND id_cliente <> NEW.id_cliente) THEN
            PERFORM fn_cliente_error_unico('uq_cliente_correo', 'correo', NEW.correo);
        END IF;
    END IF;

    IF NEW.telefono IS NOT NULL THEN
        PERFORM pg_advisory_xact_lock(hashtextextended('cliente.telefono:' || NEW.telefono, 0));
        IF EXISTS (SELECT 1 FROM cliente_dni WHERE telefono = NEW.telefono AND id_cliente <> NEW.id_cliente)
           OR EXISTS (SELECT 1 FROM cliente_ruc WHERE telefono = NEW.telefono AND id_cliente <> NEW.id_cliente) THEN
            PERFORM fn_cliente_error_unico('uq_cliente_telefono', 'telefono', NEW.telefono);
        END IF;
    END IF;

    -- En UPDATE, si cambia el criterio la fila se mueve de fragmento conservando su id_cliente.
    IF TG_OP = 'UPDATE' THEN
        DELETE FROM cliente_dni WHERE id_cliente = OLD.id_cliente;
        DELETE FROM cliente_ruc WHERE id_cliente = OLD.id_cliente;
    END IF;

    IF NEW.tipo_documento = 'DNI' THEN
        INSERT INTO cliente_dni (id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo)
        VALUES (NEW.id_cliente, NEW.tipo_documento, NEW.numero_documento, NEW.nombre_completo, NEW.telefono, NEW.correo);
    ELSE
        INSERT INTO cliente_ruc (id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo)
        VALUES (NEW.id_cliente, NEW.tipo_documento, NEW.numero_documento, NEW.nombre_completo, NEW.telefono, NEW.correo);
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

ALTER TABLE auditoria DROP CONSTRAINT chk_auditoria_accion;
ALTER TABLE auditoria ADD CONSTRAINT chk_auditoria_accion CHECK (accion IN (
    'INICIO_SESION', 'INICIO_SESION_FALLIDO', 'CIERRE_SESION', 'ACCESO_DENEGADO',
    'CREAR', 'EDITAR', 'ELIMINAR', 'ACTIVAR', 'DESACTIVAR', 'CANCELAR', 'CONFIRMAR_VENTA',
    'RECEPCION', 'SALIDA', 'EXISTENCIA_INICIAL', 'CAMBIAR_CLAVE', 'CAMBIAR_ROL', 'EXPORTAR'));
