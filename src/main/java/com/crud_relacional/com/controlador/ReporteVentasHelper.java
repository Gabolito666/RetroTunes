package com.crud_relacional.com.controlador;

import com.crud_relacional.com.entidades.DetalleVenta;
import com.crud_relacional.com.entidades.ProductoMusica;
import com.crud_relacional.com.entidades.Usuario;
import jakarta.servlet.http.HttpSession;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Helper compartido para resolución de sesión/rol y agregación de reportes comerciales
 * utilizados por los portales de Discográfica y Artista.
 */
public final class ReporteVentasHelper {

    public static final List<String> FORMATOS_MUSICA = List.of("VINILO", "CASSETTE", "CD");
    public static final DateTimeFormatter FECHA_HORA_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    public static final DateTimeFormatter FECHA_HORA_DETALLE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    public static final DateTimeFormatter FECHA_DIA_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public record VentaFormatoDto(
            String formato,
            int unidadesVendidas,
            long transacciones,
            int albumesVendidos,
            BigDecimal totalRecaudado,
            double porcentajeIngresos
    ) {}

    public record VentaAlbumDto(
            Long idProducto,
            String sku,
            String titulo,
            String artista,
            String discografica,
            String formato,
            String estado,
            Integer stockActual,
            BigDecimal precioUnitarioActual,
            int unidadesVendidas,
            long transacciones,
            BigDecimal totalRecaudado,
            String ultimaVenta
    ) {}

    public record VentaMovimientoDto(
            String codigoFactura,
            LocalDateTime fechaHora,
            String fechaFormateada,
            String fechaDetalleFormateada,
            String artista,
            String discografica,
            String titulo,
            String sku,
            String formato,
            int cantidad,
            BigDecimal precioUnitario,
            BigDecimal subtotal
    ) {}

    public record VentaFechaResumenDto(
            LocalDate fecha,
            String fechaTexto,
            long facturas,
            int unidadesVendidas,
            BigDecimal totalRecaudado,
            List<String> formatos
    ) {}

    private ReporteVentasHelper() {
    }

    public static Usuario obtenerUsuarioActual(HttpSession session) {
        if (session == null) return null;
        Usuario u = (Usuario) session.getAttribute("usuarioLogueado");
        return u != null ? u : (Usuario) session.getAttribute("usuario");
    }

    public static String obtenerRol(Usuario usuario) {
        if (usuario == null || usuario.getRol() == null) return "";
        return usuario.getRol().getNombre_rol() != null
                ? usuario.getRol().getNombre_rol()
                : usuario.getRol().getNombreRol();
    }

    public static boolean esPerfilBloqueadoCompras(Usuario usuario) {
        String rol = obtenerRol(usuario);
        return "ADMIN".equalsIgnoreCase(rol)
                || "DISCOGRAFICA".equalsIgnoreCase(rol)
                || "ARTISTA".equalsIgnoreCase(rol);
    }

    public static String rutaReportesPorRol(String rol) {
        if ("ARTISTA".equalsIgnoreCase(rol)) {
            return "/artista/reportes";
        }
        if ("DISCOGRAFICA".equalsIgnoreCase(rol)) {
            return "/discografica/reportes";
        }
        return "/catalogo";
    }

