package com.crud_relacional.com.controlador;

import com.crud_relacional.com.entidades.ArtistaEmpresa;
import com.crud_relacional.com.entidades.ProductoMusica;
import com.crud_relacional.com.entidades.Usuario;
import com.crud_relacional.com.repositorio.ArtistaEmpresaRepository;
import com.crud_relacional.com.repositorio.ProductoMusicaRepository;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Controller
@RequestMapping("/catalogo")
public class CatalogoController {

    private static final int TAMANO_PAGINA_DEFAULT = 12;
    private static final int TAMANO_PAGINA_MAX = 48;

    private final ProductoMusicaRepository productoMusicaRepository;
    private final ArtistaEmpresaRepository artistaEmpresaRepository;
    private final SpotifyClientHelper spotifyClientHelper;
    private final SpotifyMetadataSyncHelper spotifyMetadataSyncHelper;

    public CatalogoController(ProductoMusicaRepository productoMusicaRepository,
                              ArtistaEmpresaRepository artistaEmpresaRepository,
                              SpotifyClientHelper spotifyClientHelper,
                              SpotifyMetadataSyncHelper spotifyMetadataSyncHelper) {
        this.productoMusicaRepository = productoMusicaRepository;
        this.artistaEmpresaRepository = artistaEmpresaRepository;
        this.spotifyClientHelper = spotifyClientHelper;
        this.spotifyMetadataSyncHelper = spotifyMetadataSyncHelper;
    }

    @GetMapping
    public String listar(@RequestParam(value = "formato", required = false, defaultValue = "TODOS") String formato,
                         @RequestParam(value = "artista", required = false) String artista,
                         @RequestParam(value = "precioMin", required = false) BigDecimal precioMin,
                         @RequestParam(value = "precioMax", required = false) BigDecimal precioMax,
                         @RequestParam(value = "page", required = false, defaultValue = "0") int page,
                         @RequestParam(value = "size", required = false, defaultValue = "12") int size,
                         @RequestParam(value = "creado", required = false) String creado,
                         @RequestParam(value = "eliminado", required = false) String eliminado,
                         @RequestParam(value = "compraExitosa", required = false) String compraExitosa,
                         @RequestParam(value = "factura", required = false) String factura,
                         Model model) {
        String fmt = formato != null ? formato.trim().toUpperCase() : "TODOS";
        if (fmt.isBlank()) {
            fmt = "TODOS";
        }
        String filtroArtista = (artista != null && !artista.isBlank()) ? artista.trim() : null;
        boolean tieneFiltroDinamico = filtroArtista != null || precioMin != null || precioMax != null;

        int pageSeguro = Math.max(0, page);
        int sizeSeguro = (size < 1 || size > TAMANO_PAGINA_MAX) ? TAMANO_PAGINA_DEFAULT : size;

        Page<ProductoMusica> pagina = consultarPaginaCatalogo(
                fmt, filtroArtista, precioMin, precioMax, tieneFiltroDinamico, PageRequest.of(pageSeguro, sizeSeguro)
        );
        if (pagina.getTotalPages() > 0 && pageSeguro >= pagina.getTotalPages()) {
            pageSeguro = pagina.getTotalPages() - 1;
            pagina = consultarPaginaCatalogo(
                    fmt, filtroArtista, precioMin, precioMax, tieneFiltroDinamico, PageRequest.of(pageSeguro, sizeSeguro)
            );
        }

        String formatoNormalizado = (!tieneFiltroDinamico && !List.of("VINILO", "CASSETTE", "CD", "EQUIPO_SONIDO").contains(fmt))
                ? "TODOS"
                : fmt;

        int totalPaginas = pagina.getTotalPages();
        long totalProductos = pagina.getTotalElements();
        long itemInicio = totalProductos == 0 ? 0 : ((long) pageSeguro * sizeSeguro) + 1;
        long itemFin = totalProductos == 0 ? 0 : itemInicio + pagina.getNumberOfElements() - 1;

        model.addAttribute("productos", pagina.getContent());
        model.addAttribute("pagina", pagina);
        model.addAttribute("paginaActual", pageSeguro);
        model.addAttribute("totalPaginas", totalPaginas);
        model.addAttribute("totalProductos", totalProductos);
        model.addAttribute("tamanoPagina", sizeSeguro);
        model.addAttribute("itemInicio", itemInicio);
        model.addAttribute("itemFin", itemFin);
        model.addAttribute("paginasVisibles", calcularVentanaPaginas(pageSeguro, totalPaginas));
        model.addAttribute("formatoActual", formatoNormalizado);
        model.addAttribute("artistaFiltro", filtroArtista);
        model.addAttribute("precioMinFiltro", precioMin);
        model.addAttribute("precioMaxFiltro", precioMax);
        if (creado != null) {
            model.addAttribute("mensajeExito", "Producto musical publicado exitosamente en el catálogo.");
        }
        if (eliminado != null) {
            model.addAttribute("mensajeExito", "Producto eliminado exitosamente del catálogo.");
        }
        if (compraExitosa != null && factura != null) {
            model.addAttribute("mensajeCompra", "¡Compra procesada con éxito! Factura generada: " + factura);
        }

        return "catalogo/listar";
    }

