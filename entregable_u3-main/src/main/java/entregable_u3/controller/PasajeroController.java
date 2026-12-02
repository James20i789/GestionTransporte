package entregable_u3.controller;

import entregable_u3.HelloApplication;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import entregable_u3.implementacion.PasajeroDaoImpl;
import entregable_u3.interfaces.IPasajeroDao;
import entregable_u3.modelo.Pasajero;
import entregable_u3.utils.UtilAlerts;

import java.time.LocalDate;
import java.util.Optional;

public class PasajeroController {
    private static UtilAlerts alertsUtils = new UtilAlerts();

    @FXML
    private TableView<Pasajero> tablePasajero;
    @FXML
    private TableColumn<Pasajero, Number> ColNumero;
    @FXML
    private TableColumn<Pasajero, Integer> ColId;
    @FXML
    private TableColumn<Pasajero, String> ColNombres;
    @FXML
    private TableColumn<Pasajero, String> ColApellidos;
    @FXML
    private TableColumn<Pasajero, String> ColDni;
    @FXML
    private TableColumn<Pasajero, Integer> ColEdad;
    @FXML
    private TableColumn<Pasajero, String> ColTelefono;
    @FXML
    private TableColumn<Pasajero, String> ColDireccion;
    @FXML
    private TableColumn<Pasajero, LocalDate> ColFechaNac;

    private final IPasajeroDao pasajeroDao = new PasajeroDaoImpl();
    private ObservableList<Pasajero> listaPasajero;

    @FXML
    public void initialize() {
        ColNumero.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(String.valueOf(getIndex() + 1));
                }
            }
        });

        //llenar las columnas
        ColId.setCellValueFactory(
                cellData -> cellData.getValue().idpasajeroProperty().asObject());
        ColNombres.setCellValueFactory(
                cellData -> cellData.getValue().nombresProperty());
        ColApellidos.setCellValueFactory(
                cellData -> cellData.getValue().apellidosProperty());
        ColDni.setCellValueFactory(
                cellData -> cellData.getValue().dniProperty());
        ColEdad.setCellValueFactory(
                cellData -> new ReadOnlyIntegerWrapper(cellData.getValue().calcularEdad()).asObject());
        ColTelefono.setCellValueFactory(
                cellData -> cellData.getValue().telefonoProperty());
        ColDireccion.setCellValueFactory(
                cellData -> cellData.getValue().direccionProperty());
        ColFechaNac.setCellValueFactory(
                cellData -> cellData.getValue().fechaNacimientoProperty());
        //cargar datos iniciales
        cargarDatos();
    }

    private void cargarDatos() {
        listaPasajero = FXCollections.observableArrayList(pasajeroDao.listAll());
        tablePasajero.setItems(listaPasajero);
    }

    @FXML
    private void handleNew() {
        showForm(null);
    }

    @FXML
    private void handleEdit() {
        Pasajero seleccionado = tablePasajero.getSelectionModel().getSelectedItem();
        if (seleccionado != null) {
            Pasajero completo = pasajeroDao.searchById(seleccionado.getIdpasajero());
            if (completo == null) {
                cargarDatos();
                new Alert(Alert.AlertType.WARNING, "El registro ya no está disponible.").showAndWait();
                return;
            }
            showForm(completo);
        } else {
            Alert alert = alertsUtils.mostrarAlerts("Seleccion requerida",
                    "Seleccione un registro de la tabla", "WARNING");
            alert.show();
        }
    }

    @FXML
    private void handleDelete() {
        Pasajero seleccionado = tablePasajero.getSelectionModel().getSelectedItem();
        if (seleccionado != null) {
            Alert confirm = alertsUtils.mostrarAlerts("Confirmar Eliminacion",
                    "Estas seguro de eliminar este registro?", "CONFIRMATION");
            Optional<ButtonType> result = confirm.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                if (pasajeroDao.delete(seleccionado)) {
                    listaPasajero.remove(seleccionado);
                } else {
                    Alert error = alertsUtils.mostrarAlerts("Error",
                            "No se pudo eliminar, el registro tiene datos relacionados", "ERROR");
                    error.show();
                }
            }
        } else {
            Alert alert = alertsUtils.mostrarAlerts("Seleccion requerida",
                    "Seleccione un registro de la tabla", "WARNING");
            alert.show();
        }
    }

    private void showForm(Pasajero x) {
        try {
            FXMLLoader loader = new FXMLLoader(HelloApplication.class
                    .getResource("/entregable_u3/views/pasajero-form.fxml"));
            Parent root = loader.load();
            PasajeroFormController controller = loader.getController();
            controller.setPasajero(x); //pasamos null si es nuevo
            Stage stage = new Stage();
            stage.setTitle(x == null ? "Nuevo pasajero" : "Editar pasajero");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.showAndWait();
            if (controller.isSaved()) {
                Pasajero procesado = controller.getPasajero();

                if (x == null) {
                    boolean result = pasajeroDao.insert(procesado);
                    if (result) {
                        Alert alert = alertsUtils.mostrarAlerts("Success", "Registro satisfactorio!!!", "CONFIRMATION");
                        alert.show();
                    } else {
                        Alert alert = alertsUtils.mostrarAlerts("Error", "Error al insertar!!!", "ERROR");
                        alert.show();
                    }
                } else {
                    boolean result = pasajeroDao.update(procesado);
                    if (result) {
                        Alert alert = alertsUtils.mostrarAlerts("Update", "Registro actualizado!!!", "WARNING");
                        alert.showAndWait();
                    } else {
                        Alert alert = alertsUtils.mostrarAlerts("Error", "Error al actualizar!!!", "ERROR");
                        alert.show();
                    }
                }
                cargarDatos();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