    public static List<VentaFormatoDto> construirVentasPorFormato(List<DetalleVenta> detalles) {
        Map<String, Integer> unidades = new LinkedHashMap<>();
        Map<String, Set<Long>> transacciones = new LinkedHashMap<>();
        Map<String, Set<Long>> albumes = new LinkedHashMap<>();
        Map<String, BigDecimal> recaudado = new LinkedHashMap<>();

        for (String fmt : FORMATOS_MUSICA) {
            unidades.put(fmt, 0);
            transacciones.put(fmt, new HashSet<>());
            albumes.put(fmt, new HashSet<>());
            recaudado.put(fmt, BigDecimal.ZERO);
        }

        BigDecimal totalGeneral = BigDecimal.ZERO;
        for (DetalleVenta d : detalles) {
            if (d.getProducto() == null) continue;
            String fmt = normalizarFormato(d.getProducto().getFormato());
            int cant = d.getCantidad() != null ? d.getCantidad() : 0;
            BigDecimal sub = safeMoney(d.getSubtotal());

            unidades.put(fmt, unidades.getOrDefault(fmt, 0) + cant);
            if (d.getVenta() != null && d.getVenta().getId_venta() != null) {
                transacciones.computeIfAbsent(fmt, k -> new HashSet<>()).add(d.getVenta().getId_venta());
            }
            if (d.getProducto().getId_producto() != null) {
                albumes.computeIfAbsent(fmt, k -> new HashSet<>()).add(d.getProducto().getId_producto());
            }
            recaudado.put(fmt, recaudado.getOrDefault(fmt, BigDecimal.ZERO).add(sub));
            totalGeneral = totalGeneral.add(sub);
        }

        List<VentaFormatoDto> resultado = new ArrayList<>();
        for (String fmt : unidades.keySet()) {
            BigDecimal rec = recaudado.getOrDefault(fmt, BigDecimal.ZERO);
            double pct = (totalGeneral.compareTo(BigDecimal.ZERO) > 0)
                    ? rec.multiply(BigDecimal.valueOf(100)).divide(totalGeneral, 1, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            resultado.add(new VentaFormatoDto(
                    fmt,
                    unidades.getOrDefault(fmt, 0),
                    transacciones.getOrDefault(fmt, Collections.emptySet()).size(),
                    albumes.getOrDefault(fmt, Collections.emptySet()).size(),
                    rec,
                    pct
            ));
        }
        return resultado;
    }

    public static List<VentaAlbumDto> construirVentasPorAlbum(List<DetalleVenta> detalles) {
        Map<Long, ProductoMusica> prodMap = new LinkedHashMap<>();
        Map<Long, Integer> udsMap = new HashMap<>();
        Map<Long, Set<Long>> txMap = new HashMap<>();
        Map<Long, BigDecimal> recMap = new HashMap<>();
        Map<Long, LocalDateTime> ultimaMap = new HashMap<>();

        for (DetalleVenta d : detalles) {
            ProductoMusica p = d.getProducto();
            if (p == null || p.getId_producto() == null) continue;
            Long pid = p.getId_producto();
            prodMap.putIfAbsent(pid, p);

            int cant = d.getCantidad() != null ? d.getCantidad() : 0;
            udsMap.put(pid, udsMap.getOrDefault(pid, 0) + cant);
            if (d.getVenta() != null) {
                if (d.getVenta().getId_venta() != null) {
                    txMap.computeIfAbsent(pid, k -> new HashSet<>()).add(d.getVenta().getId_venta());
                }
                LocalDateTime fh = d.getVenta().getFecha_hora();
                if (fh != null && (!ultimaMap.containsKey(pid) || fh.isAfter(ultimaMap.get(pid)))) {
                    ultimaMap.put(pid, fh);
                }
            }
            recMap.put(pid, recMap.getOrDefault(pid, BigDecimal.ZERO).add(safeMoney(d.getSubtotal())));
        }

        List<VentaAlbumDto> resultado = new ArrayList<>();
        for (Map.Entry<Long, ProductoMusica> entry : prodMap.entrySet()) {
            Long pid = entry.getKey();
            ProductoMusica p = entry.getValue();
            LocalDateTime ultima = ultimaMap.get(pid);
            resultado.add(new VentaAlbumDto(
                    pid,
                    p.getSku(),
                    p.getTitulo(),
                    nombreArtistaDeProducto(p),
                    nombreDiscograficaDeProducto(p),
                    normalizarFormato(p.getFormato()),
                    p.getEstado() != null ? p.getEstado() : "ACTIVO",
                    p.getStock() != null ? p.getStock() : 0,
                    safeMoney(p.getPrecio_venta()),
                    udsMap.getOrDefault(pid, 0),
                    txMap.getOrDefault(pid, Collections.emptySet()).size(),
                    recMap.getOrDefault(pid, BigDecimal.ZERO),
                    ultima != null ? ultima.format(FECHA_HORA_FMT) : "-"
            ));
        }

        resultado.sort((a, b) -> b.totalRecaudado().compareTo(a.totalRecaudado()));
        return resultado;
    }

    public static List<VentaAlbumDto> construirVentasPorAlbumConCatalogo(List<ProductoMusica> catalogo, List<DetalleVenta> detalles) {
        Map<Long, ProductoMusica> prodMap = new LinkedHashMap<>();
        for (ProductoMusica p : catalogo) {
            if (p.getId_producto() != null) {
                prodMap.put(p.getId_producto(), p);
            }
        }
        Map<Long, Integer> udsMap = new HashMap<>();
        Map<Long, Set<Long>> txMap = new HashMap<>();
        Map<Long, BigDecimal> recMap = new HashMap<>();
        Map<Long, LocalDateTime> ultimaMap = new HashMap<>();

        for (DetalleVenta d : detalles) {
            ProductoMusica p = d.getProducto();
            if (p == null || p.getId_producto() == null) continue;
            Long pid = p.getId_producto();
            prodMap.putIfAbsent(pid, p);

            int cant = d.getCantidad() != null ? d.getCantidad() : 0;
            udsMap.put(pid, udsMap.getOrDefault(pid, 0) + cant);
            if (d.getVenta() != null) {
                if (d.getVenta().getId_venta() != null) {
                    txMap.computeIfAbsent(pid, k -> new HashSet<>()).add(d.getVenta().getId_venta());
                }
                LocalDateTime fh = d.getVenta().getFecha_hora();
                if (fh != null && (!ultimaMap.containsKey(pid) || fh.isAfter(ultimaMap.get(pid)))) {
                    ultimaMap.put(pid, fh);
                }
            }
            recMap.put(pid, recMap.getOrDefault(pid, BigDecimal.ZERO).add(safeMoney(d.getSubtotal())));
        }

        List<VentaAlbumDto> resultado = new ArrayList<>();
        for (Map.Entry<Long, ProductoMusica> entry : prodMap.entrySet()) {
            Long pid = entry.getKey();
            ProductoMusica p = entry.getValue();
            LocalDateTime ultima = ultimaMap.get(pid);
            resultado.add(new VentaAlbumDto(
                    pid,
                    p.getSku(),
                    p.getTitulo(),
                    nombreArtistaDeProducto(p),
                    nombreDiscograficaDeProducto(p),
                    normalizarFormato(p.getFormato()),
                    p.getEstado() != null ? p.getEstado() : "ACTIVO",
                    p.getStock() != null ? p.getStock() : 0,
                    safeMoney(p.getPrecio_venta()),
                    udsMap.getOrDefault(pid, 0),
                    txMap.getOrDefault(pid, Collections.emptySet()).size(),
                    recMap.getOrDefault(pid, BigDecimal.ZERO),
                    ultima != null ? ultima.format(FECHA_HORA_FMT) : "Sin ventas"
            ));
        }

        resultado.sort((a, b) -> {
            int cmp = b.totalRecaudado().compareTo(a.totalRecaudado());
            return cmp != 0 ? cmp : a.titulo().compareToIgnoreCase(b.titulo());
        });
        return resultado;
    }

    public static List<VentaMovimientoDto> construirMovimientosVenta(List<DetalleVenta> detalles) {
        List<VentaMovimientoDto> movimientos = new ArrayList<>();
        for (DetalleVenta d : detalles) {
            ProductoMusica p = d.getProducto();
            if (p == null) continue;
            String factura = (d.getVenta() != null && d.getVenta().getCodigo_factura() != null)
                    ? d.getVenta().getCodigo_factura() : "FAC-N/A";
            LocalDateTime fh = d.getVenta() != null ? d.getVenta().getFecha_hora() : null;
            String fecha = fh != null ? fh.format(FECHA_HORA_FMT) : "-";
            String fechaDetalle = fh != null ? fh.format(FECHA_HORA_DETALLE_FMT) : "-";
            movimientos.add(new VentaMovimientoDto(
                    factura,
                    fh,
                    fecha,
                    fechaDetalle,
                    nombreArtistaDeProducto(p),
                    nombreDiscograficaDeProducto(p),
                    p.getTitulo(),
                    p.getSku(),
                    normalizarFormato(p.getFormato()),
                    d.getCantidad() != null ? d.getCantidad() : 0,
                    safeMoney(d.getPrecio_unitario()),
                    safeMoney(d.getSubtotal())
            ));
        }
        return movimientos;
    }

    public static List<VentaFechaResumenDto> construirResumenPorFecha(List<DetalleVenta> detalles) {
        Map<LocalDate, Set<Long>> txPorDia = new LinkedHashMap<>();
        Map<LocalDate, Integer> udsPorDia = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> recPorDia = new LinkedHashMap<>();
        Map<LocalDate, Set<String>> fmtsPorDia = new LinkedHashMap<>();

        for (DetalleVenta d : detalles) {
            if (d.getVenta() == null || d.getVenta().getFecha_hora() == null || d.getProducto() == null) {
                continue;
            }
            LocalDate dia = d.getVenta().getFecha_hora().toLocalDate();
            if (d.getVenta().getId_venta() != null) {
                txPorDia.computeIfAbsent(dia, k -> new HashSet<>()).add(d.getVenta().getId_venta());
            } else {
                txPorDia.computeIfAbsent(dia, k -> new HashSet<>());
            }
            int cant = d.getCantidad() != null ? d.getCantidad() : 0;
            udsPorDia.put(dia, udsPorDia.getOrDefault(dia, 0) + cant);
            recPorDia.put(dia, recPorDia.getOrDefault(dia, BigDecimal.ZERO).add(safeMoney(d.getSubtotal())));
            fmtsPorDia.computeIfAbsent(dia, k -> new LinkedHashSet<>()).add(normalizarFormato(d.getProducto().getFormato()));
        }

        List<LocalDate> diasOrdenados = new ArrayList<>(udsPorDia.keySet());
        diasOrdenados.sort(Comparator.reverseOrder());

        List<VentaFechaResumenDto> resumen = new ArrayList<>();
        for (LocalDate dia : diasOrdenados) {
            resumen.add(new VentaFechaResumenDto(
                    dia,
                    dia.format(FECHA_DIA_FMT),
                    txPorDia.getOrDefault(dia, Collections.emptySet()).size(),
                    udsPorDia.getOrDefault(dia, 0),
                    recPorDia.getOrDefault(dia, BigDecimal.ZERO),
                    new ArrayList<>(fmtsPorDia.getOrDefault(dia, Collections.emptySet()))
            ));
        }
        return resumen;
    }

    public static String nombreArtistaDeProducto(ProductoMusica p) {
        if (p.getArtista() != null && p.getArtista().getNombre_comercial() != null && !p.getArtista().getNombre_comercial().isBlank()) {
            return p.getArtista().getNombre_comercial();
        }
        return SpotifyClientHelper.extraerArtistaDeTitulo(p.getTitulo());
    }

    public static String nombreDiscograficaDeProducto(ProductoMusica p) {
        if (p.getDiscografica() != null && p.getDiscografica().getNombre_comercial() != null && !p.getDiscografica().getNombre_comercial().isBlank()) {
            return p.getDiscografica().getNombre_comercial();
        }
        return "Independiente";
    }

    public static String normalizarFormato(String formato) {
        return formato != null ? formato.trim().toUpperCase() : "OTRO";
    }

    public static BigDecimal safeMoney(BigDecimal val) {
        return val != null ? val : BigDecimal.ZERO;
    }
}
