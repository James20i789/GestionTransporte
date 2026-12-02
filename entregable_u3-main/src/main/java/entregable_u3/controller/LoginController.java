package entregable_u3.controller;

import entregable_u3.HelloApplication;
import entregable_u3.implementacion.UsuarioDaoImpl;
import entregable_u3.interfaces.IUsuarioDao;
import entregable_u3.modelo.UserSession;
import entregable_u3.modelo.Usuario;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.SQLException;

public class LoginController {
    @FXML private Label lblTitulo;
    @FXML private TextField txtUser;
    @FXML private PasswordField txtPassword;
    @FXML private PasswordField txtConfirmacion;
    @FXML private VBox confirmacion;
    @FXML private Button btnIngresar;

    private final IUsuarioDao usuarios = new UsuarioDaoImpl();
    private boolean configuracionInicial;

    @FXML
    private void initialize() throws SQLException {
        configuracionInicial = usuarios.requiereConfiguracionInicial();
        confirmacion.setVisible(configuracionInicial);
        confirmacion.setManaged(configuracionInicial);
        txtUser.setEditable(!configuracionInicial);
        lblTitulo.setText(configuracionInicial ? "Configurar administrador" : "Iniciar sesión");
        btnIngresar.setText(configuracionInicial ? "GUARDAR E INGRESAR" : "INGRESAR");
        txtPassword.setPromptText(configuracionInicial ? "Al menos 12 caracteres" : "Contraseña");
        if (configuracionInicial) {
            txtUser.setText("admin");
        } else {
            txtConfirmacion.clear();
        }
    }

    @FXML
    private void handleLogin() {
        String user = txtUser.getText().strip();
        String clave = txtPassword.getText();
        if (user.isBlank() || clave.isBlank()) {
            mostrarError("Ingrese el usuario y la contraseña.");
            return;
        }
        try {
            if (configuracionInicial) {
                if (clave.length() < 12 || !clave.equals(txtConfirmacion.getText())) {
                    mostrarError("Use al menos 12 caracteres y confirme la misma contraseña.");
                    return;
                }
                boolean creada = usuarios.configurarAdministrador(clave);
                initialize();
                ((Stage) txtUser.getScene().getWindow()).sizeToScene();
                if (!creada) {
                    mostrarError("El administrador ya fue configurado. Inicie sesión con su contraseña.");
                    return;
                }
            }
            Usuario usuario = usuarios.login(user, clave);
            if (usuario == null) {
                mostrarError("Las credenciales son incorrectas.");
                return;
            }
            UserSession.getInstance().setUserLogin(usuario);
            Stage stage = (Stage) txtUser.getScene().getWindow();
            stage.setScene(new Scene(FXMLLoader.load(
                    HelloApplication.class.getResource("/entregable_u3/views/main-view.fxml"))));
            stage.setTitle("Gestión de Transporte");
            stage.setMaximized(true);
        } catch (SQLException | IOException e) {
            UserSession.getInstance().cleanSession();
            e.printStackTrace();
            mostrarError("No se pudo abrir el sistema. Revise el acceso a la base de datos.");
        }
    }

    private void mostrarError(String mensaje) {
        new Alert(Alert.AlertType.ERROR, mensaje).showAndWait();
    }
}
