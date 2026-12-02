package entregable_u3;

import entregable_u3.utils.ConexionDB;

import java.sql.SQLException;

public class MainLauncher {
    public static void main(String[] args) throws SQLException {
        if (args.length == 1 && "--verificar-instalacion".equals(args[0])) {
            try (var cn = ConexionDB.getConnection(); var st = cn.createStatement();
                 var rs = st.executeQuery("PRAGMA user_version")) {
                if (!rs.next() || rs.getInt(1) == 0) {
                    throw new SQLException("No se pudo verificar el esquema SQLite de la instalación");
                }
            }
            return;
        }
        HelloApplication.main(args);
    }
}
