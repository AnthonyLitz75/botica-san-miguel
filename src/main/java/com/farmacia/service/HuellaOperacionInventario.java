package com.farmacia.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

public final class HuellaOperacionInventario {

    private HuellaOperacionInventario() {}

    public static String calcular(
            String tipo,
            Integer idUsuario,
            Integer idOrden,
            String motivo,
            List<String> campos) {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(idUsuario, "idUsuario");
        Objects.requireNonNull(motivo, "motivo");
        Objects.requireNonNull(campos, "campos");

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            agregar(digest, tipo);
            agregar(digest, idUsuario.toString());
            agregar(digest, idOrden != null ? idOrden.toString() : null);
            agregar(digest, motivo);
            for (String campo : campos) {
                agregar(digest, campo);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible", excepcion);
        }
    }

    private static void agregar(MessageDigest digest, String valor) {
        if (valor == null) {
            digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(-1).array());
            return;
        }
        byte[] bytes = valor.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
