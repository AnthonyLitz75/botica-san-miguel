package com.farmacia.dto;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Modelo de paginación reutilizable para listados largos.
 */
public record PaginacionModelo(
        int pagina,
        int paginas,
        int total,
        int tamano,
        int desde,
        int hasta,
        String urlAnterior,
        String urlSiguiente,
        List<ElementoPaginacion> elementos
) {

    public record ElementoPaginacion(
            String texto,
            Integer numeroPagina,
            String url,
            boolean esActual,
            boolean esSeparador
    ) {
        public static ElementoPaginacion pagina(int numero, String url, boolean esActual) {
            return new ElementoPaginacion(String.valueOf(numero), numero, url, esActual, false);
        }

        public static ElementoPaginacion separador() {
            return new ElementoPaginacion("…", null, null, false, true);
        }
    }

    public static PaginacionModelo crear(int paginaSolicitada, int totalElementos, int tamanoPagina,
                                         String rutaBase, Map<String, ?> parametros) {
        int total = Math.max(0, totalElementos);
        int tamano = tamanoPagina > 0 ? tamanoPagina : 25;
        int paginas = Math.max(1, (total + tamano - 1) / tamano);
        int pagina = Math.min(Math.max(1, paginaSolicitada), paginas);

        int desde = total == 0 ? 0 : (pagina - 1) * tamano + 1;
        int hasta = total == 0 ? 0 : Math.min(pagina * tamano, total);

        String urlAnterior = pagina > 1 ? construirUrl(rutaBase, parametros, pagina - 1) : null;
        String urlSiguiente = pagina < paginas ? construirUrl(rutaBase, parametros, pagina + 1) : null;
        List<ElementoPaginacion> elementos = construirElementos(pagina, paginas, rutaBase, parametros);

        return new PaginacionModelo(pagina, paginas, total, tamano, desde, hasta,
                urlAnterior, urlSiguiente, Collections.unmodifiableList(elementos));
    }

    private static List<ElementoPaginacion> construirElementos(
            int pagina, int paginas, String rutaBase, Map<String, ?> parametros) {
        if (paginas <= 1) {
            return List.of();
        }
        TreeSet<Integer> numeros = new TreeSet<>();
        numeros.add(1);
        numeros.add(paginas);
        numeros.add(pagina);
        if (pagina > 1) {
            numeros.add(pagina - 1);
        }
        if (pagina < paginas) {
            numeros.add(pagina + 1);
        }

        List<ElementoPaginacion> elementos = new ArrayList<>();
        Integer anterior = null;
        for (Integer num : numeros) {
            if (anterior != null && num - anterior > 1) {
                elementos.add(ElementoPaginacion.separador());
            }
            elementos.add(ElementoPaginacion.pagina(
                    num, construirUrl(rutaBase, parametros, num), num == pagina));
            anterior = num;
        }
        return elementos;
    }

    public static String construirUrl(String rutaBase, Map<String, ?> parametros, int numeroPagina) {
        StringBuilder sb = new StringBuilder(rutaBase != null ? rutaBase : "");
        boolean tieneParametros = false;
        if (parametros != null) {
            for (Map.Entry<String, ?> entry : parametros.entrySet()) {
                tieneParametros = agregarParametroSiValido(sb, entry, tieneParametros);
            }
        }
        sb.append(tieneParametros ? "&" : "?");
        sb.append("pagina=").append(numeroPagina);
        return sb.toString();
    }

    private static boolean agregarParametroSiValido(
            StringBuilder sb, Map.Entry<String, ?> entry, boolean tieneParametros) {
        String clave = entry.getKey();
        Object valor = entry.getValue();
        if ("pagina".equalsIgnoreCase(clave) || valor == null) {
            return tieneParametros;
        }
        String strValor = valor.toString().trim();
        if (strValor.isEmpty()) {
            return tieneParametros;
        }
        sb.append(tieneParametros ? "&" : "?");
        sb.append(URLEncoder.encode(clave, StandardCharsets.UTF_8));
        sb.append("=");
        sb.append(URLEncoder.encode(strValor, StandardCharsets.UTF_8));
        return true;
    }
}
