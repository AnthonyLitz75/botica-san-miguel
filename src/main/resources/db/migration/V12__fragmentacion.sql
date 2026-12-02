-- V12 (Base de Datos II): fragmentación horizontal y vertical.
--
--   HORIZONTAL  cliente -> cliente_dni / cliente_ruc
--               Criterio: tipo_documento. Personas naturales (DNI) y empresas (RUC) se gestionan
--               por separado; los fragmentos son disjuntos y su unión es la tabla original.
--   VERTICAL    usuario -> usuario_publico / usuario_credencial
--               Criterio: datos públicos vs. sensibles. clave_hash queda aislada en su propio
--               fragmento; ambos conservan la clave primaria id_usuario.
--
-- Las vistas "cliente" y "usuario" conservan los nombres originales y aceptan INSERT/UPDATE/DELETE
-- mediante triggers INSTEAD OF, de modo que los repositorios Java no cambian.
-- Se conservan las reglas de V1, V7, V8 y V11 (checks, unicidad de documento, correo y telefono)
-- y los mismos nombres de constraint, para que los mensajes de error de la app sigan igual.
--
-- Flyway la ejecuta en una transacción: sin BEGIN/COMMIT. No editar una vez aplicada.

-- =====================================================================================
-- A. FRAGMENTACIÓN HORIZONTAL: cliente
-- =====================================================================================

-- V11 ya garantiza DNI/RUC con un CHECK; este control solo protege la migración.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM cliente WHERE tipo_documento NOT IN ('DNI', 'RUC')) THEN
        RAISE EXCEPTION 'Hay clientes con tipo_documento distinto de DNI/RUC; corregirlos antes de fragmentar';
    END IF;
END $$;

CREATE TABLE cliente_dni (
    id_cliente INTEGER PRIMARY KEY,
    tipo_documento VARCHAR(20) NOT NULL,
    numero_documento VARCHAR(20) NOT NULL,
    nombre_completo VARCHAR(150) NOT NULL,
    telefono VARCHAR(20),
    correo VARCHAR(150),

    -- Criterio de fragmentación: este fragmento solo admite DNI.
    CONSTRAINT chk_cliente_dni_tipo CHECK (tipo_documento = 'DNI'),
    -- Mismas reglas que V11 sobre la tabla original.
    CONSTRAINT chk_cliente_documento_valido CHECK (numero_documento ~ '^[0-9]{8}$'),
    CONSTRAINT chk_cliente_correo_normalizado
        CHECK (correo IS NULL OR (length(correo) > 0 AND correo = lower(btrim(correo)))),
    CONSTRAINT chk_cliente_telefono_normalizado
        CHECK (telefono IS NULL OR telefono ~ '^[0-9]{8,9}$'),
    CONSTRAINT uq_cliente_dni_documento UNIQUE (numero_documento)
);

CREATE TABLE cliente_ruc (
    id_cliente INTEGER PRIMARY KEY,
    tipo_documento VARCHAR(20) NOT NULL,
    numero_documento VARCHAR(20) NOT NULL,
    nombre_completo VARCHAR(150) NOT NULL,
    telefono VARCHAR(20),
    correo VARCHAR(150),

    -- Criterio de fragmentación: este fragmento solo admite RUC.
    CONSTRAINT chk_cliente_ruc_tipo CHECK (tipo_documento = 'RUC'),
    -- Mismas reglas que V11 sobre la tabla original (usa fn_ruc_peruano_valido de V11).
    CONSTRAINT chk_cliente_documento_valido CHECK (fn_ruc_peruano_valido(numero_documento)),
    CONSTRAINT chk_cliente_correo_normalizado
        CHECK (correo IS NULL OR (length(correo) > 0 AND correo = lower(btrim(correo)))),
    CONSTRAINT chk_cliente_telefono_normalizado
        CHECK (telefono IS NULL OR telefono ~ '^[0-9]{8,9}$'),
    CONSTRAINT uq_cliente_ruc_documento UNIQUE (numero_documento)
);

-- Correo y teléfono eran únicos en toda la tabla (V8). Cada fragmento lo garantiza con su índice;
-- la unicidad ENTRE fragmentos la valida el trigger de la vista (con los nombres originales).
CREATE UNIQUE INDEX uq_cliente_dni_correo ON cliente_dni (correo) WHERE correo IS NOT NULL;
CREATE UNIQUE INDEX uq_cliente_dni_telefono ON cliente_dni (telefono) WHERE telefono IS NOT NULL;
CREATE UNIQUE INDEX uq_cliente_ruc_correo ON cliente_ruc (correo) WHERE correo IS NOT NULL;
CREATE UNIQUE INDEX uq_cliente_ruc_telefono ON cliente_ruc (telefono) WHERE telefono IS NOT NULL;

INSERT INTO cliente_dni (id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo)
SELECT id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo
FROM cliente WHERE tipo_documento = 'DNI';

INSERT INTO cliente_ruc (id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo)
SELECT id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo
FROM cliente WHERE tipo_documento = 'RUC';

-- Secuencia compartida: los identificadores no se repiten entre fragmentos.
CREATE SEQUENCE seq_cliente_id;
SELECT setval(
    'seq_cliente_id',
    GREATEST(
        COALESCE((SELECT MAX(id_cliente) FROM cliente_dni), 0),
        COALESCE((SELECT MAX(id_cliente) FROM cliente_ruc), 0)
    ) + 1,
    false);

