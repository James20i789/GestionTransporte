package entregable_u3.implementacion;

import entregable_u3.interfaces.IUsuarioDao;
import entregable_u3.modelo.Usuario;
import entregable_u3.utils.Claves;
import entregable_u3.utils.ConexionDB;

import java.sql.SQLException;

public class UsuarioDaoImpl implements IUsuarioDao {
    @Override
    public Usuario login(String user, String password) throws SQLException {
        String sql = "SELECT * FROM usuario WHERE user = ?";
        try (var cn = ConexionDB.getConnection(); var st = cn.prepareStatement(sql)) {
            st.setString(1, user);
            try (var rs = st.executeQuery()) {
                if (!rs.next() || !Claves.verificar(password, rs.getString("password"))) {
                    return null;
                }
                Usuario usuario = new Usuario();
                usuario.setIdusuario(rs.getInt("idusuario"));
                usuario.setUser(rs.getString("user"));
                usuario.setTipoUser(rs.getString("tipoUser"));
                usuario.setNombres(rs.getString("nombre"));
                usuario.setApellidos(rs.getString("apellidos"));
                usuario.setDni(rs.getString("dni"));
                return usuario;
            }
        }
    }

    @Override
    public boolean requiereConfiguracionInicial() throws SQLException {
        String sql = """
                SELECT NOT EXISTS (SELECT 1 FROM usuario)
                    OR EXISTS (SELECT 1 FROM usuario WHERE user = 'admin' AND password IS NULL)
                """;
        try (var cn = ConexionDB.getConnection(); var st = cn.createStatement();
             var rs = st.executeQuery(sql)) {
            return rs.getBoolean(1);
        }
    }

    @Override
    public boolean configurarAdministrador(String clave) throws SQLException {
        if (clave == null || clave.isBlank() || clave.length() < 12) {
            return false;
        }
        String sql = """
                INSERT INTO usuario (user, password, tipoUser, nombre)
                SELECT 'admin', ?, 'ADMIN', 'Administrador'
                WHERE NOT EXISTS (SELECT 1 FROM usuario)
                   OR EXISTS (SELECT 1 FROM usuario WHERE user = 'admin' AND password IS NULL)
                ON CONFLICT(user) DO UPDATE SET password = excluded.password
                WHERE usuario.password IS NULL
                """;
        try (var cn = ConexionDB.getConnection(); var st = cn.prepareStatement(sql)) {
            st.setString(1, Claves.generarHash(clave));
            return st.executeUpdate() == 1;
        }
    }

    @Override
    public boolean insert_user(Usuario u) throws SQLException {
        if (u.getPassword() == null || u.getPassword().isBlank() || u.getPassword().length() < 12) {
            return false;
        }
        String sql = """
                INSERT INTO usuario(user, password, tipoUser, nombre, apellidos, dni)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (var cn = ConexionDB.getConnection(); var st = cn.prepareStatement(sql)) {
            st.setString(1, u.getUser());
            st.setString(2, Claves.generarHash(u.getPassword()));
            st.setString(3, u.getTipoUser());
            st.setString(4, u.getNombres());
            st.setString(5, u.getApellidos());
            st.setString(6, u.getDni());
            return st.executeUpdate() == 1;
        }
    }
}
