package com.example.app;

import com.crud_relacional.com.entidades.ProductoMusica;
import com.crud_relacional.com.repositorio.ProductoMusicaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb_catalogo_opt;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CatalogoOptimizacionTests {

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private ProductoMusicaRepository productoMusicaRepository;

    private MockMvc mockMvc;
    private ProductoMusica productoConMedia;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(wac).build();

        // Sembrar suficientes productos musicales (> 12) para validar paginación multipágina
        for (int i = 1; i <= 15; i++) {
            ProductoMusica p = new ProductoMusica(
                    "VIN-OPT-" + String.format("%03d", i),
                    "Test Album Optimización " + i,
                    "VINILO",
                    new BigDecimal("29.90"),
                    new BigDecimal("3.50"),
                    10,
                    "0ETFjACtuP2ADo6LFhL6HN",
                    "https://i.scdn.co/image/test-cover-" + i + ".jpg",
                    i == 1 ? "https://cdn.example.com/animated-" + i + ".mp4" : null
            );
            ProductoMusica saved = productoMusicaRepository.save(p);
            if (i == 1) {
                productoConMedia = saved;
            }
        }
    }

    @Test
    @DisplayName("A1: Paginación real en /catalogo limita a 12 por página y preserva filtros")
    void testPaginacionCatalogoYPreservacionFiltros() throws Exception {
        MvcResult page0Result = mockMvc.perform(get("/catalogo"))
                .andExpect(status().isOk())
                .andExpect(view().name("catalogo/listar"))
                .andExpect(model().attribute("paginaActual", 0))
                .andExpect(model().attribute("tamanoPagina", 12))
                .andExpect(content().string(containsString("Paginación del catálogo")))
                .andReturn();

        @SuppressWarnings("unchecked")
        List<ProductoMusica> productosPage0 = (List<ProductoMusica>) page0Result.getModelAndView().getModel().get("productos");
        assertNotNull(productosPage0);
        assertEquals(12, productosPage0.size(), "La página 0 debe contener exactamente 12 productos");
        assertTrue(productosPage0.stream().noneMatch(p -> "EQUIPO_SONIDO".equals(p.getFormato())),
                "El catálogo musical no debe incluir equipos de sonido");

        Integer totalPaginas = (Integer) page0Result.getModelAndView().getModel().get("totalPaginas");
        assertNotNull(totalPaginas);
        assertTrue(totalPaginas >= 2, "Debe haber al menos 2 páginas");

        // Página 1 y preservación de filtro dinámico
        MvcResult filteredResult = mockMvc.perform(get("/catalogo")
                        .param("formato", "VINILO")
                        .param("artista", "Test Album Optimización")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaActual", 1))
                .andExpect(model().attribute("formatoActual", "VINILO"))
                .andExpect(model().attribute("artistaFiltro", "Test Album Optimización"))
                .andExpect(content().string(containsString("artista=Test%20Album%20Optimizaci%C3%B3n")))
                .andReturn();

        @SuppressWarnings("unchecked")
        List<ProductoMusica> filtradosPage1 = (List<ProductoMusica>) filteredResult.getModelAndView().getModel().get("productos");
        assertEquals(5, filtradosPage1.size());

        // Página fuera de rango se ajusta a la última página válida
        mockMvc.perform(get("/catalogo").param("page", "999").param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaActual", totalPaginas - 1));
    }

    @Test
    @DisplayName("A1: Sobrecargas Pageable en ProductoMusicaRepository funcionan correctamente")
    void testRepositorioPageable() {
        Page<ProductoMusica> musicaPage = productoMusicaRepository.findSoloMusica(PageRequest.of(0, 6));
        assertEquals(6, musicaPage.getContent().size());
        assertTrue(musicaPage.getTotalElements() >= 15);

        Page<ProductoMusica> filtradaPage = productoMusicaRepository.buscarDinamico(
                "VINILO", "Optimización", new BigDecimal("20.00"), new BigDecimal("40.00"), PageRequest.of(1, 5));
        assertEquals(5, filtradaPage.getContent().size());
        assertEquals(15, filtradaPage.getTotalElements());
    }

    @Test
    @DisplayName("A2: Catálogo usa Facade ligero de Spotify sin iframes embebidos en carga inicial")
    void testSpotifyFacadeSinIframesIniciales() throws Exception {
        mockMvc.perform(get("/catalogo")
                        .param("artista", "Test Album Optimización 1")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<iframe"))))
                .andExpect(content().string(not(containsString("open.spotify.com/embed"))))
                .andExpect(content().string(containsString("btn-spotify-facade")))
                .andExpect(content().string(containsString("data-spotify-id=\"0ETFjACtuP2ADo6LFhL6HN\"")))
                .andExpect(content().string(containsString("id=\"spotifyFloatingPlayer\"")));
    }

    @Test
    @DisplayName("A3: Portadas animadas en catálogo usan preload=none, poster estático y data-src diferido")
    void testLazyVideoYPosterEnCatalogoYDetalle() throws Exception {
        mockMvc.perform(get("/catalogo")
                        .param("artista", "Test Album Optimización 1")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("preload=\"none\"")))
                .andExpect(content().string(containsString("data-src=\"https://cdn.example.com/animated-1.mp4\"")))
                .andExpect(content().string(containsString("poster=\"https://i.scdn.co/image/test-cover-1.jpg\"")))
                .andExpect(content().string(not(containsString("preload=\"auto\""))));

        // En detalle mantiene reproducción directa pero con poster estático añadido
        mockMvc.perform(get("/catalogo/detalle/" + productoConMedia.getId_producto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("poster=\"")))
                .andExpect(content().string(containsString("src=\"https://cdn.example.com/animated-1.mp4\"")));
    }

    @Test
    @DisplayName("A4: Layout elimina jsessionid, aplica defer a scripts y carga fuentes/iconos sin bloqueo")
    void testLayoutNoBloqueanteYSinJsessionId() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(";jsessionid="))))
                .andExpect(content().string(containsString("media=\"print\" onload=\"this.media='all'\"")))
                .andExpect(content().string(containsString("bootstrap.bundle.min.js\" defer></script>")))
                .andExpect(content().string(containsString("/js/main.js\" defer></script>")));
    }

    @Test
    @DisplayName("A5: Endpoint ligero /health responde 200 UP y detalle sirve datos locales sin bloqueo")
    void testHealthCheckYDetalleLocal() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        var albumLocal = new com.crud_relacional.com.controlador.SpotifyClientHelper()
                .construirAlbumDesdeDatosLocales(
                        "0ETFjACtuP2ADo6LFhL6HN",
                        "Test Album Optimización 1",
                        "VINILO",
                        "https://i.scdn.co/image/test-cover-1.jpg",
                        "1969-09-26"
                );
        assertEquals("Test Album Optimización 1", albumLocal.artista());
        assertEquals("1969-09-26", albumLocal.fechaLanzamiento());
        assertEquals("https://i.scdn.co/image/test-cover-1.jpg", albumLocal.imagenUrl());
        assertFalse(com.crud_relacional.com.controlador.SpotifyClientHelper.necesitaRefrescoRemoto(
                "0ETFjACtuP2ADo6LFhL6HN",
                "Test Album Optimización 1",
                "https://i.scdn.co/image/test-cover-1.jpg",
                "1969-09-26"
        ));
        assertTrue(com.crud_relacional.com.controlador.SpotifyClientHelper.necesitaRefrescoRemoto(
                "0ETFjACtuP2ADo6LFhL6HN",
                "Test Album Optimización 1",
                null,
                null
        ));
    }

    @Test
    @DisplayName("Equipos de Sonido (/alquileres): Muestra solo EQUIPO_SONIDO con stock > 0 y excluye catálogo musical")
    void testEquiposDeSonidoSoloDisponiblesSinMusica() throws Exception {
        ProductoMusica equipoDisponible = new ProductoMusica(
                "EQP-DISP-001",
                "Tornamesa Disponible Test",
                "EQUIPO_SONIDO",
                new BigDecimal("299.00"),
                new BigDecimal("25.00"),
                4,
                null
        );
        ProductoMusica equipoAgotado = new ProductoMusica(
                "EQP-AGOT-002",
                "Amplificador Agotado Test",
                "EQUIPO_SONIDO",
                new BigDecimal("499.00"),
                new BigDecimal("35.00"),
                0,
                null
        );
        productoMusicaRepository.save(equipoDisponible);
        productoMusicaRepository.save(equipoAgotado);

        MvcResult result = mockMvc.perform(get("/alquileres"))
                .andExpect(status().isOk())
                .andExpect(view().name("alquileres/reserva"))
                .andExpect(content().string(containsString("Tornamesa Disponible Test")))
                .andExpect(content().string(not(containsString("Amplificador Agotado Test"))))
                .andExpect(content().string(not(containsString("Test Album Optimización 1"))))
                .andReturn();

        @SuppressWarnings("unchecked")
        List<ProductoMusica> equipos = (List<ProductoMusica>) result.getModelAndView().getModel().get("equipos");
        assertNotNull(equipos);
        assertFalse(equipos.isEmpty());
        assertTrue(equipos.stream().allMatch(p -> "EQUIPO_SONIDO".equals(p.getFormato()) && p.getStock() > 0),
                "El menú Equipos de Sonido debe contener exclusivamente equipos de sonido con stock > 0");
    }
}
