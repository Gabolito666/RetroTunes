package com.crud_relacional.com.controlador;

import com.crud_relacional.com.entidades.ArtistaEmpresa;
import com.crud_relacional.com.entidades.DetalleVenta;
import com.crud_relacional.com.entidades.ProductoMusica;
import com.crud_relacional.com.entidades.Usuario;
import com.crud_relacional.com.entidades.Venta;
import com.crud_relacional.com.repositorio.ArtistaEmpresaRepository;
import com.crud_relacional.com.repositorio.DetalleVentaRepository;
import com.crud_relacional.com.repositorio.ProductoMusicaRepository;
import com.crud_relacional.com.repositorio.VentaRepository;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/artista")
public class ArtistaController {

    private final VentaRepository ventaRepository;
    private final DetalleVentaRepository detalleVentaRepository;
    private final ProductoMusicaRepository productoMusicaRepository;
    private final ArtistaEmpresaRepository artistaEmpresaRepository;
    private final SpotifyClientHelper spotifyClientHelper;

    public ArtistaController(VentaRepository ventaRepository,
                             DetalleVentaRepository detalleVentaRepository,
                             ProductoMusicaRepository productoMusicaRepository,
                             ArtistaEmpresaRepository artistaEmpresaRepository,
                             SpotifyClientHelper spotifyClientHelper) {
        this.ventaRepository = ventaRepository;
        this.detalleVentaRepository = detalleVentaRepository;
        this.productoMusicaRepository = productoMusicaRepository;
        this.artistaEmpresaRepository = artistaEmpresaRepository;
        this.spotifyClientHelper = spotifyClientHelper;
    }

