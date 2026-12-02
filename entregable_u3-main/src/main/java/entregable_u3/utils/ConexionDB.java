package entregable_u3.utils;

import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ConexionDB {
    private static final int VERSION_ESQUEMA = 1;
    private static Path inicializada;

    private ConexionDB() {}

    public static Path rutaBaseDatos() {
        String configurada = System.getProperty("transporte.db");
        if (configurada == null || configurada.isBlank()) {
            configurada = System.getenv("TRANSPORTE_DB");
        }
        if (configurada != null && !configurada.isBlank()) {
            return Path.of(configurada).toAbsolutePath().normalize();
        }
        Path personal = Path.of(System.getProperty("user.home"), "SistemaTransporte", "transporte.db");
        Path anterior = Path.of("C:/DB/transporte.db").toAbsolutePath();
        return Files.isRegularFile(anterior) ? anterior : personal;
    }

    public static Connection getConnection() throws SQLException {
        Path ruta = rutaBaseDatos();
        inicializar(ruta);
        return abrir(ruta, SQLiteConfig.TransactionMode.DEFERRED);
    }

    public static Connection getWriteConnection() throws SQLException {
        Path ruta = rutaBaseDatos();
        inicializar(ruta);
        return abrir(ruta, SQLiteConfig.TransactionMode.IMMEDIATE);
    }

    private static Connection abrir(Path ruta, SQLiteConfig.TransactionMode modo) throws SQLException {
        SQLiteConfig configuracion = new SQLiteConfig();
        configuracion.enforceForeignKeys(true);
        configuracion.setBusyTimeout(5000);
        configuracion.setTransactionMode(modo);
        return DriverManager.getConnection("jdbc:sqlite:" + ruta, configuracion.toProperties());
    }

    private static synchronized void inicializar(Path ruta) throws SQLException {
        if (ruta.equals(inicializada) && Files.isRegularFile(ruta)) {
            return;
        }
        try {
            Files.createDirectories(ruta.getParent());
        } catch (IOException e) {
            throw new SQLException("No se pudo crear el directorio de la base de datos", e);
        }
        try (Connection cn = abrir(ruta, SQLiteConfig.TransactionMode.IMMEDIATE)) {
            cn.setAutoCommit(false);
            try {
                int version;
                try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("PRAGMA user_version")) {
                    version = rs.getInt(1);
                }
                if (version > VERSION_ESQUEMA) {
                    throw new SQLException("La base de datos requiere una versión más reciente de GestionTransporte");
                }
                if (version < VERSION_ESQUEMA) {
                    initDatabase(cn);
                    try (Statement st = cn.createStatement()) {
                        st.execute("PRAGMA user_version = " + VERSION_ESQUEMA);
                    }
                }
                cn.setAutoCommit(true);
            } catch (SQLException | RuntimeException e) {
                if (!cn.getAutoCommit()) {
                    cn.rollback();
                }
                throw e;
            }
        }
        inicializada = ruta;
    }

    private static void initDatabase(Connection cn) throws SQLException {
        boolean instalarCatalogos;
        try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("""
                SELECT NOT EXISTS (
                    SELECT 1 FROM sqlite_schema WHERE type = 'table'
                    AND name IN ('tarifa', 'vehiculo', 'conductor', 'viaje', 'pasaje', 'pasajero', 'usuario')
                )
                """)) {
            instalarCatalogos = rs.getBoolean(1);
        }
        // Usamos CREATE TABLE IF NOT EXISTS para que no de error si ya existen
        String sqlConductor = "CREATE TABLE IF NOT EXISTS conductor (" +
                "idconductor INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "nombres TEXT NOT NULL, apellidos TEXT NOT NULL, dni TEXT NOT NULL UNIQUE, " +
                "edad INTEGER, telefono TEXT, categoriaLicencia TEXT NOT NULL);";

        String sqlPasajero = "CREATE TABLE IF NOT EXISTS pasajero (" +
                "idpasajero INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "nombres TEXT NOT NULL, apellidos TEXT NOT NULL, dni TEXT NOT NULL UNIQUE, " +
                "edad INTEGER, telefono TEXT, direccion TEXT, fechaNacimiento DATE);";

        String sqlVehiculo = "CREATE TABLE IF NOT EXISTS vehiculo (" +
                "idvehiculo INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "descripcion TEXT NOT NULL, marca TEXT NOT NULL, " +
                "capacidad INTEGER NOT NULL CHECK(capacidad > 0));";

        String sqlUsuario = "CREATE TABLE IF NOT EXISTS usuario (" +
                "idusuario INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "user TEXT UNIQUE, password TEXT, tipoUser TEXT, nombre TEXT, apellidos TEXT, dni TEXT);";

        // tarifario: destinos, horarios y precios establecidos
        String sqlTarifa = "CREATE TABLE IF NOT EXISTS tarifa (" +
                "idtarifa INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "origen TEXT NOT NULL, destino TEXT NOT NULL, " +
                "hora_salida TEXT NOT NULL, duracion_min INTEGER NOT NULL, precio REAL NOT NULL, " +
                "UNIQUE(origen, destino, hora_salida));";

        // fecha_salida y fecha_llegada guardan fecha y hora programadas: yyyy-MM-dd HH:mm
        // fecha_salida_real y fecha_llegada_real guardan la fecha y hora reales (null hasta registrarlas)
        // estado: E = En espera, T = En transito, D = En destino
        String sqlViaje = "CREATE TABLE IF NOT EXISTS viaje (" +
                "idviaje INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "tarifaId INTEGER NOT NULL, conductorId INTEGER NOT NULL, vehiculoId INTEGER NOT NULL, " +
                "fecha_salida DATETIME NOT NULL, fecha_llegada DATETIME NOT NULL, " +
                "fecha_salida_real DATETIME, fecha_llegada_real DATETIME, " +
                "estado TEXT NOT NULL DEFAULT 'E', " +
                "FOREIGN KEY(tarifaId) REFERENCES tarifa(idtarifa), " +
                "FOREIGN KEY(conductorId) REFERENCES conductor(idconductor), " +
                "FOREIGN KEY(vehiculoId) REFERENCES vehiculo(idvehiculo));";

        String sqlPasaje = "CREATE TABLE IF NOT EXISTS pasaje (" +
                "idpasaje INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "codigo TEXT NOT NULL UNIQUE, " +
                "pasajeroId INTEGER NOT NULL, viajeId INTEGER NOT NULL, " +
                "fecha_emision DATETIME NOT NULL, costo REAL NOT NULL, usuarioId INTEGER, " +
                "compradorId INTEGER, " +
                "FOREIGN KEY(pasajeroId) REFERENCES pasajero(idpasajero), " +
                "FOREIGN KEY(viajeId) REFERENCES viaje(idviaje), " +
                "FOREIGN KEY(usuarioId) REFERENCES usuario(idusuario), " +
                "FOREIGN KEY(compradorId) REFERENCES pasajero(idpasajero));";

        try (Statement st = cn.createStatement()) {
            st.execute("PRAGMA secure_delete = ON");
            st.execute(sqlConductor);
            st.execute(sqlPasajero);
            st.execute(sqlVehiculo);
            st.execute(sqlUsuario);
            st.execute(sqlTarifa);
            st.execute(sqlViaje);
            st.execute(sqlPasaje);
        }

        agregarColumna(cn, "pasaje", "compradorId", "INTEGER REFERENCES pasajero(idpasajero)");
        agregarColumna(cn, "viaje", "estado", "TEXT NOT NULL DEFAULT 'E'");
        agregarColumna(cn, "viaje", "fecha_salida_real", "DATETIME");
        agregarColumna(cn, "viaje", "fecha_llegada_real", "DATETIME");
        agregarColumna(cn, "viaje", "origen_programado", "TEXT");
        agregarColumna(cn, "viaje", "destino_programado", "TEXT");
        agregarColumna(cn, "viaje", "precio_programado", "REAL");
        try (Statement st = cn.createStatement()) {
            st.execute("""
                    UPDATE viaje
                    SET origen_programado = (SELECT origen FROM tarifa WHERE idtarifa = viaje.tarifaId),
                        destino_programado = (SELECT destino FROM tarifa WHERE idtarifa = viaje.tarifaId),
                        precio_programado = (SELECT precio FROM tarifa WHERE idtarifa = viaje.tarifaId)
                    """);
        }

        migrarClaves(cn);
        if (instalarCatalogos) {
            insertTarifario(cn);
            insertVehiculos(cn);
            insertConductores(cn);
        }
        instalarReglas(cn);
    }

    private static void migrarClaves(Connection cn) throws SQLException {
        Map<Integer, String> cambios = new LinkedHashMap<>();
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("SELECT idusuario, user, password FROM usuario WHERE password IS NOT NULL")) {
            while (rs.next()) {
                String clave = rs.getString("password");
                if ("admin".equals(rs.getString("user")) && "admin123".equals(clave)) {
                    cambios.put(rs.getInt("idusuario"), null);
                } else if (!Claves.esHash(clave)) {
                    cambios.put(rs.getInt("idusuario"), Claves.generarHash(clave));
                }
            }
        }
        try (PreparedStatement st = cn.prepareStatement("UPDATE usuario SET password = ? WHERE idusuario = ?")) {
            for (var cambio : cambios.entrySet()) {
                st.setString(1, cambio.getValue());
                st.setInt(2, cambio.getKey());
                st.executeUpdate();
            }
        }
    }

    private static void instalarReglas(Connection cn) throws SQLException {
        try (var recurso = ConexionDB.class.getResourceAsStream("reglas.sql");
             Statement st = cn.createStatement()) {
            if (recurso == null) {
                throw new SQLException("No se encontró el archivo de reglas de integridad");
            }
            String sql = new String(recurso.readAllBytes(), StandardCharsets.UTF_8);
            for (String sentencia : sql.split("(?m)^-- siguiente\\s*$")) {
                if (!sentencia.isBlank()) {
                    st.execute(sentencia.strip());
                }
            }
        } catch (IOException e) {
            throw new SQLException("No se pudieron cargar las reglas de integridad", e);
        }
    }

    // Agrega una columna a una tabla solo si todavia no existe
    private static void agregarColumna(Connection cn, String tabla, String columna, String definicion) throws SQLException {
        boolean existe = false;
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + tabla + ")")) {
            while (rs.next()) {
                if (columna.equalsIgnoreCase(rs.getString("name"))) {
                    existe = true;
                }
            }
        }
        if (!existe) {
            try (Statement st = cn.createStatement()) {
                st.execute("ALTER TABLE " + tabla + " ADD COLUMN " + columna + " " + definicion);
            }
        }
    }

    // Tarifario referencial de la zona (San Martin). Precios en soles,
    // tomados como referencia de empresas como Turismo Selva y de portales de venta de pasajes.
    // origen, destino, duracion en minutos, precio y horarios de salida
    private static final Object[][] TARIFARIO = {
            {"Tarapoto",   "Moyobamba",       120, 25.0, "06:00,10:00,14:00,18:00"},
            {"Moyobamba",  "Tarapoto",        120, 25.0, "05:30,09:30,13:30,17:30"},
            {"Tarapoto",   "Juanjui",         210, 30.0, "05:00,12:00,17:00"},
            {"Juanjui",    "Tarapoto",        210, 30.0, "05:00,12:00,17:00"},
            {"Moyobamba",  "Juanjui",         360, 50.0, "07:00,15:00"},
            {"Juanjui",    "Moyobamba",       360, 50.0, "06:00,14:00"},
            {"Moyobamba",  "Rioja",            40,  6.0, "06:30,12:30,17:30"},
            {"Rioja",      "Moyobamba",        40,  6.0, "07:30,13:30,18:30"},
            {"Moyobamba",  "Nueva Cajamarca",  60, 10.0, "07:00,13:00"},
            {"Nueva Cajamarca", "Moyobamba",   60, 10.0, "08:30,14:30"},
            {"Rioja",      "Tarapoto",        140, 28.0, "06:00,14:00"},
            {"Tarapoto",   "Rioja",           140, 28.0, "08:00,16:00"},
            {"Tarapoto",   "Yurimaguas",      150, 25.0, "06:00,13:00"},
            {"Yurimaguas", "Tarapoto",        150, 25.0, "06:00,13:00"},
            {"Tarapoto",   "Tocache",         330, 60.0, "06:00,15:00"},
            {"Tocache",    "Tarapoto",        330, 60.0, "05:30,14:30"},
            {"Tarapoto",   "Lamas",            25,  4.0, "07:00,11:00,16:00"},
            {"Lamas",      "Tarapoto",         25,  4.0, "08:00,12:00,17:00"},
            {"Moyobamba",  "Soritor",          30,  4.0, "06:00,10:00,15:00"},
            {"Soritor",    "Moyobamba",        30,  4.0, "07:00,11:00,16:00"}
    };

    private static void insertTarifario(Connection cn) throws SQLException {
        String sql = "INSERT INTO tarifa(origen,destino,hora_salida,duracion_min,precio) VALUES(?,?,?,?,?);";
        try (PreparedStatement st = cn.prepareStatement(sql)) {
            for (Object[] ruta : TARIFARIO) {
                for (String hora : ((String) ruta[4]).split(",")) {
                    st.setString(1, (String) ruta[0]);
                    st.setString(2, (String) ruta[1]);
                    st.setString(3, hora);
                    st.setInt(4, (Integer) ruta[2]);
                    st.setDouble(5, (Double) ruta[3]);
                    st.executeUpdate();
                }
            }
        }
    }

    // Flota inicial de la empresa: descripcion (auto, combi, bus), marca y capacidad de personas
    private static final Object[][] VEHICULOS = {
            {"auto",  "Toyota",        4},
            {"auto",  "Hyundai",       4},
            {"auto",  "Nissan",        4},
            {"combi", "Toyota",       15},
            {"combi", "Hyundai",      12},
            {"combi", "Mercedes-Benz", 19},
            {"bus",   "Volvo",        44},
            {"bus",   "Mercedes-Benz", 40},
            {"bus",   "Scania",       46},
            {"bus",   "Volvo",        40}
    };

    private static void insertVehiculos(Connection cn) throws SQLException {
        String sql = "INSERT INTO vehiculo(descripcion,marca,capacidad) VALUES(?,?,?);";
        try (PreparedStatement st = cn.prepareStatement(sql)) {
            for (Object[] v : VEHICULOS) {
                st.setString(1, (String) v[0]);
                st.setString(2, (String) v[1]);
                st.setInt(3, (Integer) v[2]);
                st.executeUpdate();
            }
        }
    }

    // Conductores iniciales (datos de ejemplo): nombres, apellidos, dni, edad, telefono y categoria de licencia
    private static final Object[][] CONDUCTORES = {
            {"Carlos Alberto", "Ramirez Soto",    "40125678", 45, "942118305", "A-IIIa"},
            {"Jorge Luis",     "Vasquez Tuesta",  "41236789", 41, "955230417", "A-IIIa"},
            {"Miguel Angel",   "Torres Pinedo",   "42347890", 38, "963341528", "A-IIIc"},
            {"Hector Manuel",  "Flores Saavedra", "43458901", 52, "971452639", "A-IIIc"},
            {"Walter",         "Delgado Cueva",   "44569012", 36, "982563740", "A-IIb"},
            {"Julio Cesar",    "Mori Rengifo",    "45670123", 33, "993674851", "A-IIb"},
            {"Edwin",          "Chavez Ruiz",     "46781234", 29, "944785962", "A-IIb"},
            {"Pedro Pablo",    "Salazar Medina",  "47892345", 48, "955896073", "A-IIIa"}
    };

    private static void insertConductores(Connection cn) throws SQLException {
        String sql = "INSERT INTO conductor(nombres,apellidos,dni,edad,telefono,categoriaLicencia) VALUES(?,?,?,?,?,?);";
        try (PreparedStatement st = cn.prepareStatement(sql)) {
            for (Object[] c : CONDUCTORES) {
                st.setString(1, (String) c[0]);
                st.setString(2, (String) c[1]);
                st.setString(3, (String) c[2]);
                st.setInt(4, (Integer) c[3]);
                st.setString(5, (String) c[4]);
                st.setString(6, (String) c[5]);
                st.executeUpdate();
            }
        }
    }

}
