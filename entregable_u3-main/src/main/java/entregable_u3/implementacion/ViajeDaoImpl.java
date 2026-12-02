package entregable_u3.implementacion;

import entregable_u3.interfaces.IViajeDao;
import entregable_u3.modelo.Conductor;
import entregable_u3.modelo.Tarifa;
import entregable_u3.modelo.Vehiculo;
import entregable_u3.modelo.Viaje;
import entregable_u3.utils.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class ViajeDaoImpl implements IViajeDao {

    // fecha y hora se guardan como texto: 2026-11-01 08:30
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // El viaje llama a la tarifa, al conductor y al vehiculo
    private static final String SELECT_BASE =
            " SELECT vi.*, vi.origen_programado AS origen, vi.destino_programado AS destino, " +
            " vi.precio_programado AS precio, " +
            " c.nombres AS c_nombres, c.apellidos AS c_apellidos, c.dni AS c_dni, " +
            " c.categoriaLicencia, ve.descripcion, ve.marca, ve.capacidad " +
            " FROM viaje vi, conductor c, vehiculo ve " +
            " WHERE vi.conductorId = c.idconductor " +
            " AND vi.vehiculoId = ve.idvehiculo ";

    private Viaje mapear(ResultSet rs) throws SQLException {
        Tarifa t = new Tarifa();
        t.setIdtarifa(rs.getInt("tarifaId"));
        t.setOrigen(rs.getString("origen"));
        t.setDestino(rs.getString("destino"));
        LocalDateTime salida = LocalDateTime.parse(rs.getString("fecha_salida"), FMT);
        LocalDateTime llegada = LocalDateTime.parse(rs.getString("fecha_llegada"), FMT);
        t.setHoraSalida(salida.toLocalTime());
        t.setDuracionMin((int) Duration.between(salida, llegada).toMinutes());
        t.setPrecio(rs.getDouble("precio"));

        Conductor c = new Conductor();
        c.setIdconductor(rs.getInt("conductorId"));
        c.setNombres(rs.getString("c_nombres"));
        c.setApellidos(rs.getString("c_apellidos"));
        c.setDni(rs.getString("c_dni"));
        c.setCategoriaLicencia(rs.getString("categoriaLicencia"));

        Vehiculo ve = new Vehiculo();
        ve.setIdvehiculo(rs.getInt("vehiculoId"));
        ve.setDescripcion(rs.getString("descripcion"));
        ve.setMarca(rs.getString("marca"));
        ve.setCapacidad(rs.getInt("capacidad"));

        Viaje v = new Viaje();
        v.setIdviaje(rs.getInt("idviaje"));
        v.setFechaSalida(salida);
        v.setFechaLlegada(llegada);
        // estado y fecha y hora reales (pueden ser null si el viaje aun no sale o no llega)
        v.setEstado(rs.getString("estado") == null ? "E" : rs.getString("estado"));
        String salidaReal = rs.getString("fecha_salida_real");
        String llegadaReal = rs.getString("fecha_llegada_real");
        v.setFechaSalidaReal(salidaReal == null ? null : LocalDateTime.parse(salidaReal, FMT));
        v.setFechaLlegadaReal(llegadaReal == null ? null : LocalDateTime.parse(llegadaReal, FMT));
        v.setTarifa(t);
        v.setConductor(c);
        v.setVehiculo(ve);
        return v;
    }

    private static final String PROPUESTA = """
            WITH propuesta AS (
                SELECT idtarifa, origen, destino, precio,
                       strftime('%Y-%m-%d %H:%M', ? || ' ' || hora_salida) AS salida,
                       strftime('%Y-%m-%d %H:%M', ? || ' ' || hora_salida, '+' || duracion_min || ' minutes') AS llegada
                FROM tarifa WHERE idtarifa = ?
            )
            """;

    @Override
    public boolean insert(Viaje v) {
        String sql = PROPUESTA + """
                INSERT INTO viaje(tarifaId, conductorId, vehiculoId, fecha_salida, fecha_llegada,
                                  origen_programado, destino_programado, precio_programado)
                SELECT idtarifa, ?, ?, salida, llegada, origen, destino, precio FROM propuesta
                """;
        return guardar(v, sql, false);
    }

    @Override
    public boolean update(Viaje v) {
        String sql = PROPUESTA + """
                , cambios AS (
                    SELECT p.*, v.tarifaId = p.idtarifa AND date(v.fecha_salida) = date(p.salida) AS mismo_itinerario
                    FROM viaje v CROSS JOIN propuesta p WHERE v.idviaje = ?
                )
                UPDATE viaje AS v
                SET tarifaId = c.idtarifa, conductorId = ?, vehiculoId = ?,
                    fecha_salida = CASE WHEN c.mismo_itinerario THEN v.fecha_salida ELSE c.salida END,
                    fecha_llegada = CASE WHEN c.mismo_itinerario THEN v.fecha_llegada ELSE c.llegada END,
                    origen_programado = CASE WHEN c.mismo_itinerario THEN v.origen_programado ELSE c.origen END,
                    destino_programado = CASE WHEN c.mismo_itinerario THEN v.destino_programado ELSE c.destino END,
                    precio_programado = CASE WHEN c.mismo_itinerario THEN v.precio_programado ELSE c.precio END
                FROM cambios c WHERE v.idviaje = ?
                """;
        return guardar(v, sql, true);
    }

    private boolean guardar(Viaje viaje, String sql, boolean editar) {
        try (Connection cn = ConexionDB.getConnection(); PreparedStatement st = cn.prepareStatement(sql)) {
            String fecha = viaje.getFechaSalida().toLocalDate().toString();
            st.setString(1, fecha);
            st.setString(2, fecha);
            st.setInt(3, viaje.getTarifa().getIdtarifa());
            int indice = 4;
            if (editar) {
                st.setInt(indice++, viaje.getIdviaje());
            }
            st.setInt(indice++, viaje.getConductor().getIdconductor());
            st.setInt(indice++, viaje.getVehiculo().getIdvehiculo());
            if (editar) {
                st.setInt(indice, viaje.getIdviaje());
            }
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            System.err.println("No se pudo guardar el viaje: " + e.getMessage());
            return false;
        }
    }

    @Override
    public Viaje searchById(int id) {
        Viaje v = null;
        String query = SELECT_BASE + " AND vi.idviaje = ? ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,id);
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    v = mapear(rs);
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al buscar viaje por Id:" + e.getMessage());
        }
        return v;
    }

    @Override
    public boolean delete(Viaje v) {
        String query = "DELETE FROM viaje WHERE idviaje=?";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,v.getIdviaje());
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            // falla si el viaje ya tiene pasajes vendidos
            System.out.println("Error al eliminar viaje:" + e.getMessage());
        }
        return false;
    }

    @Override
    public List<Viaje> listAll() {
        List<Viaje> lista = new ArrayList<>();
        String query = SELECT_BASE + " ORDER BY vi.fecha_salida ";
        try (
                Connection cn = ConexionDB.getConnection();
                PreparedStatement st = cn.prepareStatement(query);
                ResultSet rs = st.executeQuery();
        ) {
            while (rs.next()){
                lista.add(mapear(rs));
            }
        } catch (SQLException e) {
            System.out.println("Error al listar viaje:" + e.getMessage());
        }
        return lista;
    }

    @Override
    public boolean updateStatus(Viaje v) {
        String query = " UPDATE viaje SET estado=?, fecha_salida_real=?, fecha_llegada_real=? WHERE idviaje=? ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setString(1,v.getEstado());
            st.setString(2,v.getFechaSalidaReal() == null ? null : v.getFechaSalidaReal().format(FMT));
            st.setString(3,v.getFechaLlegadaReal() == null ? null : v.getFechaLlegadaReal().format(FMT));
            st.setInt(4,v.getIdviaje());
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            System.out.println("Error al actualizar el estado del viaje:" + e.getMessage());
        }
        return false;
    }

    // Los intervalos pueden tocarse. Al editar se excluye el propio viaje.
    @Override
    public boolean validateConductor(Viaje v) {
        return existeCruce("conductorId", v.getConductor().getIdconductor(), v);
    }

    @Override
    public boolean validateVehiculo(Viaje v) {
        return existeCruce("vehiculoId", v.getVehiculo().getIdvehiculo(), v);
    }

    private boolean existeCruce(String columna, int id, Viaje v) {
        boolean ocupado = false;
        String query = " SELECT count(*) FROM viaje WHERE " + columna + "=? " +
                " AND idviaje <> ? " +
                " AND ( ? < fecha_llegada AND ? > fecha_salida ) ";
        try (Connection cn = ConexionDB.getConnection();
             PreparedStatement st = cn.prepareStatement(query)) {
            st.setInt(1,id);
            st.setInt(2,v.getIdviaje());
            st.setString(3,v.getFechaSalida().format(FMT));
            st.setString(4,v.getFechaLlegada().format(FMT));
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()){
                    ocupado = rs.getInt(1) > 0;
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al validar el cruce de horario:" + e.getMessage());
        }
        return ocupado;
    }
}
