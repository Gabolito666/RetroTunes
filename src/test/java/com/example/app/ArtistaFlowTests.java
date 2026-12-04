package com.example.app;

import com.crud_relacional.com.entidades.*;
import com.crud_relacional.com.repositorio.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb_artista;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ArtistaFlowTests {

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ArtistaEmpresaRepository artistaEmpresaRepository;

    @Autowired
    private ProductoMusicaRepository productoMusicaRepository;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Usuario artistaUser;
    private Usuario clienteUser;
    private ArtistaEmpresa artistaEntity;
    private ProductoMusica albumVinilo;
    private ProductoMusica albumCassette;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac).build();

        Rol rolArt = rolRepository.findByNombre_rol(Rol.ROLE_ARTISTA).orElseThrow();
        Rol rolCli = rolRepository.findByNombre_rol(Rol.ROLE_CLIENTE).orElseThrow();

        artistaUser = usuarioRepository.save(new Usuario(
                "Charly Artista Test",
                "charly.test@retrotunes.com",
                passwordEncoder.encode("Secret123!"),
                "+54 11 5555 0000",
                true,
                rolArt
        ));

        artistaEntity = artistaEmpresaRepository.save(new ArtistaEmpresa(
                "Charly Artista Test",
                "ARTISTA",
                "Rock argentino de prueba",
                null,
                artistaUser
        ));

        clienteUser = usuarioRepository.save(new Usuario(
                "Cliente Artista Test",
                "cli.artista@retrotunes.com",
                passwordEncoder.encode("Secret123!"),
                "+57 300 222 3333",
                true,
                rolCli
        ));

        albumVinilo = new ProductoMusica("VIN-ART-01", "Charly Artista Test - Clics Modernos (Vinilo)", "VINILO",
                new BigDecimal("40.00"), new BigDecimal("5.00"), 10, null);
        albumVinilo.setArtista(artistaEntity);
        albumVinilo = productoMusicaRepository.save(albumVinilo);

        albumCassette = new ProductoMusica("CAS-ART-02", "Charly Artista Test - Piano Bar (Cassette)", "CASSETTE",
                new BigDecimal("22.00"), new BigDecimal("2.50"), 7, null);
        albumCassette.setArtista(artistaEntity);
        albumCassette = productoMusicaRepository.save(albumCassette);

        Venta ventaNov = new Venta("FAC-ART-001", LocalDateTime.of(2026, 11, 10, 15, 30), new BigDecimal("80.00"), "TARJETA_CREDITO", clienteUser);
        ventaNov.agregarDetalle(new DetalleVenta(ventaNov, albumVinilo, 2, new BigDecimal("40.00"), new BigDecimal("80.00")));
        ventaRepository.save(ventaNov);

        Venta ventaDic = new Venta("FAC-ART-002", LocalDateTime.of(2026, 12, 1, 18, 45), new BigDecimal("22.00"), "PSE", clienteUser);
        ventaDic.agregarDetalle(new DetalleVenta(ventaDic, albumCassette, 1, new BigDecimal("22.00"), new BigDecimal("22.00")));
        ventaRepository.save(ventaDic);
    }

    private MockHttpSession sessionFor(Usuario u) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("usuarioLogueado", u);
        session.setAttribute("usuario", u);
        return session;
    }

    @Test
    @DisplayName("UI Artista: Oculta menús de Mis Compras, Mis Alquileres, Carrito y opciones de compra/reserva")
    void testUiHidesMenusAndPurchaseRentalButtonsForArtista() throws Exception {
        MockHttpSession session = sessionFor(artistaUser);

        mockMvc.perform(get("/catalogo").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Mis Compras"))))
                .andExpect(content().string(not(containsString("Mis Alquileres"))))
                .andExpect(content().string(not(containsString("id=\"cartNavButton\""))))
                .andExpect(content().string(not(containsString("btn-add-cart-ajax"))))
                .andExpect(content().string(containsString("/artista/reportes")));

        mockMvc.perform(get("/catalogo/detalle/" + albumVinilo.getId_producto()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/compras/carrito/agregar"))))
                .andExpect(content().string(not(containsString("Alquilar (Reserva por días)"))))
                .andExpect(content().string(containsString("MODO ARTISTA")));

        mockMvc.perform(get("/alquileres").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Reservar este Equipo"))))
                .andExpect(content().string(not(containsString("Confirmar Reserva"))))
                .andExpect(content().string(containsString("Reservas y Alquileres Deshabilitados")));
    }

    @Test
    @DisplayName("Backend Artista: Bloquea carrito, checkout, mis-compras, mis-reservas y reservas POST")
    void testBackendBlocksCartCheckoutAndRentalsForArtista() throws Exception {
        MockHttpSession session = sessionFor(artistaUser);

        mockMvc.perform(get("/compras/carrito").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        mockMvc.perform(get("/compras/mis-compras").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        mockMvc.perform(get("/compras/historial").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        mockMvc.perform(get("/compras/checkout").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        mockMvc.perform(post("/compras/carrito/agregar").session(session)
                        .param("idProducto", String.valueOf(albumVinilo.getId_producto()))
                        .param("cantidad", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        MvcResult ajaxRes = mockMvc.perform(post("/compras/carrito/agregar-ajax").session(session)
                        .param("idProducto", String.valueOf(albumVinilo.getId_producto()))
                        .param("cantidad", "1"))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(ajaxRes.getResponse().getContentAsString().contains("\"success\":false"));

        mockMvc.perform(post("/compras/checkout/procesar").session(session)
                        .param("metodoPago", "TARJETA_CREDITO"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        mockMvc.perform(get("/alquileres/mis-reservas").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/artista/reportes"));

        mockMvc.perform(post("/alquileres/reserva").session(session)
                        .param("idEquipo", String.valueOf(albumVinilo.getId_producto()))
                        .param("fechaInicio", LocalDate.now().plusDays(1).toString())
                        .param("fechaFin", LocalDate.now().plusDays(2).toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/alquileres"));
    }

    @Test
    @DisplayName("Panel Reportes Artista: Muestra ventas por álbum, tipo de producto y fechas exactas de compra")
    void testArtistaReportesVentasPorAlbumTipoYFechas() throws Exception {
        MockHttpSession session = sessionFor(artistaUser);

        MvcResult res = mockMvc.perform(get("/artista/reportes").session(session))
                .andExpect(status().isOk())
                .andReturn();
        String html = res.getResponse().getContentAsString();
        assertTrue(html.contains("Charly Artista Test"));
        assertTrue(html.contains("VIN-ART-01"));
        assertTrue(html.contains("CAS-ART-02"));
        assertTrue(html.contains("FAC-ART-001"));
        assertTrue(html.contains("FAC-ART-002"));
        assertTrue(html.contains("2026-11-10"));
        assertTrue(html.contains("2026-12-01"));
        assertTrue(html.contains("10/11/2026 15:30:00"));
        assertTrue(html.contains("01/12/2026 18:45:00"));
        assertTrue(html.contains("102.00"));

        // Filtro por rango de fechas (solo diciembre)
        MvcResult decRes = mockMvc.perform(get("/artista/reportes").session(session)
                        .param("fechaDesde", "2026-12-01")
                        .param("fechaHasta", "2026-12-31"))
                .andExpect(status().isOk())
                .andReturn();
        String decHtml = decRes.getResponse().getContentAsString();
        assertTrue(decHtml.contains("FAC-ART-002"));
        assertFalse(decHtml.contains("FAC-ART-001"));
        assertTrue(decHtml.contains("22.00"));

        // Cliente normal no puede acceder a /artista/reportes
        mockMvc.perform(get("/artista/reportes").session(sessionFor(clienteUser)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo?errorPermisos=true"));
    }
}
