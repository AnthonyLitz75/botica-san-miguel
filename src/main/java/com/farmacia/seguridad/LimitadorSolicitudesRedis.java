package com.farmacia.seguridad;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class LimitadorSolicitudesRedis {

    private static final String PREFIJO_CLAVE = "farmacia:rate-limit:";
    private static final DefaultRedisScript<String> SCRIPT_VENTANA_FIJA = new DefaultRedisScript<>("""
            local solicitudes = redis.call('INCR', KEYS[1])
            if solicitudes == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local restante = redis.call('PTTL', KEYS[1])
            return tostring(solicitudes) .. ':' .. tostring(restante)
            """, String.class);

    private final StringRedisTemplate redis;

    public LimitadorSolicitudesRedis(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public DecisionLimite evaluar(String grupo, String ip, int limite, Duration ventana) {
        Objects.requireNonNull(grupo, "El grupo es obligatorio");
        Objects.requireNonNull(ip, "La IP es obligatoria");
        Objects.requireNonNull(ventana, "La ventana es obligatoria");
        if (grupo.isBlank() || ip.isBlank() || limite < 1 || ventana.isZero() || ventana.isNegative()) {
            throw new IllegalArgumentException("La clave y los límites deben ser válidos");
        }

        long ventanaMilisegundos = ventana.toMillis();
        if (ventanaMilisegundos < 1) {
            throw new IllegalArgumentException("La ventana debe tener al menos un milisegundo");
        }

        String clave = PREFIJO_CLAVE + grupo + ":" + huellaIp(ip);
        String resultado = redis.execute(SCRIPT_VENTANA_FIJA, List.of(clave),
                Long.toString(ventanaMilisegundos));
        if (resultado == null) {
            throw new IllegalStateException("Redis no devolvió el resultado del limitador");
        }

        String[] valores = resultado.split(":", -1);
        if (valores.length != 2) {
            throw new IllegalStateException("Redis devolvió un resultado inválido para el limitador");
        }

        long solicitudes = Long.parseLong(valores[0]);
        long restanteMilisegundos = Long.parseLong(valores[1]);
        long retryAfterSegundos = Math.max(1, (restanteMilisegundos + 999) / 1000);
        return new DecisionLimite(solicitudes <= limite, retryAfterSegundos);
    }

    private String huellaIp(String ip) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(ip.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible", excepcion);
        }
    }

    public record DecisionLimite(boolean permitida, long retryAfterSeconds) {
    }
}
