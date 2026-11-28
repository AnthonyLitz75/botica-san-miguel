ALTER TABLE venta
    ADD COLUMN clave_confirmacion UUID;

CREATE UNIQUE INDEX uq_venta_usuario_clave_confirmacion
    ON venta (id_usuario, clave_confirmacion)
    WHERE clave_confirmacion IS NOT NULL;
