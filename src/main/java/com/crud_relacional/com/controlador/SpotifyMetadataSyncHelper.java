package com.crud_relacional.com.controlador;

import com.crud_relacional.com.entidades.ProductoMusica;
import com.crud_relacional.com.repositorio.ProductoMusicaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SpotifyMetadataSyncHelper {

    private static final Logger log = LoggerFactory.getLogger(SpotifyMetadataSyncHelper.class);

    private final ProductoMusicaRepository productoMusicaRepository;
    private final SpotifyClientHelper spotifyClientHelper;
    private final Set<Long> productosEnSincronizacion = ConcurrentHashMap.newKeySet();

    public SpotifyMetadataSyncHelper(ProductoMusicaRepository productoMusicaRepository,
                                     SpotifyClientHelper spotifyClientHelper) {
        this.productoMusicaRepository = productoMusicaRepository;
        this.spotifyClientHelper = spotifyClientHelper;
    }

    @Async
    public void sincronizarProductoAsync(Long productoId) {
        if (productoId == null || !productosEnSincronizacion.add(productoId)) {
            return;
        }
        try {
            productoMusicaRepository.findById(productoId).ifPresent(this::actualizarProductoDesdeSpotify);
        } catch (Exception e) {
            log.debug("Aviso al sincronizar producto {} en segundo plano: {}", productoId, e.getMessage());
        } finally {
            productosEnSincronizacion.remove(productoId);
        }
    }

    @Async
    public void sincronizarCatalogoEnSegundoPlano() {
        try {
            List<ProductoMusica> existentes = productoMusicaRepository.findAll();
            for (ProductoMusica producto : existentes) {
                actualizarProductoDesdeSpotify(producto);
            }
        } catch (Exception e) {
            log.warn("Aviso al sincronizar catálogo en segundo plano: {}", e.getMessage());
        }
    }

    private void actualizarProductoDesdeSpotify(ProductoMusica producto) {
        boolean modificado = false;

        if (producto.getImagen_url() != null && producto.getImagen_url().contains("unsplash")) {
            producto.setImagen_url(null);
            modificado = true;
        }

        String cleanId = SpotifyClientHelper.sanitizarAlbumId(producto.getSpotify_album_id());
        if (cleanId != null && !cleanId.equals(producto.getSpotify_album_id())) {
            producto.setSpotify_album_id(cleanId);
            modificado = true;
        }

        if (SpotifyClientHelper.necesitaRefrescoRemoto(
                cleanId, producto.getTitulo(), producto.getImagen_url(), producto.getFecha_lanzamiento())) {
            SpotifyClientHelper.AlbumDto album = spotifyClientHelper.obtenerAlbum(
                    cleanId,
                    producto.getTitulo(),
                    producto.getFormato(),
                    producto.getImagen_url()
            );

            String coverUrl = album.imagenUrl();
            if (coverUrl != null && !coverUrl.isBlank() && !coverUrl.contains("unsplash")
                    && !coverUrl.equals(producto.getImagen_url())) {
                producto.setImagen_url(coverUrl);
                modificado = true;
            }

            String fecha = album.fechaLanzamiento();
            if (fecha != null && !fecha.isBlank()) {
                boolean esPink = SpotifyClientHelper.esPinkFloyd(producto.getTitulo());
                boolean fechaErronea = producto.getFecha_lanzamiento() == null
                        || producto.getFecha_lanzamiento().isBlank()
                        || ("1973-03-01".equals(producto.getFecha_lanzamiento()) && !esPink);
                if (fechaErronea && (!"1973-03-01".equals(fecha) || esPink)) {
                    producto.setFecha_lanzamiento(fecha);
                    modificado = true;
                }
            }
        }

        if (modificado) {
            productoMusicaRepository.save(producto);
        }
    }
}
