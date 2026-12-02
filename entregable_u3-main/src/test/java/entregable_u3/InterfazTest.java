package entregable_u3;

import entregable_u3.implementacion.ConductorDaoImpl;
import entregable_u3.implementacion.TarifaDaoImpl;
import entregable_u3.implementacion.VehiculoDaoImpl;
import entregable_u3.implementacion.ViajeDaoImpl;
import entregable_u3.modelo.UserSession;
import entregable_u3.modelo.Viaje;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "transporte.pruebas.gui", matches = "true")
class InterfazTest {
    @TempDir Path temporal;

    @Test
    void abreLasVistasYRegistraLaSalidaYLlegadaDesdeLaTabla() throws Exception {
        System.setProperty("transporte.db", temporal.resolve("interfaz.db").toString());
        try {
            ViajeDaoImpl viajes = new ViajeDaoImpl();
            Viaje programacion = new Viaje();
            programacion.setTarifa(new TarifaDaoImpl().searchById(1));
            programacion.setConductor(new ConductorDaoImpl().listAll().getFirst());
            programacion.setVehiculo(new VehiculoDaoImpl().listAll().getFirst());
            programacion.setFechaSalida(LocalDate.now().plusDays(2).atStartOfDay());
            assertTrue(viajes.insert(programacion));

            FutureTask<Void> prueba = new FutureTask<>(() -> {
                Stage stage = new Stage();
                try {
                    HelloApplication.mostrarLogin(stage);
                    Parent login = stage.getScene().getRoot();
                    assertTrue(login.lookup("#confirmacion").isVisible());
                    ((PasswordField) login.lookup("#txtPassword")).setText("Prueba de GUI 2026");
                    ((PasswordField) login.lookup("#txtConfirmacion")).setText("Prueba de GUI 2026");
                    ((Button) login.lookup("#btnIngresar")).fire();
                    assertNotNull(UserSession.getInstance().getUserLogin());

                    Parent inicio = stage.getScene().getRoot();
                    for (String seccion : List.of("Inicio", "Conductores", "Pasajeros", "Vehiculos", "Tarifario", "Pasajes", "Viajes")) {
                        boton(inicio, seccion).fire();
                    }
                    for (String nombre : List.of("acompanante", "conductor", "pasaje", "pasajero",
                            "tarifa", "vehiculo", "viaje", "viaje-real")) {
                        var archivo = HelloApplication.class.getResource("/entregable_u3/views/" + nombre + "-form.fxml");
                        assertNotNull(FXMLLoader.load(archivo));
                    }

                    TableView<?> tabla = (TableView<?>) inicio.lookup("#tableViaje");
                    Button salida = (Button) inicio.lookup("#btnSalida");
                    Button llegada = (Button) inicio.lookup("#btnLlegada");
                    tabla.getSelectionModel().selectFirst();
                    assertFalse(salida.isDisabled());
                    assertTrue(llegada.isDisabled());
                    guardarModal(salida, "Registrar salida real");
                    assertEquals("T", viajes.listAll().getFirst().getEstado());

                    tabla.getSelectionModel().selectFirst();
                    assertFalse(llegada.isDisabled());
                    guardarModal(llegada, "Registrar llegada real");
                    assertEquals("D", viajes.listAll().getFirst().getEstado());

                    boton(inicio, "Cerrar Sesion").fire();
                    assertNull(UserSession.getInstance().getUserLogin());
                    assertFalse(stage.getScene().getRoot().lookup("#confirmacion").isVisible());
                } finally {
                    stage.close();
                }
                return null;
            });
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                prueba.run();
            });
            prueba.get(25, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
            System.clearProperty("transporte.db");
        }
    }

    private Button boton(Parent raiz, String texto) {
        return raiz.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> texto.equals(b.getText())).findFirst().orElseThrow();
    }

    private void guardarModal(Button accion, String titulo) {
        FutureTask<Void> completar = new FutureTask<>(() -> {
            Stage dialogo = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast)
                    .filter(ventana -> titulo.equals(ventana.getTitle())).findFirst().orElseThrow();
            try {
                boton(dialogo.getScene().getRoot(), "Guardar").fire();
            } finally {
                dialogo.close();
            }
            return null;
        });
        Platform.runLater(completar);
        accion.fire();
        assertTrue(completar.isDone(), "El diálogo debe abrirse y procesar el guardado");
        assertDoesNotThrow(() -> { completar.get(); });
    }
}
