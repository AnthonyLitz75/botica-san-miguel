ALTER TABLE movimiento_inventario
    ADD COLUMN clave_operacion UUID,
    ADD COLUMN huella_operacion CHAR(64),
    ADD CONSTRAINT uq_movimiento_clave_operacion UNIQUE (clave_operacion),
    ADD CONSTRAINT chk_movimiento_clave_huella
        CHECK ((clave_operacion IS NULL) = (huella_operacion IS NULL));