    private boolean tienePermisoArtista(HttpSession session) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        if (usuario == null) {
            usuario = (Usuario) session.getAttribute("usuario");
        }
        if (usuario == null || usuario.getRol() == null) return false;
        String rol = usuario.getRol().getNombre_rol();
        return "ARTISTA".equalsIgnoreCase(rol) || "DISCOGRAFICA".equalsIgnoreCase(rol) || "ADMIN".equalsIgnoreCase(rol);
    }

    private Usuario obtenerUsuarioActual(HttpSession session) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        if (usuario == null) {
            usuario = (Usuario) session.getAttribute("usuario");
        }
        return usuario;
    }

    private ArtistaEmpresa obtenerOCrearArtistaEmpresa(Usuario usuario) {
        return artistaEmpresaRepository.findByUsuario(usuario).orElseGet(() -> {
            String tipo = (usuario.getRol() != null && "DISCOGRAFICA".equalsIgnoreCase(usuario.getRol().getNombre_rol()))
                    ? "DISCOGRAFICA" : "ARTISTA";
            ArtistaEmpresa nueva = new ArtistaEmpresa(
                    usuario.getNombre_completo(),
                    tipo,
                    "Perfil artístico registrado en RetroTunes Archivo Analógico.",
                    null,
                    usuario
            );
            return artistaEmpresaRepository.save(nueva);
        });
    }

    @GetMapping({"/reportes", "/reportes/ventas"})
    @Transactional(readOnly = true)
    public String panelReportesArtista(@RequestParam(value = "formato", required = false, defaultValue = "TODOS") String formato,
                                       @RequestParam(value = "productoId", required = false) Long productoId,
                                       @RequestParam(value = "fechaDesde", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
                                       @RequestParam(value = "fechaHasta", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
                                       @RequestParam(value = "artistaId", required = false) Long artistaId,
                                       HttpSession session,
                                       Model model) {
        Usuario usuario = obtenerUsuarioActual(session);
        if (usuario == null) {
            return "redirect:/login";
        }

        String rol = ReporteVentasHelper.obtenerRol(usuario);
        if ("DISCOGRAFICA".equalsIgnoreCase(rol)) {
            return "redirect:/discografica/reportes";
        }
        if (!"ARTISTA".equalsIgnoreCase(rol) && !"ADMIN".equalsIgnoreCase(rol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        boolean esAdmin = "ADMIN".equalsIgnoreCase(rol);
        ArtistaEmpresa artistaEmpresa = resolverArtistaParaReporte(usuario, esAdmin, artistaId);
        if (artistaEmpresa == null) {
            model.addAttribute("sinArtista", true);
            return "artista/reportes";
        }

        String formatoNorm = (formato != null && !formato.isBlank()) ? formato.trim().toUpperCase() : "TODOS";
        Long idArtista = artistaEmpresa.getId_entidad();

        List<ProductoMusica> todosProductosArtista = productoMusicaRepository.findInventarioByArtista(idArtista, "TODOS");
        List<ProductoMusica> catalogoFiltrado = productoMusicaRepository.findInventarioByArtista(idArtista, formatoNorm).stream()
                .filter(p -> productoId == null || (p.getId_producto() != null && p.getId_producto().equals(productoId)))
                .toList();

        List<DetalleVenta> ventasFiltradas = detalleVentaRepository.findVentasByArtista(idArtista, formatoNorm, productoId).stream()
                .filter(d -> dentroDeRangoFecha(d, fechaDesde, fechaHasta))
                .toList();

        List<ReporteVentasHelper.VentaFormatoDto> ventasPorTipo = ReporteVentasHelper.construirVentasPorFormato(ventasFiltradas);
        List<ReporteVentasHelper.VentaAlbumDto> ventasPorAlbum = ReporteVentasHelper.construirVentasPorAlbumConCatalogo(catalogoFiltrado, ventasFiltradas);
        List<ReporteVentasHelper.VentaFechaResumenDto> ventasPorFecha = ReporteVentasHelper.construirResumenPorFecha(ventasFiltradas);
        List<ReporteVentasHelper.VentaMovimientoDto> movimientosVenta = ReporteVentasHelper.construirMovimientosVenta(ventasFiltradas);

        int unidadesVendidas = ventasFiltradas.stream().mapToInt(d -> d.getCantidad() != null ? d.getCantidad() : 0).sum();
        BigDecimal ingresosTotales = ventasFiltradas.stream()
                .map(d -> ReporteVentasHelper.safeMoney(d.getSubtotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal regaliaEstimada70 = ingresosTotales.multiply(new BigDecimal("0.70")).setScale(2, RoundingMode.HALF_UP);
        int stockTotalCatalogo = catalogoFiltrado.stream().mapToInt(p -> p.getStock() != null ? p.getStock() : 0).sum();
        String ultimaFechaCompra = ventasPorFecha.isEmpty() ? "Sin compras registradas" : ventasPorFecha.get(0).fechaTexto();

        if (esAdmin) {
            model.addAttribute("todosArtistas", artistaEmpresaRepository.findByTipoEntidad("ARTISTA"));
        }

        model.addAttribute("esAdmin", esAdmin);
        model.addAttribute("usuario", usuario);
        model.addAttribute("artistaEmpresa", artistaEmpresa);
        model.addAttribute("formatoFiltro", formatoNorm);
        model.addAttribute("productoIdFiltro", productoId);
        model.addAttribute("fechaDesdeFiltro", fechaDesde);
        model.addAttribute("fechaHastaFiltro", fechaHasta);
        model.addAttribute("albumesArtista", todosProductosArtista);

        model.addAttribute("totalReferencias", catalogoFiltrado.size());
        model.addAttribute("stockTotalCatalogo", stockTotalCatalogo);
        model.addAttribute("unidadesVendidas", unidadesVendidas);
        model.addAttribute("ingresosTotales", ingresosTotales);
        model.addAttribute("regaliaEstimada70", regaliaEstimada70);
        model.addAttribute("ultimaFechaCompra", ultimaFechaCompra);
        model.addAttribute("totalDiasConVentas", ventasPorFecha.size());

        model.addAttribute("ventasPorTipo", ventasPorTipo);
        model.addAttribute("ventasPorAlbum", ventasPorAlbum);
        model.addAttribute("ventasPorFecha", ventasPorFecha);
        model.addAttribute("movimientosVenta", movimientosVenta);

        return "artista/reportes";
    }

    private ArtistaEmpresa resolverArtistaParaReporte(Usuario usuario, boolean esAdmin, Long artistaId) {
        if (!esAdmin) {
            return obtenerOCrearArtistaEmpresa(usuario);
        }
        List<ArtistaEmpresa> todos = artistaEmpresaRepository.findByTipoEntidad("ARTISTA");
        if (todos.isEmpty()) return null;
        if (artistaId != null) {
            return todos.stream()
                    .filter(a -> a.getId_entidad().equals(artistaId))
                    .findFirst()
                    .orElse(todos.get(0));
        }
        return todos.get(0);
    }

    private boolean dentroDeRangoFecha(DetalleVenta detalle, LocalDate desde, LocalDate hasta) {
        if (desde == null && hasta == null) return true;
        if (detalle.getVenta() == null || detalle.getVenta().getFecha_hora() == null) return false;
        LocalDate fechaCompra = detalle.getVenta().getFecha_hora().toLocalDate();
        if (desde != null && fechaCompra.isBefore(desde)) return false;
        if (hasta != null && fechaCompra.isAfter(hasta)) return false;
        return true;
    }

    @GetMapping("/propuestas")
    public String listarPropuestas(HttpSession session, Model model) {
        if (!tienePermisoArtista(session)) {
            return "redirect:/login";
        }

        Usuario usuario = obtenerUsuarioActual(session);
        ArtistaEmpresa artistaEmpresa = obtenerOCrearArtistaEmpresa(usuario);

        List<ProductoMusica> misPropuestas = productoMusicaRepository.findByArtistaOrDiscografica(artistaEmpresa);

        model.addAttribute("usuario", usuario);
        model.addAttribute("artistaEmpresa", artistaEmpresa);
        model.addAttribute("propuestas", misPropuestas);
        model.addAttribute("totalPropuestas", misPropuestas.size());

        return "artista/propuestas";
    }

    @PostMapping("/propuestas")
    public String enviarPropuesta(@RequestParam("titulo") String titulo,
                                  @RequestParam("formato") String formato,
                                  @RequestParam("precio_venta") BigDecimal precioVenta,
                                  @RequestParam(value = "stock_propuesto", defaultValue = "50") Integer stockPropuesto,
                                  @RequestParam(value = "spotify_album_id", required = false) String spotifyAlbumId,
                                  @RequestParam(value = "imagen_url", required = false) String imagenUrl,
                                  HttpSession session,
                                  RedirectAttributes redirectAttributes) {
        if (!tienePermisoArtista(session)) {
            return "redirect:/login";
        }

        if (titulo == null || titulo.trim().isBlank()) {
            redirectAttributes.addFlashAttribute("error", "El título del álbum o lanzamiento es obligatorio.");
            return "redirect:/artista/propuestas";
        }

        if (formato == null || (!"VINILO".equalsIgnoreCase(formato) && !"CASSETTE".equalsIgnoreCase(formato) && !"CD".equalsIgnoreCase(formato))) {
            redirectAttributes.addFlashAttribute("error", "El formato físico debe ser Vinilo, Cassette o CD.");
            return "redirect:/artista/propuestas";
        }

        if (precioVenta == null || precioVenta.compareTo(BigDecimal.ZERO) <= 0) {
            redirectAttributes.addFlashAttribute("error", "El precio de venta debe ser mayor a cero.");
            return "redirect:/artista/propuestas";
        }

        Usuario usuario = obtenerUsuarioActual(session);
        ArtistaEmpresa artistaEmpresa = obtenerOCrearArtistaEmpresa(usuario);

        String cleanId = SpotifyClientHelper.sanitizarAlbumId(spotifyAlbumId);
        String cover = imagenUrl;
        String fecha = null;

        if (cleanId != null && !cleanId.isBlank()) {
            if (cover == null || cover.isBlank()) {
                cover = spotifyClientHelper.obtenerCaratula(cleanId);
            }
            fecha = spotifyClientHelper.obtenerFechaLanzamiento(cleanId);
        }

        ProductoMusica propuesta = new ProductoMusica();
        propuesta.setTitulo(titulo.trim());
        propuesta.setFormato(formato.trim().toUpperCase());
        propuesta.setPrecio_venta(precioVenta);
        propuesta.setPrecio_alquiler_dia(BigDecimal.ZERO);
        propuesta.setStock(stockPropuesto != null && stockPropuesto > 0 ? stockPropuesto : 50);
        propuesta.setSpotify_album_id(cleanId);
        propuesta.setImagen_url(cover);
        propuesta.setFecha_lanzamiento(fecha);

        // REQUISITO SDD: Registro con status 'PENDIENTE_APROBACION' asociado a su 'id_artista' / 'id_discografica'
        propuesta.setEstado("PENDIENTE_APROBACION");
        if (usuario.getRol() != null && "DISCOGRAFICA".equalsIgnoreCase(usuario.getRol().getNombre_rol())) {
            propuesta.setDiscografica(artistaEmpresa);
            String artistaTitulo = SpotifyClientHelper.extraerArtistaDeTitulo(propuesta.getTitulo());
            if (artistaTitulo != null && !artistaTitulo.isBlank() && !"Artista Independiente".equalsIgnoreCase(artistaTitulo)) {
                ArtistaEmpresa artistaEnt = artistaEmpresaRepository.findArtistaByNombreExacto(artistaTitulo)
                        .orElseGet(() -> artistaEmpresaRepository.save(
                                new ArtistaEmpresa(artistaTitulo, "ARTISTA", "Artista del catálogo RetroTunes (" + artistaTitulo + ").", null, null)));
                propuesta.setArtista(artistaEnt);
            }
        } else {
            propuesta.setArtista(artistaEmpresa);
        }

        productoMusicaRepository.save(propuesta);

        redirectAttributes.addFlashAttribute("mensajeExito",
                "Propuesta '" + propuesta.getTitulo() + "' registrada con éxito bajo estado PENDIENTE_APROBACION (SKU: " + propuesta.getSku() + ").");
        return "redirect:/artista/propuestas";
    }

    @GetMapping("/liquidacion")
    public String liquidacion(HttpSession session, Model model) {
        if (!tienePermisoArtista(session)) {
            return "redirect:/login";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        BigDecimal totalVentas = ventaRepository.sumTotalVentas();

        // 70% neto para creadores / 30% administración y custodia física
        BigDecimal regalia70 = totalVentas.multiply(new BigDecimal("0.70")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tienda30 = totalVentas.subtract(regalia70);

        model.addAttribute("usuario", usuario);
        model.addAttribute("totalVentas", totalVentas);
        model.addAttribute("regalia70", regalia70);
        model.addAttribute("tienda30", tienda30);

        return "artista/liquidacion";
    }

    @GetMapping("/liquidacion/docx")
    public void descargarLiquidacionWord(HttpSession session, HttpServletResponse response) throws Exception {
        if (!tienePermisoArtista(session)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        BigDecimal totalVentas = ventaRepository.sumTotalVentas();
        BigDecimal regalia70 = totalVentas.multiply(new BigDecimal("0.70")).setScale(2, RoundingMode.HALF_UP);

        byte[] wordBytes = DocumentoWordHelper.generarLiquidacionRegalias(usuario, totalVentas, regalia70);

        response.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        response.setHeader("Content-Disposition", "attachment; filename=\"liquidacion-regalias-" + usuario.getId_usuario() + ".docx\"");
        response.setContentLength(wordBytes.length);
        response.getOutputStream().write(wordBytes);
        response.getOutputStream().flush();
    }

    @GetMapping("/estado-cuenta/docx")
    public void descargarEstadoCuentaWord(HttpSession session, HttpServletResponse response) throws Exception {
        if (!tienePermisoArtista(session)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        Usuario usuario = obtenerUsuarioActual(session);
        List<Venta> todasVentas = ventaRepository.findAll();
        BigDecimal totalVentas = ventaRepository.sumTotalVentas();
        BigDecimal regalia70 = totalVentas.multiply(new BigDecimal("0.70")).setScale(2, RoundingMode.HALF_UP);

        byte[] docxBytes = DocumentoWordHelper.generarEstadoDeCuentaWord(usuario, todasVentas, totalVentas, regalia70);

        response.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        response.setHeader("Content-Disposition", "attachment; filename=\"estado-cuenta-ventas-" + usuario.getId_usuario() + ".docx\"");
        response.setContentLength(docxBytes.length);
        response.getOutputStream().write(docxBytes);
        response.getOutputStream().flush();
    }
}
