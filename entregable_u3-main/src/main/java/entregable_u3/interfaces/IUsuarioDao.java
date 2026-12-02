package entregable_u3.interfaces;

import entregable_u3.modelo.Usuario;

import java.sql.SQLException;

public interface IUsuarioDao {
    Usuario login(String user, String password) throws SQLException;
    boolean requiereConfiguracionInicial() throws SQLException;
    boolean configurarAdministrador(String clave) throws SQLException;
    boolean insert_user(Usuario usuario) throws SQLException;
}