    private Page<ProductoMusica> consultarPaginaCatalogo(String fmt,
                                                         String filtroArtista,
                                                         BigDecimal precioMin,
                                                         BigDecimal precioMax,
                                                         boolean tieneFiltroDinamico,
                                                         Pageable pageable) {
        if (tieneFiltroDinamico) {
            return productoMusicaRepository.buscarDinamico(fmt, filtroArtista, precioMin, precioMax, pageable);
        }
        return switch (fmt) {
            case "VINILO", "CASSETTE", "CD" -> productoMusicaRepository.findByFormato(fmt, pageable);
            case "EQUIPO_SONIDO" -> productoMusicaRepository.findSoloEquipos(pageable);
            // SEPARACIÓN ESTRICTA: Exclusivamente formatos físicos de música (VINILO, CASSETTE, CD).
            default -> productoMusicaRepository.findSoloMusica(pageable);
        };
    }

    private List<Integer> calcularVentanaPaginas(int paginaActual, int totalPaginas) {
        List<Integer> paginas = new ArrayList<>();
        if (totalPaginas <= 0) {
            return paginas;
        }
        int inicio = Math.max(0, paginaActual - 2);
        int fin = Math.min(totalPaginas - 1, inicio + 4);
        if (fin - inicio < 4) {
            inicio = Math.max(0, fin - 4);
        }
        for (int i = inicio; i <= fin; i++) {
            paginas.add(i);
        }
        return paginas;
    }

    @GetMapping("/vinilos")
    public String listarVinilos(@RequestParam(value = "page", required = false, defaultValue = "0") int page,
                                @RequestParam(value = "size", required = false, defaultValue = "12") int size,
                                @RequestParam(value = "creado", required = false) String creado,
                                @RequestParam(value = "eliminado", required = false) String eliminado,
                                Model model) {
        return listar("VINILO", null, null, null, page, size, creado, eliminado, null, null, model);
    }

    @GetMapping("/cassettes")
    public String listarCassettes(@RequestParam(value = "page", required = false, defaultValue = "0") int page,
                                  @RequestParam(value = "size", required = false, defaultValue = "12") int size,
                                  @RequestParam(value = "creado", required = false) String creado,
                                  @RequestParam(value = "eliminado", required = false) String eliminado,
                                  Model model) {
        return listar("CASSETTE", null, null, null, page, size, creado, eliminado, null, null, model);
    }

    @GetMapping("/cds")
    public String listarCds(@RequestParam(value = "page", required = false, defaultValue = "0") int page,
                            @RequestParam(value = "size", required = false, defaultValue = "12") int size,
                            @RequestParam(value = "creado", required = false) String creado,
                            @RequestParam(value = "eliminado", required = false) String eliminado,
                            Model model) {
        return listar("CD", null, null, null, page, size, creado, eliminado, null, null, model);
    }

