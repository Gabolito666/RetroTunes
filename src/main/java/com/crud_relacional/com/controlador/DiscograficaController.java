package com.crud_relacional.com.controlador;

import com.crud_relacional.com.entidades.ArtistaEmpresa;
import com.crud_relacional.com.entidades.DetalleVenta;
import com.crud_relacional.com.entidades.ProductoMusica;
import com.crud_relacional.com.entidades.Usuario;
import com.crud_relacional.com.repositorio.ArtistaEmpresaRepository;
import com.crud_relacional.com.repositorio.DetalleVentaRepository;
import com.crud_relacional.com.repositorio.ProductoMusicaRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.*;

@Controller
@RequestMapping("/discografica")
public class DiscograficaController {

    public record ArtistaResumenDto(
            Long idArtista,
            String nombreArtista,
            int totalReferencias,
            int stockTotal,
            int stockVinilo,
            int stockCassette,
            int stockCd,
            int unidadesVendidas,
            BigDecimal ingresosVentas,
            List<String> formatosDisponibles
    ) {}

    private final ArtistaEmpresaRepository artistaEmpresaRepository;
    private final ProductoMusicaRepository productoMusicaRepository;
    private final DetalleVentaRepository detalleVentaRepository;

    public DiscograficaController(ArtistaEmpresaRepository artistaEmpresaRepository,
                                  ProductoMusicaRepository productoMusicaRepository,
                                  DetalleVentaRepository detalleVentaRepository) {
        this.artistaEmpresaRepository = artistaEmpresaRepository;
        this.productoMusicaRepository = productoMusicaRepository;
        this.detalleVentaRepository = detalleVentaRepository;
    }

    private ArtistaEmpresa resolverDiscografica(Usuario usuario, Long discograficaIdParam) {
        String rol = ReporteVentasHelper.obtenerRol(usuario);
        if ("ADMIN".equalsIgnoreCase(rol)) {
            List<ArtistaEmpresa> todas = artistaEmpresaRepository.findByTipoEntidad("DISCOGRAFICA");
            if (todas.isEmpty()) return null;
            if (discograficaIdParam != null) {
                return todas.stream()
                        .filter(d -> d.getId_entidad().equals(discograficaIdParam))
                        .findFirst()
                        .orElse(todas.get(0));
            }
            return todas.get(0);
        }

        return artistaEmpresaRepository.findByUsuario(usuario).orElseGet(() -> {
            String nombre = (usuario.getRazon_social() != null && !usuario.getRazon_social().isBlank())
                    ? usuario.getRazon_social().trim()
                    : usuario.getNombre_completo();
            String bio = (usuario.getNit() != null && !usuario.getNit().isBlank())
                    ? "Razón Social: " + nombre + " | NIT: " + usuario.getNit().trim()
                    : "Sello discográfico registrado en RetroTunes.";
            return artistaEmpresaRepository.save(new ArtistaEmpresa(nombre, "DISCOGRAFICA", bio, null, usuario));
        });
    }

