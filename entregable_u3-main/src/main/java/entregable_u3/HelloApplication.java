package entregable_u3;

import entregable_u3.utils.ConexionDB;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) {
        stage.getIcons().add(new Image(getClass().getResourceAsStream("/entregable_u3/img/logo.jpg")));
        try {
            mostrarLogin(stage);
        } catch (IOException e) {
            e.printStackTrace();
            new Alert(Alert.AlertType.ERROR,
                    "No se pudo abrir GestionTransporte. Revise el acceso a " + ConexionDB.rutaBaseDatos())
                    .showAndWait();
        }
    }

    public static void mostrarLogin(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(HelloApplication.class.getResource("/entregable_u3/views/login-view.fxml"));
        stage.setScene(new Scene(loader.load()));
        stage.setTitle("Gestión de Transporte · Iniciar sesión");
        stage.setMaximized(false);
        stage.sizeToScene();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
