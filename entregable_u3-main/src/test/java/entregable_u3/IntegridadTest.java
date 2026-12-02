package entregable_u3;

import entregable_u3.implementacion.ConductorDaoImpl;
import entregable_u3.implementacion.PasajeDaoImpl;
import entregable_u3.implementacion.PasajeroDaoImpl;
import entregable_u3.implementacion.TarifaDaoImpl;
import entregable_u3.implementacion.UsuarioDaoImpl;
import entregable_u3.implementacion.VehiculoDaoImpl;
import entregable_u3.implementacion.ViajeDaoImpl;
import entregable_u3.modelo.Pasaje;
import entregable_u3.modelo.Pasajero;
import entregable_u3.modelo.Tarifa;
import entregable_u3.modelo.Usuario;
import entregable_u3.modelo.Viaje;
import entregable_u3.utils.ConexionDB;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class IntegridadTest {
    @TempDir Path temporal;

    private final UsuarioDaoImpl usuarios = new UsuarioDaoImpl();
    private final TarifaDaoImpl tarifas = new TarifaDaoImpl();
    private final ViajeDaoImpl viajes = new ViajeDaoImpl();
    private final VehiculoDaoImpl vehiculos = new VehiculoDaoImpl();
    private final PasajeroDaoImpl pasajeros = new PasajeroDaoImpl();
    private final PasajeDaoImpl pasajes = new PasajeDaoImpl();

    private static final String CLAVE = "Frase para la prueba 42";
    private final LocalDate fecha = LocalDate.now().plusDays(2);

    @BeforeEach
    void seleccionarBase() {
        System.setProperty("transporte.db", temporal.resolve("transporte.db").toString());
    }

    @AfterEach
    void restaurarConfiguracion() {
        System.clearProperty("transporte.db");
    }

    @Test
    void configuraAdministradorUnaVezYAlmacenaHash() throws Exception {
        assertTrue(usuarios.requiereConfiguracionInicial());
        assertFalse(usuarios.configurarAdministrador("corta"));
        assertTrue(usuarios.configurarAdministrador(CLAVE));
        assertFalse(usuarios.configurarAdministrador("Otra clave válida"));
        assertFalse(usuarios.requiereConfiguracionInicial());
        assertNull(usuarios.login("admin", "incorrecta"));
        assertEquals("admin", usuarios.login("admin", CLAVE).getUser());
        try (var cn = ConexionDB.getConnection(); var st = cn.createStatement();
             var rs = st.executeQuery("SELECT password FROM usuario WHERE user = 'admin'")) {
            assertTrue(rs.next());
            assertTrue(rs.getString(1).startsWith("pbkdf2-sha256$"));
        }
    }

    @Test
    void migraElRespaldoLegadoSinOcultarPasajesSinUsuario() throws Exception {
        try (var cn = DriverManager.getConnection("jdbc:sqlite:" + ConexionDB.rutaBaseDatos());
             var st = cn.createStatement()) {
            for (String sql : Files.readString(Path.of("Data/transporte-backup.sql")).split(";\\s*\\n")) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
            st.execute("INSERT INTO usuario VALUES (4, 'admin', 'admin123', 'ADMIN', 'Administrador', NULL, NULL)");
            st.execute("INSERT INTO usuario VALUES (5, 'operador', 'anterior-personal', 'CAJA', 'Operador', NULL, NULL)");
            st.execute("INSERT INTO pasajero (nombres, apellidos, dni, edad) VALUES ('Ana', 'Prueba', '90000001', 23)");
            st.execute("INSERT INTO viaje VALUES (1, 1, 1, 1, '2025-01-01 06:00', '2025-01-01 08:00')");
            st.execute("INSERT INTO pasaje VALUES (1, 'PAS-2025-00001', 1, 1, '2024-12-31 09:00', 25, NULL)");
        }

        assertTrue(usuarios.requiereConfiguracionInicial());
        assertNull(usuarios.login("admin", "admin123"));
        assertNotNull(usuarios.login("operador", "anterior-personal"));
        assertTrue(usuarios.configurarAdministrador(CLAVE));
        assertEquals(4, usuarios.login("admin", CLAVE).getIdusuario());
        assertEquals(1, pasajes.listAll().size());
        Pasaje legado = pasajes.searchById(1);
        assertEquals("90000001", legado.getComprador().getDni());
        assertEquals("Tarapoto", legado.getViaje().getTarifa().getOrigen());
        assertFalse(viajes.searchById(1).admiteVenta());
        assertFalse(pasajes.delete(legado));
        try (var primera = ConexionDB.getConnection(); var segunda = ConexionDB.getConnection();
             var st = segunda.createStatement(); var rs = st.executeQuery("PRAGMA user_version")) {
            assertNotSame(primera, segunda);
            assertEquals(1, rs.getInt(1));
        }
    }

    @Test
    void programaConHorarioDelTarifarioYDetectaCruces() {
        Tarifa tarifa = tarifa();
        Viaje original = programar(tarifa, 0, 0);
        assertEquals(fecha.atTime(tarifa.getHoraSalida()), original.getFechaSalida());
        assertEquals(original.getFechaSalida().plusMinutes(tarifa.getDuracionMin()), original.getFechaLlegada());
        assertFalse(viajes.insert(propuesta(tarifa, 0, 1)));
        assertFalse(viajes.insert(propuesta(tarifa, 1, 0)));
        assertTrue(viajes.insert(propuesta(tarifa, 1, 1)));

        Viaje pasado = propuesta(tarifa, 2, 2);
        pasado.setFechaSalida(LocalDate.now().minusDays(1).atStartOfDay());
        assertFalse(viajes.insert(pasado));

        Viaje noExiste = propuesta(tarifa, 2, 2);
        noExiste.setIdviaje(10000);
        assertFalse(viajes.update(noExiste));
        assertFalse(viajes.delete(noExiste));
    }

    @Test
    void conservaItinerarioPrecioYAforoDeLosPasajesEmitidos() throws Exception {
        Usuario operador = configurar();
        Tarifa tarifa = tarifa();
        Viaje viaje = programar(tarifa, 0, 0);
        String origen = viaje.getTarifa().getOrigen();
        double precio = viaje.getTarifa().getPrecio();
        Pasajero titular = pasajero(1, 30);
        Pasaje pase = pasaje(viaje, titular, titular, operador);
        assertTrue(pasajes.insert(pase));
        assertEquals(precio, pase.getCosto());

        tarifa.setOrigen("Otra ciudad");
        tarifa.setPrecio(precio + 10);
        assertTrue(tarifas.update(tarifa));
        assertEquals(origen, viajes.searchById(viaje.getIdviaje()).getTarifa().getOrigen());
        assertEquals(origen, pasajes.searchById(pase.getIdpasaje()).getViaje().getTarifa().getOrigen());
        assertEquals(precio, pasajes.searchById(pase.getIdpasaje()).getCosto());

        viaje.setConductor(new ConductorDaoImpl().listAll().get(1));
        assertTrue(viajes.update(viaje));
        assertEquals(precio, viajes.searchById(viaje.getIdviaje()).getTarifa().getPrecio());
        viaje.setFechaSalida(viaje.getFechaSalida().plusDays(1));
        assertFalse(viajes.update(viaje));
        assertFalse(viajes.delete(viaje));

        Pasaje otro = pasaje(viajes.searchById(viaje.getIdviaje()), pasajero(2, 25), titular, operador);
        assertFalse(pasajes.insert(otro));
        assertTrue(pasajes.insert(pasaje(otro.getViaje(), otro.getPasajero(), otro.getPasajero(), operador)));
        var vehiculo = vehiculos.searchById(viaje.getVehiculo().getIdvehiculo());
        vehiculo.setCapacidad(1);
        assertFalse(vehiculos.update(vehiculo));
    }

    @Test
    void compraAtomicaValidaMenoresDuplicadosEIntersecciones() throws Exception {
        Usuario operador = configurar();
        Tarifa tarifa = tarifa();
        Viaje viaje = programar(tarifa, 0, 0);
        Viaje simultaneo = programar(tarifa, 1, 1);
        Pasajero titular = pasajero(1, 30);
        Pasajero menor = pasajero(2, 12);
        assertFalse(pasajes.insert(pasaje(viaje, menor, menor, operador)));

        Pasaje primerIntento = pasaje(viaje, titular, titular, operador);
        Pasaje repetido = pasaje(viaje, titular, titular, operador);
        assertFalse(pasajes.insertAll(List.of(primerIntento, repetido)));
        assertEquals(0, primerIntento.getIdpasaje());
        assertNull(primerIntento.getCodigo());
        assertEquals(4, pasajes.availableSeats(viaje.getIdviaje()));

        Pasaje acompanante = pasaje(viaje, menor, titular, operador);
        acompanante.setFechaEmision(primerIntento.getFechaEmision());
        assertTrue(pasajes.insertAll(List.of(primerIntento, acompanante)));
        assertTrue(primerIntento.getCodigo().endsWith("-00001"));
        assertTrue(acompanante.getCodigo().endsWith("-00002"));
        assertEquals(2, pasajes.searchByDni(titular.getDni()).size());
        assertFalse(pasajes.insert(pasaje(simultaneo, titular, titular, operador)));
    }

    @Test
    void dosComprasSimultaneasNoSobrevendenLaUltimaPlaza() throws Exception {
        Usuario operador = configurar();
        var vehiculo = vehiculos.listAll().getFirst();
        vehiculo.setCapacidad(1);
        assertTrue(vehiculos.update(vehiculo));
        Viaje viaje = programar(tarifa(), 0, 0);
        Pasajero a = pasajero(1, 25);
        Pasajero b = pasajero(2, 25);
        CyclicBarrier barrera = new CyclicBarrier(2);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primera = ejecutor.submit(() -> {
                barrera.await(5, TimeUnit.SECONDS);
                return pasajes.insert(pasaje(viaje, a, a, operador));
            });
            var segunda = ejecutor.submit(() -> {
                barrera.await(5, TimeUnit.SECONDS);
                return pasajes.insert(pasaje(viaje, b, b, operador));
            });
            assertNotEquals(primera.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS));
        }
        assertEquals(1, pasajes.listAll().size());
        assertEquals(0, pasajes.availableSeats(viaje.getIdviaje()));
        assertTrue(pasajes.delete(pasajes.listAll().getFirst()));
        assertEquals(1, pasajes.availableSeats(viaje.getIdviaje()));
    }

    @Test
    void rechazaCompraDeUnaProgramacionQueYaCambio() throws Exception {
        Usuario operador = configurar();
        Viaje seleccionado = programar(tarifa(), 0, 0);
        Viaje reprogramado = viajes.searchById(seleccionado.getIdviaje());
        reprogramado.setFechaSalida(reprogramado.getFechaSalida().plusDays(1));
        assertTrue(viajes.update(reprogramado));

        Pasajero titular = pasajero(1, 25);
        assertFalse(pasajes.insert(pasaje(seleccionado, titular, titular, operador)));
        assertTrue(pasajes.listAll().isEmpty());
        Viaje vigente = viajes.searchById(seleccionado.getIdviaje());
        assertTrue(pasajes.insert(pasaje(vigente, titular, titular, operador)));
    }

    @Test
    void registraSalidaYLlegadaEnOrdenYCierraVenta() throws Exception {
        Usuario operador = configurar();
        Viaje viaje = programar(tarifa(), 0, 0);
        Pasajero titular = pasajero(1, 25);
        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        viaje.setEstado("D");
        viaje.setFechaLlegadaReal(ahora);
        assertFalse(viajes.updateStatus(viaje));
        viaje.setEstado("T");
        viaje.setFechaLlegadaReal(null);
        viaje.setFechaSalidaReal(ahora.plusHours(1));
        assertFalse(viajes.updateStatus(viaje));
        viaje.setFechaSalidaReal(ahora.minusMinutes(1));
        assertTrue(viajes.updateStatus(viaje));
        assertFalse(viajes.updateStatus(viaje));
        assertFalse(viajes.delete(viaje));
        assertFalse(pasajes.insert(pasaje(viaje, titular, titular, operador)));
        viaje.setEstado("D");
        viaje.setFechaLlegadaReal(ahora.minusMinutes(2));
        assertFalse(viajes.updateStatus(viaje));
        viaje.setFechaLlegadaReal(ahora);
        assertTrue(viajes.updateStatus(viaje));
        assertEquals(ahora, viajes.searchById(viaje.getIdviaje()).getFechaLlegadaReal());
    }

    private Usuario configurar() throws Exception {
        assertTrue(usuarios.configurarAdministrador(CLAVE));
        return usuarios.login("admin", CLAVE);
    }

    private Tarifa tarifa() {
        return tarifas.searchById(1);
    }

    private Viaje propuesta(Tarifa tarifa, int conductor, int vehiculo) {
        Viaje v = new Viaje();
        v.setTarifa(tarifa);
        v.setConductor(new ConductorDaoImpl().listAll().get(conductor));
        v.setVehiculo(vehiculos.listAll().get(vehiculo));
        v.setFechaSalida(fecha.atStartOfDay());
        return v;
    }

    private Viaje programar(Tarifa tarifa, int conductor, int vehiculo) {
        Viaje propuesta = propuesta(tarifa, conductor, vehiculo);
        assertTrue(viajes.insert(propuesta));
        return viajes.listAll().stream().filter(v -> v.getConductor().getIdconductor()
                == propuesta.getConductor().getIdconductor()).findFirst().orElseThrow();
    }

    private Pasajero pasajero(int numero, int edad) {
        String dni = String.format(Locale.ROOT, "%08d", 90000000 + numero);
        var p = new Pasajero("Nombre " + numero, "Prueba", dni, edad, "", 0, "", LocalDate.now().minusYears(edad));
        assertTrue(pasajeros.insert(p));
        return pasajeros.searchByDni(dni);
    }

    private Pasaje pasaje(Viaje viaje, Pasajero persona, Pasajero comprador, Usuario operador) {
        Pasaje pasaje = new Pasaje();
        pasaje.setFechaEmision(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES));
        pasaje.setCosto(0.01);
        pasaje.setViaje(viaje);
        pasaje.setPasajero(persona);
        pasaje.setComprador(comprador);
        pasaje.setUsuario(operador);
        return pasaje;
    }
}