-- Una vista no puede ser destino de una clave foránea: la FK de venta se reemplaza por un trigger.
ALTER TABLE venta DROP CONSTRAINT fk_venta_cliente;
DROP TABLE cliente;

CREATE VIEW cliente AS
SELECT id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo
FROM cliente_dni
UNION ALL
SELECT id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo
FROM cliente_ruc;

CREATE OR REPLACE FUNCTION fn_cliente_error_unico(p_constraint TEXT, p_columna TEXT, p_valor TEXT)
RETURNS VOID AS $$
BEGIN
    RAISE EXCEPTION 'duplicate key value violates unique constraint "%"', p_constraint
        USING ERRCODE = '23505',
              CONSTRAINT = p_constraint,
              TABLE = 'cliente',
              DETAIL = format('Key (%s)=(%s) already exists.', p_columna, p_valor);
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION fn_cliente_vista() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF EXISTS (SELECT 1 FROM venta WHERE id_cliente = OLD.id_cliente) THEN
            RAISE EXCEPTION 'No se puede eliminar el cliente %: tiene ventas asociadas', OLD.id_cliente
                USING ERRCODE = '23503';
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

CREATE TRIGGER trg_cliente_vista
INSTEAD OF INSERT OR UPDATE OR DELETE ON cliente
FOR EACH ROW EXECUTE FUNCTION fn_cliente_vista();

-- Integridad referencial que antes daba la FK: la venta debe apuntar a un cliente existente.
CREATE OR REPLACE FUNCTION fn_venta_validar_cliente() RETURNS trigger AS $$
BEGIN
    IF NEW.id_cliente IS NOT NULL
       AND NOT EXISTS (SELECT 1 FROM cliente_dni WHERE id_cliente = NEW.id_cliente)
       AND NOT EXISTS (SELECT 1 FROM cliente_ruc WHERE id_cliente = NEW.id_cliente) THEN
        RAISE EXCEPTION 'El cliente % no existe en ningun fragmento', NEW.id_cliente
            USING ERRCODE = '23503', CONSTRAINT = 'fk_venta_cliente', TABLE = 'venta';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_venta_cliente
BEFORE INSERT OR UPDATE OF id_cliente ON venta
FOR EACH ROW EXECUTE FUNCTION fn_venta_validar_cliente();

-- =====================================================================================
-- B. FRAGMENTACIÓN VERTICAL: usuario
-- =====================================================================================

CREATE TABLE usuario_credencial (
    id_usuario INTEGER PRIMARY KEY,
    clave_hash VARCHAR(255) NOT NULL
);

INSERT INTO usuario_credencial (id_usuario, clave_hash)
SELECT id_usuario, clave_hash FROM usuario;

-- La tabla original pasa a ser el fragmento público (conserva ultimo_acceso de V7). Las claves
-- foráneas que apuntaban a usuario (venta, orden_compra, movimiento_inventario) siguen valiendo.
ALTER TABLE usuario RENAME TO usuario_publico;
ALTER TABLE usuario_publico DROP COLUMN clave_hash;

ALTER TABLE usuario_credencial
    ADD CONSTRAINT fk_credencial_usuario
    FOREIGN KEY (id_usuario) REFERENCES usuario_publico (id_usuario) ON DELETE CASCADE;

CREATE VIEW usuario AS
SELECT p.id_usuario, p.nombre, p.nombre_usuario, c.clave_hash, p.rol, p.activo, p.ultimo_acceso
FROM usuario_publico p
JOIN usuario_credencial c ON c.id_usuario = p.id_usuario;

CREATE OR REPLACE FUNCTION fn_usuario_vista() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        NEW.activo := COALESCE(NEW.activo, TRUE);
        IF NEW.id_usuario IS NULL THEN
            INSERT INTO usuario_publico (nombre, nombre_usuario, rol, activo, ultimo_acceso)
            VALUES (NEW.nombre, NEW.nombre_usuario, NEW.rol, NEW.activo, NEW.ultimo_acceso)
            RETURNING id_usuario INTO NEW.id_usuario;
        ELSE
            INSERT INTO usuario_publico (id_usuario, nombre, nombre_usuario, rol, activo, ultimo_acceso)
            OVERRIDING SYSTEM VALUE
            VALUES (NEW.id_usuario, NEW.nombre, NEW.nombre_usuario, NEW.rol, NEW.activo, NEW.ultimo_acceso);
        END IF;
        INSERT INTO usuario_credencial (id_usuario, clave_hash) VALUES (NEW.id_usuario, NEW.clave_hash);
        RETURN NEW;
    ELSIF TG_OP = 'UPDATE' THEN
        UPDATE usuario_publico
        SET nombre = NEW.nombre, nombre_usuario = NEW.nombre_usuario, rol = NEW.rol,
            activo = NEW.activo, ultimo_acceso = NEW.ultimo_acceso
        WHERE id_usuario = OLD.id_usuario;
        UPDATE usuario_credencial
        SET clave_hash = NEW.clave_hash
        WHERE id_usuario = OLD.id_usuario;
        RETURN NEW;
    ELSE
        -- usuario_credencial se elimina en cascada.
        DELETE FROM usuario_publico WHERE id_usuario = OLD.id_usuario;
        RETURN OLD;
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_usuario_vista
INSTEAD OF INSERT OR UPDATE OR DELETE ON usuario
FOR EACH ROW EXECUTE FUNCTION fn_usuario_vista();
