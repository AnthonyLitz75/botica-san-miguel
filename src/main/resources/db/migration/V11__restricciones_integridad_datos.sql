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

DO $$
DECLARE
    filas_invalidas TEXT;
BEGIN
    SELECT string_agg(fila, ', ' ORDER BY fila)
    INTO filas_invalidas
    FROM (
        SELECT format('proveedor.id_proveedor=%s', id_proveedor) AS fila
        FROM proveedor
        WHERE NOT fn_ruc_peruano_valido(ruc)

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
          AND (correo = '' OR correo <> lower(btrim(correo)))

        UNION ALL

        SELECT format('proveedor.correo.id_proveedor=%s', id_proveedor)
        FROM proveedor
        WHERE correo IS NOT NULL
          AND (correo = '' OR correo <> lower(btrim(correo)))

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

ALTER TABLE proveedor
    ADD CONSTRAINT chk_proveedor_ruc_valido
    CHECK (fn_ruc_peruano_valido(ruc));

ALTER TABLE cliente
    ADD CONSTRAINT chk_cliente_documento_valido
    CHECK (
        (tipo_documento = 'DNI' AND numero_documento ~ '^[0-9]{8}$')
        OR (tipo_documento = 'RUC' AND fn_ruc_peruano_valido(numero_documento))
    ),
    ADD CONSTRAINT chk_cliente_correo_normalizado
    CHECK (
        correo IS NULL
        OR (correo <> '' AND correo = lower(btrim(correo)))
    ),
    ADD CONSTRAINT chk_cliente_telefono_normalizado
    CHECK (
        telefono IS NULL
        OR telefono ~ '^[0-9]{8,9}$'
    );

ALTER TABLE proveedor
    ADD CONSTRAINT chk_proveedor_correo_normalizado
    CHECK (
        correo IS NULL
        OR (correo <> '' AND correo = lower(btrim(correo)))
    ),
    ADD CONSTRAINT chk_proveedor_telefono_normalizado
    CHECK (
        telefono IS NULL
        OR telefono ~ '^[0-9]{8,9}$'
    );