    @GetMapping("/equipos")
    public String listarEquipos(@RequestParam(value = "page", required = false, defaultValue = "0") int page,
                                @RequestParam(value = "size", required = false, defaultValue = "12") int size,
                                @RequestParam(value = "creado", required = false) String creado,
                                @RequestParam(value = "eliminado", required = false) String eliminado,
                                Model model) {
        return listar("EQUIPO_SONIDO", null, null, null, page, size, creado, eliminado, null, null, model);
    }

    @GetMapping({"/detalle/{id}", "/{id}"})
    public String verDetalle(@PathVariable("id") Long id,
                             @RequestParam(value = "formato", required = false) String formatoOrigen,
                             @RequestParam(value = "actualizado", required = false) String actualizado,
                             Model model) {
        Optional<ProductoMusica> opt = productoMusicaRepository.findById(id);
        if (opt.isEmpty()) {
            return "redirect:/catalogo";
        }
        ProductoMusica producto = opt.get();

        // Preservación contextual de formato de origen para retorno navegacional
        String formatoRetorno = (formatoOrigen != null && !formatoOrigen.isBlank()) 
                ? formatoOrigen.trim().toUpperCase() 
                : producto.getFormato();

        String cleanId = SpotifyClientHelper.sanitizarAlbumId(producto.getSpotify_album_id());
        boolean sincronizar = false;
        if (cleanId != null && !cleanId.equals(producto.getSpotify_album_id())) {
            producto.setSpotify_album_id(cleanId);
            sincronizar = true;
        }

        // Eliminación estricta de imágenes de stock (Unsplash)
        if (producto.getImagen_url() != null && producto.getImagen_url().contains("unsplash")) {
            producto.setImagen_url(null);
            sincronizar = true;
        }

        // Servir inmediatamente desde caché en memoria o datos locales/BD sin bloquear el hilo HTTP (A5)
        SpotifyClientHelper.AlbumDto album = spotifyClientHelper.obtenerAlbumDesdeCache(cleanId)
                .orElseGet(() -> spotifyClientHelper.construirAlbumDesdeDatosLocales(
                        cleanId,
                        producto.getTitulo(),
                        producto.getFormato(),
                        producto.getImagen_url(),
                        producto.getFecha_lanzamiento()
                ));

        String spotifyArtistName = album.artista();
        String spotifyCoverUrl = album.imagenUrl();
        String spotifyFecha = album.fechaLanzamiento();

        if (spotifyCoverUrl != null && !spotifyCoverUrl.isBlank() && !spotifyCoverUrl.contains("unsplash")) {
            if (producto.getImagen_url() == null || !producto.getImagen_url().equals(spotifyCoverUrl)) {
                producto.setImagen_url(spotifyCoverUrl);
                sincronizar = true;
            }
        }

        if (spotifyFecha != null && !spotifyFecha.isBlank()) {
            boolean esPink = SpotifyClientHelper.esPinkFloyd(producto.getTitulo());
            boolean fechaErronea = producto.getFecha_lanzamiento() == null
                    || producto.getFecha_lanzamiento().isBlank()
                    || ("1973-03-01".equals(producto.getFecha_lanzamiento()) && !esPink);

            if (fechaErronea || (!spotifyFecha.equals(producto.getFecha_lanzamiento()) && (!"1973-03-01".equals(spotifyFecha) || esPink))) {
                producto.setFecha_lanzamiento(spotifyFecha);
                sincronizar = true;
            }
        }

        if (sincronizar) {
            try {
                productoMusicaRepository.save(producto);
            } catch (Exception ignored) {
            }
        }

        // Solo si aún faltan datos críticos tras leer BD/caché/mapas locales, sincronizar en segundo plano (@Async)
        if (SpotifyClientHelper.necesitaRefrescoRemoto(
                cleanId, producto.getTitulo(), producto.getImagen_url(), producto.getFecha_lanzamiento())) {
            spotifyMetadataSyncHelper.sincronizarProductoAsync(producto.getId_producto());
        }

        model.addAttribute("producto", producto);
        model.addAttribute("albumSpotify", album);
        model.addAttribute("spotifyArtistName", spotifyArtistName);
        model.addAttribute("spotifyCoverUrl", spotifyCoverUrl);
        model.addAttribute("formatoOrigen", formatoRetorno);
        if (actualizado != null) {
            model.addAttribute("mensajeExito", "Ficha técnica y metadatos del producto actualizados exitosamente.");
        }

        return "catalogo/detalle";
    }

