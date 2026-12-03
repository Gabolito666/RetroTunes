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
        "spring.datasource.url=jdbc:h2:mem:testdb_discografica;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class DiscograficaFlowTests {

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
    private Usuario discograficaUser;
    private Usuario clienteUser;
    private ArtistaEmpresa discograficaEntity;
    private ArtistaEmpresa artistaEntity;
    private ProductoMusica prodVinilo;
    private ProductoMusica prodCd;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac).build();

        Rol rolDisc = rolRepository.findByNombre_rol(Rol.ROLE_DISCOGRAFICA).orElseThrow();
        Rol rolCli = rolRepository.findByNombre_rol(Rol.ROLE_CLIENTE).orElseThrow();

        discograficaUser = usuarioRepository.save(new Usuario(
                "Representante Warner Test",
                "warner.test@retrotunes.com",
                passwordEncoder.encode("Secret123!"),
                "+57 601 700 0999",
                true,
                rolDisc,
                "Warner Records Test",
                "901.999.001-1",
                null
        ));

        discograficaEntity = artistaEmpresaRepository.save(new ArtistaEmpresa(
                "Warner Records Test",
                "DISCOGRAFICA",
                "Sello de prueba",
                null,
                discograficaUser
        ));

        artistaEntity = artistaEmpresaRepository.save(new ArtistaEmpresa(
                "Linkin Park Test",
                "ARTISTA",
                "Banda de prueba",
                null,
                null
        ));

        clienteUser = usuarioRepository.save(new Usuario(
                "Cliente Test",
                "cliente.test@retrotunes.com",
                passwordEncoder.encode("Secret123!"),
                "+57 300 111 2222",
                true,
                rolCli
        ));

        prodVinilo = new ProductoMusica("VIN-TEST-W1", "Linkin Park Test - Hybrid Theory (Vinilo)", "VINILO",
                new BigDecimal("35.00"), new BigDecimal("4.00"), 12, null);
        prodVinilo.setArtista(artistaEntity);
        prodVinilo.setDiscografica(discograficaEntity);
        prodVinilo = productoMusicaRepository.save(prodVinilo);

        prodCd = new ProductoMusica("CD-TEST-W2", "Linkin Park Test - Meteora (CD)", "CD",
                new BigDecimal("18.00"), new BigDecimal("2.00"), 8, null);
        prodCd.setArtista(artistaEntity);
        prodCd.setDiscografica(discograficaEntity);
        prodCd = productoMusicaRepository.save(prodCd);

        Venta venta = new Venta("FAC-DISC-TEST-001", LocalDateTime.now(), new BigDecimal("88.00"), "TARJETA_CREDITO", clienteUser);
        venta.agregarDetalle(new DetalleVenta(venta, prodVinilo, 2, new BigDecimal("35.00"), new BigDecimal("70.00")));
        venta.agregarDetalle(new DetalleVenta(venta, prodCd, 1, new BigDecimal("18.00"), new BigDecimal("18.00")));
        ventaRepository.save(venta);
    }

    private MockHttpSession sessionFor(Usuario u) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("usuarioLogueado", u);
        session.setAttribute("usuario", u);
        return session;
    }

    @Test
    @DisplayName("UI Discográfica: Oculta menús de Mis Compras, Mis Alquileres, Carrito y botones de compra/reserva")
    void testUiHidesPurchaseAndRentalMenusAndButtonsForDiscografica() throws Exception {
        MockHttpSession session = sessionFor(discograficaUser);

        mockMvc.perform(get("/catalogo").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Mis Compras"))))
                .andExpect(content().string(not(containsString("Mis Alquileres"))))
                .andExpect(content().string(not(containsString("id=\"cartNavButton\""))))
                .andExpect(content().string(not(containsString("btn-add-cart-ajax"))))
                .andExpect(content().string(containsString("/discografica/reportes")));

        mockMvc.perform(get("/catalogo/detalle/" + prodVinilo.getId_producto()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/compras/carrito/agregar"))))
                .andExpect(content().string(not(containsString("Alquilar (Reserva por días)"))))
                .andExpect(content().string(containsString("MODO DISCOGRÁFICA")));

        mockMvc.perform(get("/alquileres").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Reservar este Equipo"))))
                .andExpect(content().string(not(containsString("Confirmar Reserva"))))
                .andExpect(content().string(containsString("Reservas y Alquileres Deshabilitados")));
    }

    @Test
    @DisplayName("Backend Discográfica: Bloquea acceso directo a carrito, checkout, mis-compras, mis-reservas y reservas POST")
    void testBackendBlocksCartCheckoutAndRentalsForDiscografica() throws Exception {
        MockHttpSession session = sessionFor(discograficaUser);

        mockMvc.perform(get("/compras/carrito").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        mockMvc.perform(get("/compras/mis-compras").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        mockMvc.perform(get("/compras/historial").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        mockMvc.perform(get("/compras/checkout").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        mockMvc.perform(post("/compras/carrito/agregar").session(session)
                        .param("idProducto", String.valueOf(prodVinilo.getId_producto()))
                        .param("cantidad", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        MvcResult ajaxRes = mockMvc.perform(post("/compras/carrito/agregar-ajax").session(session)
                        .param("idProducto", String.valueOf(prodVinilo.getId_producto()))
                        .param("cantidad", "1"))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(ajaxRes.getResponse().getContentAsString().contains("\"success\":false"));

        mockMvc.perform(post("/compras/checkout/procesar").session(session)
                        .param("metodoPago", "TARJETA_CREDITO"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        mockMvc.perform(get("/alquileres/mis-reservas").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/discografica/reportes"));

        mockMvc.perform(post("/alquileres/reserva").session(session)
                        .param("idEquipo", String.valueOf(prodVinilo.getId_producto()))
                        .param("fechaInicio", LocalDate.now().plusDays(1).toString())
                        .param("fechaFin", LocalDate.now().plusDays(2).toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/alquileres"));
    }

    @Test
    @DisplayName("Panel Reportes Discográfica: Muestra artistas, inventario filtrable por formato y ventas por formato/álbum")
    void testDiscograficaReportesPanelAndFormatFilter() throws Exception {
        MockHttpSession session = sessionFor(discograficaUser);

        mockMvc.perform(get("/discografica/reportes").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Warner Records Test")))
                .andExpect(content().string(containsString("Linkin Park Test")))
                .andExpect(content().string(containsString("VIN-TEST-W1")))
                .andExpect(content().string(containsString("CD-TEST-W2")))
                .andExpect(content().string(containsString("FAC-DISC-TEST-001")))
                .andExpect(content().string(containsString("88.00")));

        // Filtro por formato VINILO debe incluir VIN-TEST-W1 y excluir CD-TEST-W2 de las tablas filtradas
        MvcResult viniloRes = mockMvc.perform(get("/discografica/reportes").session(session)
                        .param("formato", "VINILO"))
                .andExpect(status().isOk())
                .andReturn();
        String viniloHtml = viniloRes.getResponse().getContentAsString();
        assertTrue(viniloHtml.contains("VIN-TEST-W1"));
        assertFalse(viniloHtml.contains("CD-TEST-W2"));
        assertTrue(viniloHtml.contains("70.00"));

        // Cliente normal NO debe poder entrar a /discografica/reportes y sí debe ver carrito
        MockHttpSession cliSession = sessionFor(clienteUser);
        mockMvc.perform(get("/discografica/reportes").session(cliSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo?errorPermisos=true"));

        mockMvc.perform(get("/catalogo").session(cliSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"cartNavButton\"")))
                .andExpect(content().string(containsString("Mis Compras")))
                .andExpect(content().string(containsString("Mis Alquileres")));
    }
}