    @GetMapping({"/reportes", "/reportes/inventario", "/reportes/ventas", "/reportes/artistas"})
    @Transactional(readOnly = true)
    public String panelReportes(@RequestParam(value = "formato", required = false, defaultValue = "TODOS") String formato,
                                @RequestParam(value = "artistaId", required = false) Long artistaId,
                                @RequestParam(value = "discograficaId", required = false) Long discograficaId,
                                HttpSession session,
                                Model model) {
        Usuario usuario = ReporteVentasHelper.obtenerUsuarioActual(session);
        if (usuario == null) {
            return "redirect:/login";
        }

        String rol = ReporteVentasHelper.obtenerRol(usuario);
        if (!"DISCOGRAFICA".equalsIgnoreCase(rol) && !"ADMIN".equalsIgnoreCase(rol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        boolean esAdmin = "ADMIN".equalsIgnoreCase(rol);
        ArtistaEmpresa discografica = resolverDiscografica(usuario, discograficaId);
        if (discografica == null) {
            model.addAttribute("sinDiscografica", true);
            return "discografica/reportes";
        }

        String formatoNorm = (formato != null && !formato.isBlank()) ? formato.trim().toUpperCase() : "TODOS";
        Long idDisc = discografica.getId_entidad();

        List<ProductoMusica> todoInventario = productoMusicaRepository.findInventarioByDiscografica(idDisc, "TODOS", null);
        List<DetalleVenta> todasVentas = detalleVentaRepository.findVentasByDiscografica(idDisc, "TODOS", null);

        List<ProductoMusica> inventarioFiltrado = productoMusicaRepository.findInventarioByDiscografica(idDisc, formatoNorm, artistaId);
        List<DetalleVenta> ventasFiltradas = detalleVentaRepository.findVentasByDiscografica(idDisc, formatoNorm, artistaId);

        List<ArtistaEmpresa> artistasCatalogo = artistaEmpresaRepository.findArtistasByDiscografica(idDisc);
        List<ArtistaResumenDto> resumenArtistas = construirResumenArtistas(todoInventario, todasVentas);
        List<ReporteVentasHelper.VentaFormatoDto> ventasPorFormato = ReporteVentasHelper.construirVentasPorFormato(ventasFiltradas);
        List<ReporteVentasHelper.VentaAlbumDto> ventasPorAlbum = ReporteVentasHelper.construirVentasPorAlbum(ventasFiltradas);
        List<ReporteVentasHelper.VentaMovimientoDto> movimientosVenta = ReporteVentasHelper.construirMovimientosVenta(ventasFiltradas);

        Map<String, Integer> stockGlobalPorFormato = calcularStockPorFormato(todoInventario);
        int stockFiltradoTotal = inventarioFiltrado.stream().mapToInt(p -> p.getStock() != null ? p.getStock() : 0).sum();
        BigDecimal valorizacionFiltrada = inventarioFiltrado.stream()
                .map(p -> ReporteVentasHelper.safeMoney(p.getPrecio_venta()).multiply(BigDecimal.valueOf(p.getStock() != null ? p.getStock() : 0)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int unidadesVendidasFiltradas = ventasFiltradas.stream().mapToInt(d -> d.getCantidad() != null ? d.getCantidad() : 0).sum();
        BigDecimal ingresosFiltrados = ventasFiltradas.stream()
                .map(d -> ReporteVentasHelper.safeMoney(d.getSubtotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (esAdmin) {
            model.addAttribute("todasDiscograficas", artistaEmpresaRepository.findByTipoEntidad("DISCOGRAFICA"));
        }

        model.addAttribute("esAdmin", esAdmin);
        model.addAttribute("usuario", usuario);
        model.addAttribute("discografica", discografica);
        model.addAttribute("formatoFiltro", formatoNorm);
        model.addAttribute("artistaIdFiltro", artistaId);
        model.addAttribute("artistasCatalogo", artistasCatalogo);

        model.addAttribute("totalArtistas", resumenArtistas.size());
        model.addAttribute("totalReferencias", todoInventario.size());
        model.addAttribute("stockGlobalPorFormato", stockGlobalPorFormato);
        model.addAttribute("stockTotalGlobal", stockGlobalPorFormato.values().stream().mapToInt(Integer::intValue).sum());

        model.addAttribute("resumenArtistas", resumenArtistas);
        model.addAttribute("inventario", inventarioFiltrado);
        model.addAttribute("stockFiltradoTotal", stockFiltradoTotal);
        model.addAttribute("valorizacionFiltrada", valorizacionFiltrada);

        model.addAttribute("ventasPorFormato", ventasPorFormato);
        model.addAttribute("ventasPorAlbum", ventasPorAlbum);
        model.addAttribute("movimientosVenta", movimientosVenta);
        model.addAttribute("unidadesVendidasFiltradas", unidadesVendidasFiltradas);
        model.addAttribute("ingresosFiltrados", ingresosFiltrados);

        return "discografica/reportes";
    }

    private Map<String, Integer> calcularStockPorFormato(List<ProductoMusica> productos) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (String f : ReporteVentasHelper.FORMATOS_MUSICA) {
            map.put(f, 0);
        }
        for (ProductoMusica p : productos) {
            String fmt = ReporteVentasHelper.normalizarFormato(p.getFormato());
            int stk = p.getStock() != null ? p.getStock() : 0;
            map.put(fmt, map.getOrDefault(fmt, 0) + stk);
        }
        return map;
    }

    private List<ArtistaResumenDto> construirResumenArtistas(List<ProductoMusica> inventario, List<DetalleVenta> ventas) {
        Map<String, List<ProductoMusica>> invPorArtista = new LinkedHashMap<>();
        Map<String, Long> idPorArtista = new HashMap<>();

        for (ProductoMusica p : inventario) {
            String nombre = ReporteVentasHelper.nombreArtistaDeProducto(p);
            invPorArtista.computeIfAbsent(nombre, k -> new ArrayList<>()).add(p);
            if (p.getArtista() != null) {
                idPorArtista.putIfAbsent(nombre, p.getArtista().getId_entidad());
            }
        }

        Map<String, List<DetalleVenta>> ventasPorArtista = new HashMap<>();
        for (DetalleVenta d : ventas) {
            if (d.getProducto() != null) {
                String nombre = ReporteVentasHelper.nombreArtistaDeProducto(d.getProducto());
                ventasPorArtista.computeIfAbsent(nombre, k -> new ArrayList<>()).add(d);
            }
        }

        List<ArtistaResumenDto> resultado = new ArrayList<>();
        for (Map.Entry<String, List<ProductoMusica>> entry : invPorArtista.entrySet()) {
            String artista = entry.getKey();
            List<ProductoMusica> prods = entry.getValue();

            int stockTotal = 0;
            int stockVin = 0;
            int stockCas = 0;
            int stockCd = 0;
            Set<String> formatos = new LinkedHashSet<>();

            for (ProductoMusica p : prods) {
                int stk = p.getStock() != null ? p.getStock() : 0;
                String fmt = ReporteVentasHelper.normalizarFormato(p.getFormato());
                formatos.add(fmt);
                stockTotal += stk;
                switch (fmt) {
                    case "VINILO" -> stockVin += stk;
                    case "CASSETTE" -> stockCas += stk;
                    case "CD" -> stockCd += stk;
                    default -> {}
                }
            }

            List<DetalleVenta> ventasArt = ventasPorArtista.getOrDefault(artista, Collections.emptyList());
            int udsVendidas = ventasArt.stream().mapToInt(d -> d.getCantidad() != null ? d.getCantidad() : 0).sum();
            BigDecimal ingresos = ventasArt.stream()
                    .map(d -> ReporteVentasHelper.safeMoney(d.getSubtotal()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            resultado.add(new ArtistaResumenDto(
                    idPorArtista.get(artista),
                    artista,
                    prods.size(),
                    stockTotal,
                    stockVin,
                    stockCas,
                    stockCd,
                    udsVendidas,
                    ingresos,
                    new ArrayList<>(formatos)
            ));
        }

        resultado.sort((a, b) -> b.ingresosVentas().compareTo(a.ingresosVentas()));
        return resultado;
    }
}
