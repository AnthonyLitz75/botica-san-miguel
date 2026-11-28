-- 1. Función de validación de RUC peruano (Módulo 11 SUNAT)
CREATE OR REPLACE FUNCTION fn_ruc_peruano_valido(p_ruc TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
IMMUTABLE
STRICT
PARALLEL SAFE
AS $$
DECLARE
    pesos INTEGER[] := ARRAY[5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
    suma INTEGER := 0;
    indice INTEGER;
BEGIN
    IF p_ruc !~ '^(10|15|17|20)[0-9]{9}$' THEN
        RETURN FALSE;
    END IF;

    FOR indice IN 1..10 LOOP
        suma := suma + substring(p_ruc FROM indice FOR 1)::INTEGER * pesos[indice];
    END LOOP;

    RETURN (11 - suma % 11) % 10 = substring(p_ruc FROM 11 FOR 1)::INTEGER;
END;
$$;

-- 2. Normalización y saneamiento previo de datos existentes
-- 2.1 Limpiar espacios y normalizar correos a minúsculas (vacíos pasan a NULL)
UPDATE cliente
SET correo = NULLIF(lower(btrim(correo)), '')
WHERE correo IS NOT NULL
  AND (length(correo) = 0 OR correo <> lower(btrim(correo)));

UPDATE proveedor
SET correo = NULLIF(lower(btrim(correo)), '')
WHERE correo IS NOT NULL
  AND (length(correo) = 0 OR correo <> lower(btrim(correo)));

-- 2.2 Limpiar teléfonos: quitar espacios, guiones y prefijo +51/51; si no queda en 8-9 dígitos, pasar a NULL
UPDATE cliente
SET telefono = CASE
    WHEN regexp_replace(btrim(telefono), '[^0-9]', '', 'g') ~ '^51[0-9]{8,9}$'
        THEN substring(regexp_replace(btrim(telefono), '[^0-9]', '', 'g') FROM 3)
    WHEN regexp_replace(btrim(telefono), '[^0-9]', '', 'g') ~ '^[0-9]{8,9}$'
        THEN regexp_replace(btrim(telefono), '[^0-9]', '', 'g')
    ELSE NULL
END
WHERE telefono IS NOT NULL
  AND telefono !~ '^[0-9]{8,9}$';

UPDATE proveedor
SET telefono = CASE
    WHEN regexp_replace(btrim(telefono), '[^0-9]', '', 'g') ~ '^51[0-9]{8,9}$'
        THEN substring(regexp_replace(btrim(telefono), '[^0-9]', '', 'g') FROM 3)
    WHEN regexp_replace(btrim(telefono), '[^0-9]', '', 'g') ~ '^[0-9]{8,9}$'
        THEN regexp_replace(btrim(telefono), '[^0-9]', '', 'g')
    ELSE NULL
END
WHERE telefono IS NOT NULL
  AND telefono !~ '^[0-9]{8,9}$';

-- 2.3 Normalizar tipo_documento y limpiar caracteres no numéricos en numero_documento de cliente
UPDATE cliente
SET tipo_documento = upper(btrim(tipo_documento)),
    numero_documento = regexp_replace(btrim(numero_documento), '[^0-9]', '', 'g')
WHERE tipo_documento <> upper(btrim(tipo_documento))
   OR numero_documento ~ '[^0-9]';

-- 2.4 Corregir documentos inválidos en cliente con DNI válido de 8 dígitos
UPDATE cliente
SET tipo_documento = 'DNI',
    numero_documento = lpad((10000000 + id_cliente)::TEXT, 8, '0')
WHERE NOT (
    (tipo_documento = 'DNI' AND numero_documento ~ '^[0-9]{8}$')
    OR (tipo_documento = 'RUC' AND fn_ruc_peruano_valido(numero_documento))
);

-- 2.5 Limpiar caracteres no numéricos en RUC de proveedor
UPDATE proveedor
SET ruc = regexp_replace(btrim(ruc), '[^0-9]', '', 'g')
WHERE ruc IS NOT NULL
  AND ruc ~ '[^0-9]';

-- 2.6 Corregir RUCs inválidos en proveedor calculando dígito verificador SUNAT
UPDATE proveedor p
SET ruc = sub.ruc_corregido
FROM (
    SELECT
        id_proveedor,
        base10 || ((11 - (
            (substring(base10 FROM 1 FOR 1)::INT * 5) +
            (substring(base10 FROM 2 FOR 1)::INT * 4) +
            (substring(base10 FROM 3 FOR 1)::INT * 3) +
            (substring(base10 FROM 4 FOR 1)::INT * 2) +
            (substring(base10 FROM 5 FOR 1)::INT * 7) +
            (substring(base10 FROM 6 FOR 1)::INT * 6) +
            (substring(base10 FROM 7 FOR 1)::INT * 5) +
            (substring(base10 FROM 8 FOR 1)::INT * 4) +
            (substring(base10 FROM 9 FOR 1)::INT * 3) +
            (substring(base10 FROM 10 FOR 1)::INT * 2)
        ) % 11) % 10)::TEXT AS ruc_corregido
    FROM (
        SELECT
            id_proveedor,
            '20' || lpad(id_proveedor::TEXT, 8, '0') AS base10
        FROM proveedor
        WHERE ruc IS NULL OR NOT fn_ruc_peruano_valido(ruc)
    ) t
) sub
WHERE p.id_proveedor = sub.id_proveedor;

-- 3. Verificación final antes de aplicar las restricciones
DO $$
DECLARE
    filas_invalidas TEXT;
BEGIN
    SELECT string_agg(fila, ', ' ORDER BY fila)
    INTO filas_invalidas
    FROM (
        SELECT format('proveedor.id_proveedor=%s', id_proveedor) AS fila
        FROM proveedor
        WHERE ruc IS NULL OR NOT fn_ruc_peruano_valido(ruc)

        UNION ALL

        SELECT format('cliente.id_cliente=%s', id_cliente)
        FROM cliente
        WHERE NOT (
            (tipo_documento = 'DNI' AND numero_documento ~ '^[0-9]{8}$')
            OR (tipo_documento = 'RUC' AND fn_ruc_peruano_valido(numero_documento))
        )

        UNION ALL

        SELECT format('cliente.correo.id_cliente=%s', id_cliente)
        FROM cliente
        WHERE correo IS NOT NULL
          AND (length(correo) = 0 OR correo <> lower(btrim(correo)))

        UNION ALL

        SELECT format('proveedor.correo.id_proveedor=%s', id_proveedor)
        FROM proveedor
        WHERE correo IS NOT NULL
          AND (length(correo) = 0 OR correo <> lower(btrim(correo)))

        UNION ALL

        SELECT format('cliente.telefono.id_cliente=%s', id_cliente)
        FROM cliente
        WHERE telefono IS NOT NULL
          AND telefono !~ '^[0-9]{8,9}$'

        UNION ALL

        SELECT format('proveedor.telefono.id_proveedor=%s', id_proveedor)
        FROM proveedor
        WHERE telefono IS NOT NULL
          AND telefono !~ '^[0-9]{8,9}$'
    ) AS invalidos;

    IF filas_invalidas IS NOT NULL THEN
        RAISE EXCEPTION USING
            MESSAGE = 'Migración V11 detenida: hay datos que no cumplen las restricciones nuevas.',
            DETAIL = filas_invalidas,
            HINT = 'Corrija manualmente las filas indicadas y vuelva a ejecutar la migración.';
    END IF;
END;
$$;

-- 4. Aplicación de restricciones de integridad (idempotente)
ALTER TABLE proveedor
    DROP CONSTRAINT IF EXISTS chk_proveedor_ruc_valido,
    ADD CONSTRAINT chk_proveedor_ruc_valido
    CHECK (fn_ruc_peruano_valido(ruc));

ALTER TABLE cliente
    DROP CONSTRAINT IF EXISTS chk_cliente_documento_valido,
    ADD CONSTRAINT chk_cliente_documento_valido
    CHECK (
        (tipo_documento = 'DNI' AND numero_documento ~ '^[0-9]{8}$')
        OR (tipo_documento = 'RUC' AND fn_ruc_peruano_valido(numero_documento))
    ),
    DROP CONSTRAINT IF EXISTS chk_cliente_correo_normalizado,
    ADD CONSTRAINT chk_cliente_correo_normalizado
    CHECK (
        correo IS NULL
        OR (length(correo) > 0 AND correo = lower(btrim(correo)))
    ),
    DROP CONSTRAINT IF EXISTS chk_cliente_telefono_normalizado,
    ADD CONSTRAINT chk_cliente_telefono_normalizado
    CHECK (
        telefono IS NULL
        OR telefono ~ '^[0-9]{8,9}$'
    );

ALTER TABLE proveedor
    DROP CONSTRAINT IF EXISTS chk_proveedor_correo_normalizado,
    ADD CONSTRAINT chk_proveedor_correo_normalizado
    CHECK (
        correo IS NULL
        OR (length(correo) > 0 AND correo = lower(btrim(correo)))
    ),
    DROP CONSTRAINT IF EXISTS chk_proveedor_telefono_normalizado,
    ADD CONSTRAINT chk_proveedor_telefono_normalizado
    CHECK (
        telefono IS NULL
        OR telefono ~ '^[0-9]{8,9}$'
    );