module entregable_u3 {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.sql;
    requires org.xerial.sqlitejdbc;

    exports entregable_u3;
    opens entregable_u3.controller to javafx.fxml;
}
