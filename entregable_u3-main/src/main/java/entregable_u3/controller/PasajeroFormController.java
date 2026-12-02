package entregable_u3.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import entregable_u3.modelo.Pasajero;
import entregable_u3.utils.UtilAlerts;

import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;

public class PasajeroFormController {
    private static UtilAlerts alertsUtils = new UtilAlerts();

    @FXML
    private Label lblTitulo;

    @FXML
    private TextField txtNombres, txtApellidos, txtDni, txtEdad, txtTelefono, txtDireccion;

    @FXML
    private DatePicker dpFechaNacimiento;

    private Pasajero pasajero;
    private boolean saved = false;

    @FXML
    private void initialize() {
        dpFechaNacimiento.valueProperty().addListener((propiedad, anterior, fecha) -> {
            txtEdad.setEditable(fecha == null);
            if (fecha != null) {
                txtEdad.setText(Integer.toString(Period.between(fecha, LocalDate.now()).getYears()));
            }
        });
    }

    public void setPasajero(Pasajero p) {
        this.pasajero = p;
        if (p != null) {
            lblTitulo.setText("Editar pasajero");
            txtNombres.setText(p.getNombres());
            txtApellidos.setText(p.getApellidos());
            txtDni.setText(p.getDni());
            txtEdad.setText(String.valueOf(p.getEdad()));
            txtTelefono.setText(p.getTelefono());
            txtDireccion.setText(p.getDireccion());
            dpFechaNacimiento.setValue(p.getFechaNacimiento());
        }
    }

    public boolean isSaved() {
        return saved;
    }

    public Pasajero getPasajero() {
        return pasajero;
    }

    private void cerrar() {
        Stage stage = (Stage) txtNombres.getScene().getWindow();
        stage.close();
    }

    private boolean validated() {
        if (txtNombres.getText().isBlank() || txtApellidos.getText().isBlank() || txtDni.getText().isBlank()) {
            Alert alert = alertsUtils.mostrarAlerts("ERROR", "Nombres, apellidos y DNI son obligatorios", "WARNING");
            alert.show();
            return false;
        }
        if (!txtDni.getText().strip().matches("[0-9]{8}")) {
            new Alert(Alert.AlertType.WARNING, "El DNI debe tener ocho dígitos.").showAndWait();
            return false;
        }
        try {
            dpFechaNacimiento.commitValue();
        } catch (DateTimeParseException e) {
            new Alert(Alert.AlertType.WARNING, "Ingrese una fecha de nacimiento válida.").showAndWait();
            return false;
        }
        LocalDate fecha = dpFechaNacimiento.getValue();
        if (fecha != null && fecha.isAfter(LocalDate.now())) {
            new Alert(Alert.AlertType.WARNING, "La fecha de nacimiento no puede ser futura.").showAndWait();
            return false;
        }
        try {
            if (Integer.parseInt(txtEdad.getText().strip()) < 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            Alert alert = alertsUtils.mostrarAlerts("ERROR", "Ingrese una edad de cero años o más, o la fecha de nacimiento.", "WARNING");
            alert.show();
            return false;
        }
        return true;
    }

    @FXML
    private void handleCancel() {
        cerrar();
    }

    @FXML
    private void handleSaved() {
        if (validated()) {
            if (pasajero == null) pasajero = new Pasajero();
            pasajero.setNombres(txtNombres.getText().trim());
            pasajero.setApellidos(txtApellidos.getText().trim());
            pasajero.setDni(txtDni.getText().trim());
            pasajero.setEdad(Integer.parseInt(txtEdad.getText().trim()));
            pasajero.setTelefono(txtTelefono.getText().trim());
            pasajero.setDireccion(txtDireccion.getText().trim());
            pasajero.setFechaNacimiento(dpFechaNacimiento.getValue());
            saved = true;
            cerrar();
        }
    }
}
