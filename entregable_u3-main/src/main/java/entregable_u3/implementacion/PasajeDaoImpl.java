package entregable_u3.implementacion;

import entregable_u3.interfaces.IPasajeDao;
import entregable_u3.modelo.Pasaje;
import entregable_u3.modelo.Pasajero;
import entregable_u3.modelo.Tarifa;
import entregable_u3.modelo.Usuario;
import entregable_u3.modelo.Viaje;
import entregable_u3.utils.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PasajeDaoImpl implements IPasajeDao {

    // fecha y hora se guardan como texto: 2026-11-01 08:30
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String SELECT_BASE = """
            SELECT p.*, pa.nombres AS pa_nombres, pa.apellidos AS pa_apellidos, pa.dni AS pa_dni,
                   co.nombres AS co_nombres, co.apellidos AS co_apellidos, co.dni AS co_dni,
                   vi.fecha_salida, vi.fecha_llegada, vi.tarifaId, vi.estado,
                   vi.origen_programado AS origen, vi.destino_programado AS destino,
                   vi.precio_programado AS precio, u.user
            FROM pasaje p
            JOIN pasajero pa ON pa.idpasajero = p.pasajeroId
            JOIN viaje vi ON vi.idviaje = p.viajeId
            LEFT JOIN pasajero co ON co.idpasajero = p.compradorId
            LEFT JOIN usuario u ON u.idusuario = p.usuarioId
            WHERE 1 = 1
            """;

    private Pasaje mapear(ResultSet rs) throws SQLException {
        Pasajero pa = new Pasajero();
        pa.setIdpasajero(rs.getInt("pasajeroId"));
        pa.setNombres(rs.getString("pa_nombres"));
        pa.setApellidos(rs.getString("pa_apellidos"));
        pa.setDni(rs.getString("pa_dni"));

        // comprador: quien pago los pasajes
        Pasajero co = pa;
        int idcomprador = rs.getInt("compradorId");
        if (rs.getString("co_nombres") != null && idcomprador != pa.getIdpasajero()) {
            co = new Pasajero();
            co.setIdpasajero(idcomprador);
            co.setNombres(rs.getString("co_nombres"));
            co.setApellidos(rs.getString("co_apellidos"));
            co.setDni(rs.getString("co_dni"));
        }

        Tarifa t = new Tarifa();
        t.setIdtarifa(rs.getInt("tarifaId"));
        t.setOrigen(rs.getString("origen"));
        t.setDestino(rs.getString("destino"));
        LocalDateTime salida = LocalDateTime.parse(rs.getString("fecha_salida"), FMT);
        LocalDateTime llegada = LocalDateTime.parse(rs.getString("fecha_llegada"), FMT);
        t.setHoraSalida(salida.toLocalTime());
        t.setDuracionMin((int) Duration.between(salida, llegada).toMinutes());
        t.setPrecio(rs.getDouble("precio"));

        Viaje vi = new Viaje();
        vi.setIdviaje(rs.getInt("viajeId"));
        vi.setFechaSalida(salida);
        vi.setFechaLlegada(llegada);
        vi.setEstado(rs.getString("estado"));
        vi.setTarifa(t);

        Usuario u = new Usuario();
        u.setIdusuario(rs.getInt("usuarioId"));
        u.setUser(rs.getString("user"));

        Pasaje p = new Pasaje();
        p.setIdpasaje(rs.getInt("idpasaje"));
        p.setCodigo(rs.getString("codigo"));
        p.setFechaEmision(LocalDateTime.parse(rs.getString("fecha_emision"), FMT));
        p.setCosto(rs.getDouble("costo"));
        p.setPasajero(pa);
        p.setComprador(co);
        p.setViaje(vi);
        p.setUsuario(u);
        return p;
    }

    private int siguienteId(Connection cn) throws SQLException {
        String sql = """
                SELECT MAX(COALESCE((SELECT seq FROM sqlite_sequence WHERE name = 'pasaje'), 0),
                           COALESCE((SELECT MAX(idpasaje) FROM pasaje), 0)) + 1
                """;
        try (var st = cn.createStatement(); var rs = st.executeQuery(sql)) {
            return Math.toIntExact(rs.getLong(1));
        }
    }

    @Override
    public boolean insert(Pasaje p) {
        return insertAll(List.of(p));
    }

    @Override
    public boolean update(Pasaje p) {
        String sql = """
                UPDATE pasaje SET pasajeroId = ?, viajeId = ?,
                    costo = CASE WHEN viajeId = ? THEN costo
                                 ELSE (SELECT precio_programado FROM viaje WHERE idviaje = ?) END
                WHERE idpasaje = ?
                """;
        try (var cn = ConexionDB.getConnection(); var st = cn.prepareStatement(sql)) {
            int viaje = p.getViaje().getIdviaje();
            st.setInt(1, p.getPasajero().getIdpasajero());
            st.setInt(2, viaje);
            st.setInt(3, viaje);
            st.setInt(4, viaje);
            st.setInt(5, p.getIdpasaje());
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            System.err.println("No se pudo actualizar el pasaje: " + e.getMessage());
            return false;
        }
    }

    @Override
    public Pasaje searchById(int id) {
        Pasaje p = null;
        String query = SELECT_BASE + " AND p.idpasaje = ? ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,id);
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    p = mapear(rs);
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al buscar pasaje por Id:" + e.getMessage());
        }
        return p;
    }

    @Override
    public boolean delete(Pasaje p) {
        String query = "DELETE FROM pasaje WHERE idpasaje=?";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,p.getIdpasaje());
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            System.out.println("Error al eliminar pasaje:" + e.getMessage());
        }
        return false;
    }

    @Override
    public List<Pasaje> listAll() {
        List<Pasaje> lista = new ArrayList<>();
        String query = SELECT_BASE + " ORDER BY p.idpasaje DESC ";
        try (
                Connection cn = ConexionDB.getConnection();
                PreparedStatement st = cn.prepareStatement(query);
                ResultSet rs = st.executeQuery();
        ) {
            while (rs.next()){
                lista.add(mapear(rs));
            }
        } catch (SQLException e) {
            System.out.println("Error al listar pasaje:" + e.getMessage());
        }
        return lista;
    }

    @Override
    public List<Pasaje> searchByDni(String dni) {
        List<Pasaje> lista = new ArrayList<>();
        String query = SELECT_BASE + " AND (pa.dni LIKE ? OR co.dni LIKE ?) ORDER BY p.idpasaje DESC ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setString(1,dni + "%");
            st.setString(2,dni + "%");
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()){
                    lista.add(mapear(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al buscar pasaje por dni:" + e.getMessage());
        }
        return lista;
    }

    @Override
    public boolean validatedCapacity(Pasaje p) {
        boolean lleno = false;
        // pasajes ya vendidos del viaje (sin contar el que se esta editando) vs capacidad del vehiculo
        String query = " SELECT (SELECT COUNT(*) FROM pasaje WHERE viajeId = ? AND idpasaje <> ?) AS vendidos, " +
                " ve.capacidad FROM viaje vi, vehiculo ve " +
                " WHERE vi.vehiculoId = ve.idvehiculo AND vi.idviaje = ? ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,p.getViaje().getIdviaje());
            st.setInt(2,p.getIdpasaje());
            st.setInt(3,p.getViaje().getIdviaje());
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    lleno = rs.getInt("vendidos") >= rs.getInt("capacidad");
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al validar la capacidad del viaje:" + e.getMessage());
        }
        return lleno;
    }

    @Override
    public boolean insertAll(List<Pasaje> lista) {
        if (lista.isEmpty() || lista.size() > Pasaje.MAXIMO_POR_COMPRA) {
            return false;
        }
        Pasaje primero = lista.getFirst();
        int viaje = primero.getViaje().getIdviaje();
        int comprador = idComprador(primero);
        int usuario = primero.getUsuario().getIdusuario();
        LocalDateTime emision = primero.getFechaEmision();
        if (lista.stream().anyMatch(p -> p.getIdpasaje() != 0 || p.getViaje().getIdviaje() != viaje
                || idComprador(p) != comprador || p.getUsuario().getIdusuario() != usuario
                || !emision.equals(p.getFechaEmision()))
                || lista.stream().noneMatch(p -> p.getPasajero().getIdpasajero() == comprador)) {
            return false;
        }

        String sql = """
                INSERT INTO pasaje(idpasaje, codigo, pasajeroId, viajeId, fecha_emision, costo, usuarioId, compradorId)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        int inicio;
        double precio;
        var codigos = new ArrayList<String>();
        try (Connection cn = ConexionDB.getWriteConnection()) {
            cn.setAutoCommit(false);
            try (PreparedStatement st = cn.prepareStatement(sql)) {
                if (!esCompradorAdulto(cn, comprador)) {
                    throw new SQLException("El comprador debe estar registrado y tener al menos 18 años");
                }
                precio = precioDelViaje(cn, primero.getViaje());
                inicio = siguienteId(cn);
                int id = inicio;
                for (Pasaje p : lista) {
                    String codigo = String.format(Locale.ROOT, "PAS-%d-%05d", emision.getYear(), id);
                    st.setInt(1, id++);
                    st.setString(2, codigo);
                    st.setInt(3, p.getPasajero().getIdpasajero());
                    st.setInt(4, viaje);
                    st.setString(5, emision.format(FMT));
                    st.setDouble(6, precio);
                    st.setInt(7, usuario);
                    st.setInt(8, comprador);
                    st.executeUpdate();
                    codigos.add(codigo);
                }
                cn.setAutoCommit(true);
            } catch (SQLException | RuntimeException e) {
                if (!cn.getAutoCommit()) {
                    cn.rollback();
                }
                throw e;
            }
        } catch (SQLException e) {
            System.err.println("No se pudo registrar la compra: " + e.getMessage());
            return false;
        }

        for (int i = 0; i < lista.size(); i++) {
            Pasaje p = lista.get(i);
            p.setIdpasaje(inicio + i);
            p.setCodigo(codigos.get(i));
            p.setCosto(precio);
            if (p.getComprador() == null) {
                p.setComprador(p.getPasajero());
            }
        }
        return true;
    }

    private int idComprador(Pasaje p) {
        return (p.getComprador() == null ? p.getPasajero() : p.getComprador()).getIdpasajero();
    }

    private boolean esCompradorAdulto(Connection cn, int id) throws SQLException {
        try (var st = cn.prepareStatement("SELECT edad, fechaNacimiento FROM pasajero WHERE idpasajero = ?")) {
            st.setInt(1, id);
            try (var rs = st.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                Pasajero comprador = new Pasajero();
                comprador.setEdad(rs.getInt("edad"));
                String fecha = rs.getString("fechaNacimiento");
                if (fecha != null && !fecha.isBlank()) {
                    comprador.setFechaNacimiento(LocalDate.parse(fecha));
                }
                return comprador.esMayorDeEdad();
            }
        }
    }

    private double precioDelViaje(Connection cn, Viaje seleccionado) throws SQLException {
        String sql = """
                SELECT origen_programado, destino_programado, fecha_salida, fecha_llegada, precio_programado
                FROM viaje WHERE idviaje = ?
                """;
        try (var st = cn.prepareStatement(sql)) {
            st.setInt(1, seleccionado.getIdviaje());
            try (var rs = st.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("El viaje ya no está disponible");
                }
                double precio = rs.getDouble("precio_programado");
                if (!Double.isFinite(precio) || precio <= 0) {
                    throw new SQLException("El viaje no tiene un precio válido");
                }
                Tarifa tarifa = seleccionado.getTarifa();
                // Una referencia por ID sigue siendo válida. La interfaz envía el itinerario que vio el operador.
                if (tarifa != null && tarifa.getOrigen() != null && tarifa.getDestino() != null
                        && seleccionado.getFechaSalida() != null && seleccionado.getFechaLlegada() != null
                        && (!tarifa.getOrigen().equals(rs.getString("origen_programado"))
                            || !tarifa.getDestino().equals(rs.getString("destino_programado"))
                            || !seleccionado.getFechaSalida().format(FMT).equals(rs.getString("fecha_salida"))
                            || !seleccionado.getFechaLlegada().format(FMT).equals(rs.getString("fecha_llegada"))
                            || Double.compare(tarifa.getPrecio(), precio) != 0)) {
                    throw new SQLException("El itinerario o el precio cambió desde que se seleccionó el viaje");
                }
                return precio;
            }
        }
    }

    @Override
    public boolean validatedCapacity(List<Pasaje> lista) {
        // cuantos pasajes de la compra son para cada viaje
        Map<Integer,Integer> porViaje = new HashMap<>();
        for (Pasaje p : lista) {
            porViaje.merge(p.getViaje().getIdviaje(), 1, Integer::sum);
        }
        for (Map.Entry<Integer,Integer> e : porViaje.entrySet()) {
            if (availableSeats(e.getKey()) < e.getValue()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int availableSeats(int idviaje) {
        int libres = 0;
        // capacidad del vehiculo del viaje menos los pasajes ya vendidos
        String query = " SELECT ve.capacidad - (SELECT COUNT(*) FROM pasaje WHERE viajeId = ?) AS libres " +
                " FROM viaje vi, vehiculo ve " +
                " WHERE vi.vehiculoId = ve.idvehiculo AND vi.idviaje = ? " +
                " AND vi.estado = 'E' AND vi.fecha_salida > strftime('%Y-%m-%d %H:%M', 'now', 'localtime') ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,idviaje);
            st.setInt(2,idviaje);
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    libres = rs.getInt("libres");
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al calcular los asientos libres:" + e.getMessage());
        }
        return Math.max(libres, 0);
    }

    // ---------------------------------------------------------------
    // Cruce de horarios: una persona no puede estar en dos viajes a la vez
    // ---------------------------------------------------------------
    // Se compara fecha Y hora de salida y llegada. El viaje <> ? permite comprar mas pasajes
    // para el mismo viaje: ese caso lo revisa validateAsiento.
    @Override
    public boolean validateHorario(Pasaje p) {
        return searchCruce(p) != null;
    }

    @Override
    public boolean validateAsiento(Pasaje p) {
        boolean tiene = false;
        String query = " SELECT count(*) FROM pasaje WHERE pasajeroId = ? AND viajeId = ? AND idpasaje <> ? ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,p.getPasajero().getIdpasajero());
            st.setInt(2,p.getViaje().getIdviaje());
            st.setInt(3,p.getIdpasaje());
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    tiene = rs.getInt(1) > 0;
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al validar el asiento del pasajero:" + e.getMessage());
        }
        return tiene;
    }

    @Override
    public Viaje searchCruce(Pasaje p) {
        Viaje cruce = null;
        String query = " SELECT vi.idviaje, vi.fecha_salida, vi.fecha_llegada, " +
                " vi.origen_programado AS origen, vi.destino_programado AS destino " +
                " FROM pasaje pj, viaje vi " +
                " WHERE pj.pasajeroId = ? " +
                " AND pj.viajeId = vi.idviaje " +
                " AND vi.idviaje <> ? AND pj.idpasaje <> ? " +
                " AND ( ? < vi.fecha_llegada AND ? > vi.fecha_salida ) " +
                " ORDER BY vi.fecha_salida LIMIT 1 ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,p.getPasajero().getIdpasajero());
            st.setInt(2,p.getViaje().getIdviaje());
            st.setInt(3,p.getIdpasaje());
            st.setString(4,p.getViaje().getFechaSalida().format(FMT));
            st.setString(5,p.getViaje().getFechaLlegada().format(FMT));
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    Tarifa t = new Tarifa();
                    t.setOrigen(rs.getString("origen"));
                    t.setDestino(rs.getString("destino"));

                    cruce = new Viaje();
                    cruce.setIdviaje(rs.getInt("idviaje"));
                    cruce.setFechaSalida(LocalDateTime.parse(rs.getString("fecha_salida"), FMT));
                    cruce.setFechaLlegada(LocalDateTime.parse(rs.getString("fecha_llegada"), FMT));
                    cruce.setTarifa(t);
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al validar el horario del pasajero:" + e.getMessage());
        }
        return cruce;
    }
}