    public static String extraerSpotifyAlbumId(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String trimmed = input.trim();
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(?:album[/:]|^)([a-zA-Z0-9]{22})(?:[/?&#]|$)");
        java.util.regex.Matcher matcher = pattern.matcher(trimmed);
        if (matcher.find()) {
            return matcher.group(1);
        }
        if (trimmed.matches("^[a-zA-Z0-9]{20,24}$")) {
            return trimmed;
        }
        return trimmed;
    }

    public static String extraerAppleMusicAnimatedArtwork(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String trimmed = input.trim();
        // 1. Extraer URL de video .mp4 si viene embebido en un parámetro o query string
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(https?://[^\\s\"'<>&=]+\\.mp4(?:\\?[^\\s\"'<>]*)?)", java.util.regex.Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher matcher = pattern.matcher(trimmed);
        if (matcher.find()) {
            return matcher.group(1);
        }
        // 2. Enlace directo de video .mp4 (Apple Music Artwork Finder, Apple CDN, etc.)
        if (trimmed.toLowerCase().endsWith(".mp4")) {
            return trimmed;
        }
        return trimmed;
    }

    @GetMapping("/nuevo")
    public String mostrarFormularioNuevo(HttpSession session, Model model) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");

        if (usuario == null) {
            return "redirect:/login";
        }

        String nombreRol = usuario.getRol() != null ? usuario.getRol().getNombre_rol() : "";
        if (!"ADMIN".equalsIgnoreCase(nombreRol) && !"DISCOGRAFICA".equalsIgnoreCase(nombreRol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        model.addAttribute("producto", new ProductoMusica());
        return "catalogo/nuevo";
    }

    private String guardarFotoEquipo(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            return null;
        }

        try {
            Path uploadsDir = Paths.get("uploads", "equipos");
            if (!Files.exists(uploadsDir)) {
                Files.createDirectories(uploadsDir);
            }

            String originalFilename = archivo.getOriginalFilename();
            String extension = ".jpg";
            if (originalFilename != null && originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase();
            }

            String fileName = "eqp-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) + extension;
            Path destino = uploadsDir.resolve(fileName);
            Files.copy(archivo.getInputStream(), destino, StandardCopyOption.REPLACE_EXISTING);

            // Copia secundaria a static/img/equipos para redundancia en classpath
            try {
                Path staticDir = Paths.get("src", "main", "resources", "static", "img", "equipos");
                if (!Files.exists(staticDir)) {
                    Files.createDirectories(staticDir);
                }
                Files.copy(destino, staticDir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);

                Path targetDir = Paths.get("target", "classes", "static", "img", "equipos");
                if (Files.exists(targetDir.getParent())) {
                    if (!Files.exists(targetDir)) {
                        Files.createDirectories(targetDir);
                    }
                    Files.copy(destino, targetDir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception ignored) {
            }

            return "/uploads/equipos/" + fileName;
        } catch (Exception e) {
            return null;
        }
    }

    @PostMapping("/nuevo")
    public String procesarNuevo(@Valid @ModelAttribute("producto") ProductoMusica producto,
                                BindingResult bindingResult,
                                @RequestParam(value = "imagenArchivo", required = false) MultipartFile imagenArchivo,
                                HttpSession session,
                                Model model) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        if (usuario == null) {
            usuario = (Usuario) session.getAttribute("usuario");
        }

        if (usuario == null) {
            return "redirect:/login";
        }

        String nombreRol = "";
        if (usuario.getRol() != null) {
            nombreRol = usuario.getRol().getNombre_rol() != null ? usuario.getRol().getNombre_rol() : usuario.getRol().getNombreRol();
        }
        if (!"ADMIN".equalsIgnoreCase(nombreRol) && !"DISCOGRAFICA".equalsIgnoreCase(nombreRol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        // Generación automática del SKU en servidor si se deja en blanco, o validación si se especifica manualmente
        if (producto.getSku() == null || producto.getSku().isBlank()) {
            String nuevoSku;
            do {
                nuevoSku = ProductoMusica.generarSkuAutomatico(producto.getFormato());
            } while (productoMusicaRepository.existsBySku(nuevoSku));
            producto.setSku(nuevoSku);
        } else {
            String skuLimpio = producto.getSku().trim().toUpperCase();
            producto.setSku(skuLimpio);
            if (productoMusicaRepository.existsBySku(skuLimpio)) {
                bindingResult.rejectValue("sku", "error.producto", "El SKU ya se encuentra registrado en el inventario.");
            }
        }

        boolean esEquipoSonido = "EQUIPO_SONIDO".equalsIgnoreCase(producto.getFormato());

        if (esEquipoSonido) {
            // Los equipos de sonido son objetos físicos, no álbumes musicales
            producto.setSpotify_album_id(null);
            producto.setAnimatedArtworkUrl(null);
            producto.setAnimated_artwork_url(null);
            producto.setFecha_lanzamiento(null);

            if (imagenArchivo != null && !imagenArchivo.isEmpty()) {
                String rutaSubida = guardarFotoEquipo(imagenArchivo);
                if (rutaSubida != null) {
                    producto.setImagenUrl(rutaSubida);
                    producto.setImagen_url(rutaSubida);
                }
            }
        } else {
            // Soporte y extracción de Animated Artwork (.mp4) de Apple Music para formatos musicales
            if (producto.getAnimatedArtworkUrl() != null && !producto.getAnimatedArtworkUrl().isBlank()) {
                producto.setAnimatedArtworkUrl(extraerAppleMusicAnimatedArtwork(producto.getAnimatedArtworkUrl()));
            } else if (producto.getAnimated_artwork_url() != null && !producto.getAnimated_artwork_url().isBlank()) {
                producto.setAnimatedArtworkUrl(extraerAppleMusicAnimatedArtwork(producto.getAnimated_artwork_url()));
            }

            // Soporte para enlaces de Spotify con extracción automática de carátula y fecha de lanzamiento
            if (producto.getSpotify_album_id() != null && !producto.getSpotify_album_id().isBlank()) {
                String extractedId = extraerSpotifyAlbumId(producto.getSpotify_album_id());
                producto.setSpotify_album_id(extractedId);

                SpotifyClientHelper.AlbumDto dto = spotifyClientHelper.obtenerAlbum(extractedId, producto.getTitulo(), producto.getFormato(), null);

                String caratulaApi = spotifyClientHelper.obtenerCaratula(extractedId);
                if (caratulaApi != null && !caratulaApi.isBlank() && !caratulaApi.contains("unsplash")) {
                    producto.setImagenUrl(caratulaApi);
                } else if (dto != null && dto.imagenUrl() != null && !dto.imagenUrl().isBlank() && !dto.imagenUrl().contains("unsplash")) {
                    producto.setImagenUrl(dto.imagenUrl());
                }

                // Extracción automática de la fecha de lanzamiento de Spotify API
                String fechaApi = spotifyClientHelper.obtenerFechaLanzamiento(extractedId);
                if (fechaApi != null && !fechaApi.isBlank()) {
                    producto.setFecha_lanzamiento(fechaApi);
                } else if (dto != null && dto.fechaLanzamiento() != null && !dto.fechaLanzamiento().isBlank()) {
                    producto.setFecha_lanzamiento(dto.fechaLanzamiento());
                }
            }
        }

        if (bindingResult.hasErrors()) {
            return "catalogo/nuevo";
        }

        try {
            producto.setSku(producto.getSku().trim().toUpperCase());
            producto.setFormato(producto.getFormato().toUpperCase());
            if ("DISCOGRAFICA".equalsIgnoreCase(nombreRol)) {
                final Usuario usuarioFinal = usuario;
                ArtistaEmpresa disc = artistaEmpresaRepository.findByUsuario(usuarioFinal).orElseGet(() -> {
                    String nombre = (usuarioFinal.getRazon_social() != null && !usuarioFinal.getRazon_social().isBlank())
                            ? usuarioFinal.getRazon_social().trim() : usuarioFinal.getNombre_completo();
                    return artistaEmpresaRepository.save(new ArtistaEmpresa(nombre, "DISCOGRAFICA", null, null, usuarioFinal));
                });
                producto.setDiscografica(disc);

                String artistaTitulo = SpotifyClientHelper.extraerArtistaDeTitulo(producto.getTitulo());
                if (artistaTitulo != null && !artistaTitulo.isBlank() && !"Artista Independiente".equalsIgnoreCase(artistaTitulo)) {
                    ArtistaEmpresa artistaEnt = artistaEmpresaRepository.findArtistaByNombreExacto(artistaTitulo)
                            .orElseGet(() -> artistaEmpresaRepository.save(
                                    new ArtistaEmpresa(artistaTitulo, "ARTISTA", "Artista del catálogo RetroTunes (" + artistaTitulo + ").", null, null)));
                    producto.setArtista(artistaEnt);
                }
            }
            productoMusicaRepository.save(producto);
        } catch (Exception e) {
            model.addAttribute("mensajeError", "Error al guardar el producto: " + e.getMessage());
            return "catalogo/nuevo";
        }

        return "redirect:/catalogo?creado=true";
    }

    @GetMapping("/editar/{id}")
    public String mostrarFormularioEditar(@PathVariable("id") Long id, HttpSession session, Model model) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        if (usuario == null) {
            usuario = (Usuario) session.getAttribute("usuario");
        }
        if (usuario == null) {
            return "redirect:/login";
        }

        String nombreRol = usuario.getRol() != null ? usuario.getRol().getNombre_rol() : "";
        if (!"ADMIN".equalsIgnoreCase(nombreRol) && !"DISCOGRAFICA".equalsIgnoreCase(nombreRol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        Optional<ProductoMusica> opt = productoMusicaRepository.findById(id);
        if (opt.isEmpty()) {
            return "redirect:/catalogo";
        }

        model.addAttribute("producto", opt.get());
        return "catalogo/editar";
    }

    @PostMapping("/editar/{id}")
    public String procesarEdicion(@PathVariable("id") Long id,
                                  @Valid @ModelAttribute("producto") ProductoMusica producto,
                                  BindingResult bindingResult,
                                  @RequestParam(value = "imagenArchivo", required = false) MultipartFile imagenArchivo,
                                  HttpSession session,
                                  Model model) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        if (usuario == null) {
            usuario = (Usuario) session.getAttribute("usuario");
        }
        if (usuario == null) {
            return "redirect:/login";
        }

        String nombreRol = usuario.getRol() != null ? usuario.getRol().getNombre_rol() : "";
        if (!"ADMIN".equalsIgnoreCase(nombreRol) && !"DISCOGRAFICA".equalsIgnoreCase(nombreRol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        if (bindingResult.hasErrors()) {
            return "catalogo/editar";
        }

        Optional<ProductoMusica> opt = productoMusicaRepository.findById(id);
        if (opt.isEmpty()) {
            return "redirect:/catalogo";
        }

        ProductoMusica existente = opt.get();
        existente.setTitulo(producto.getTitulo());
        existente.setFormato(producto.getFormato().toUpperCase());
        existente.setPrecio_venta(producto.getPrecio_venta());
        existente.setPrecio_alquiler_dia(producto.getPrecio_alquiler_dia());
        existente.setStock(producto.getStock());

        boolean esEquipoSonido = "EQUIPO_SONIDO".equalsIgnoreCase(existente.getFormato());

        if (esEquipoSonido) {
            // Objeto físico: Limpiar metadatos de streaming musical
            existente.setSpotify_album_id(null);
            existente.setAnimatedArtworkUrl(null);
            existente.setAnimated_artwork_url(null);
            existente.setFecha_lanzamiento(null);

            if (imagenArchivo != null && !imagenArchivo.isEmpty()) {
                String rutaSubida = guardarFotoEquipo(imagenArchivo);
                if (rutaSubida != null) {
                    existente.setImagenUrl(rutaSubida);
                    existente.setImagen_url(rutaSubida);
                }
            } else if (producto.getImagen_url() != null && !producto.getImagen_url().isBlank()) {
                existente.setImagenUrl(producto.getImagen_url().trim());
                existente.setImagen_url(producto.getImagen_url().trim());
            }
        } else {
            // Soporte y extracción de Animated Artwork (.mp4) de Apple Music
            if (producto.getAnimatedArtworkUrl() != null && !producto.getAnimatedArtworkUrl().isBlank()) {
                existente.setAnimatedArtworkUrl(extraerAppleMusicAnimatedArtwork(producto.getAnimatedArtworkUrl()));
            } else if (producto.getAnimated_artwork_url() != null && !producto.getAnimated_artwork_url().isBlank()) {
                existente.setAnimatedArtworkUrl(extraerAppleMusicAnimatedArtwork(producto.getAnimated_artwork_url()));
            }

            if (producto.getSpotify_album_id() != null && !producto.getSpotify_album_id().isBlank()) {
                String extractedId = extraerSpotifyAlbumId(producto.getSpotify_album_id());
                existente.setSpotify_album_id(extractedId);

                SpotifyClientHelper.AlbumDto dto = spotifyClientHelper.obtenerAlbum(extractedId, existente.getTitulo(), existente.getFormato(), null);

                String caratulaApi = spotifyClientHelper.obtenerCaratula(extractedId);
                if (caratulaApi != null && !caratulaApi.isBlank()) {
                    existente.setImagenUrl(caratulaApi);
                } else if (dto != null && dto.imagenUrl() != null && !dto.imagenUrl().isBlank()) {
                    existente.setImagenUrl(dto.imagenUrl());
                }

                // Extracción automática de la fecha de lanzamiento de Spotify API
                String fechaApi = spotifyClientHelper.obtenerFechaLanzamiento(extractedId);
                if (fechaApi != null && !fechaApi.isBlank()) {
                    existente.setFecha_lanzamiento(fechaApi);
                } else if (dto != null && dto.fechaLanzamiento() != null && !dto.fechaLanzamiento().isBlank()) {
                    existente.setFecha_lanzamiento(dto.fechaLanzamiento());
                }
            } else if (producto.getFecha_lanzamiento() != null && !producto.getFecha_lanzamiento().isBlank()) {
                existente.setFecha_lanzamiento(producto.getFecha_lanzamiento().trim());
            }
        }

        productoMusicaRepository.save(existente);
        return "redirect:/catalogo/" + id + "?actualizado=true";
    }

    @GetMapping("/eliminar/{id}")
    public String eliminarProducto(@PathVariable("id") Long id, HttpSession session, RedirectAttributes redirectAttributes) {
        Usuario usuario = (Usuario) session.getAttribute("usuarioLogueado");
        if (usuario == null) {
            return "redirect:/login";
        }

        String nombreRol = usuario.getRol() != null ? usuario.getRol().getNombre_rol() : "";
        if (!"ADMIN".equalsIgnoreCase(nombreRol)) {
            return "redirect:/catalogo?errorPermisos=true";
        }

        Optional<ProductoMusica> opt = productoMusicaRepository.findById(id);
        if (opt.isPresent()) {
            try {
                productoMusicaRepository.delete(opt.get());
                redirectAttributes.addFlashAttribute("mensajeExito", "Producto eliminado exitosamente del catálogo.");
            } catch (Exception e) {
                ProductoMusica p = opt.get();
                p.setStock(0);
                productoMusicaRepository.save(p);
                redirectAttributes.addFlashAttribute("mensajeExito", "El producto cuenta con registros contables vinculados; su stock fue actualizado a 0.");
            }
        }
        return "redirect:/catalogo";
    }
}
