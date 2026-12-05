# Gestión de Transporte

Aplicación de escritorio para programar viajes interurbanos y gestionar la venta de pasajes. Reúne los catálogos de una empresa de transporte, la disponibilidad de asientos y el seguimiento de las salidas y llegadas. El tarifario de ejemplo incluye rutas de San Martín y alrededores, con precios en soles.

## Descargar y abrir

Descarga el ZIP de tu plataforma en [GitHub Releases](https://github.com/James20i789/GestionTransporte/releases/latest). Extrae la carpeta completa antes de ejecutar la aplicación. Cada paquete incluye Java 21, JavaFX y el controlador SQLite.

| Plataforma | Archivo | Ejecutable dentro del ZIP |
| --- | --- | --- |
| Windows x64 | `GestionTransporte-windows-x64.zip` | `GestionTransporte/GestionTransporte.exe` |
| Linux x64 | `GestionTransporte-linux-x64.zip` | `GestionTransporte/bin/GestionTransporte` |

Linux requiere una sesión gráfica con GTK 3. Si el descompresor omite el permiso de ejecución, usa `chmod +x GestionTransporte/bin/GestionTransporte`. El archivo `.sha256` de cada ZIP permite verificar la descarga con `sha256sum -c GestionTransporte-linux-x64.zip.sha256` en Linux o `Get-FileHash GestionTransporte-windows-x64.zip` en PowerShell. En Windows, compara el valor devuelto con el del archivo publicado.

En el primer inicio, la aplicación crea la base de datos local y pide configurar el usuario `admin` con una contraseña de al menos 12 caracteres. La instalación nueva incluye tarifas, conductores y vehículos **de ejemplo**, que se pueden editar o eliminar desde sus módulos.

## Qué permite hacer

| Módulo | Operación |
| --- | --- |
| Conductores | Registrar y actualizar datos de contacto, DNI y categoría de licencia. |
| Pasajeros | Registrar titulares y acompañantes. La edad se calcula a partir de la fecha de nacimiento cuando está disponible. |
| Vehículos | Mantener la flota y su capacidad. Los viajes activos conservan suficiente aforo para los pasajes ya emitidos. |
| Tarifario | Administrar origen, destino, hora de salida, duración y precio de referencia. |
| Viajes | Programar por fecha y tarifa, asignar conductor y vehículo y registrar las horas reales de salida y llegada. |
| Pasajes | Comprar de 1 a 10 plazas para un mismo viaje, consultar por DNI del pasajero o comprador y eliminar un pasaje antes de la salida programada, mientras el viaje sigue en espera. |

1. Revisa los catálogos y registra a los pasajeros antes de venderles pasajes.
2. Programa un viaje eligiendo fecha, tarifa, conductor y vehículo. La llegada prevista se calcula con la duración de la tarifa, incluso cuando cruza la medianoche. Dos viajes de un mismo conductor o vehículo pueden tocarse en el tiempo y deben conservar intervalos sin solapamientos.
3. En **Pasajes**, selecciona un viaje en espera con salida futura. El titular debe tener al menos 18 años y viajar con el grupo. Cada acompañante ocupa una plaza y se identifica por DNI. La compra se guarda completa en una transacción y genera un código `PAS-año-número` por pasajero. Una persona puede ocupar una plaza por viaje y sus horarios deben ser compatibles. Si el itinerario o el precio cambian mientras se prepara la compra, vuelve a seleccionar el viaje.
4. En **Viajes**, registra la salida real para pasar de **En espera** a **En tránsito**. Luego registra la llegada para cambiar a **En destino**. Las horas reales deben haber ocurrido y la llegada debe ser igual o posterior a la salida. La venta se cierra al llegar la hora programada o al registrar una salida anticipada.

El viaje guarda su itinerario, horario y precio al programarse. Las ediciones posteriores del tarifario se aplican a nuevas programaciones. Un viaje con pasajes emitidos conserva sus condiciones y permite reasignar conductor y vehículo en estado **En espera** si el horario y el aforo lo permiten. Los viajes iniciados y sus pasajes quedan disponibles para consulta.

## Datos y actualización

| Configuración | Ruta |
| --- | --- |
| Ruta predeterminada | `SistemaTransporte/transporte.db` dentro del directorio de usuario |
| Base anterior de Windows | `C:\DB\transporte.db` si el archivo existe |
| Ruta personalizada | Variable de entorno `TRANSPORTE_DB` o propiedad JVM `-Dtransporte.db=…`, con prioridad para la propiedad |

La aplicación utiliza la fecha y la zona horaria del equipo. SQLite guarda los datos en un archivo local. Cada estación tiene su propia base cuando usa la configuración predeterminada.

Para actualizar una instalación, cierra la aplicación y realiza una copia de `transporte.db` antes de abrir la nueva versión. La migración se ejecuta en una transacción y conserva los identificadores y los pasajes anteriores. Para reconstruir la ruta y el precio de un viaje legado usa la tarifa a la que estaba asociado. El costo ya grabado en cada pasaje se conserva. Los pasajeros de pasajes antiguos sin un comprador explícito aparecen como titulares de esos registros.

Las contraseñas nuevas y las heredadas se guardan como hashes PBKDF2 con sal. Si el administrador anterior conservaba la contraseña inicial de fábrica, el primer inicio pedirá establecer una nueva. Las cuentas con claves propias conservan su acceso. El respaldo SQL de ejemplo en `entregable_u3-main/Data/transporte-backup.sql` puede importarse a un archivo SQLite vacío y abrirse luego con `TRANSPORTE_DB` para migrarlo.

## Desarrollo

Se requiere un JDK 21 y acceso a Maven Central. Maven Wrapper descarga la versión fijada de Maven y verifica su suma SHA-256.

```bash
git clone https://github.com/James20i789/GestionTransporte.git
cd GestionTransporte/entregable_u3-main
./mvnw clean verify
./mvnw javafx:run
```

En Windows, usa `mvnw.cmd` en CMD o `.\mvnw.cmd` en PowerShell. Para ejecutar la prueba gráfica en Linux instala Xvfb y GTK 3 y usa `xvfb-run -a ./mvnw -Dtransporte.pruebas.gui=true verify`.

| Ruta dentro de `entregable_u3-main` | Contenido |
| --- | --- |
| `src/main/java/entregable_u3/controller` | Controladores JavaFX de las vistas y formularios. |
| `src/main/java/entregable_u3/modelo` | Entidades, propiedades JavaFX y sesión local. |
| `src/main/java/entregable_u3/interfaces`, `implementacion` | Contratos DAO y acceso a datos mediante JDBC. |
| `src/main/java/entregable_u3/utils` | Apertura de conexiones, migración y verificación de contraseñas. |
| `src/main/resources/entregable_u3/views` | Vistas FXML, formularios y estilos. |
| `src/main/resources/entregable_u3/utils/reglas.sql` | Reglas SQLite que protegen el aforo, los horarios, las compras y las transiciones de viaje. |
| `src/test` | Pruebas JUnit de migración, autenticación, aforo, concurrencia, compras, programación y flujo gráfico. |

## Empaquetado y publicación

Desde `entregable_u3-main`, ejecuta `./mvnw clean verify` y luego crea la imagen para el sistema operativo en que compilas. Reemplaza `1.1.1` por la versión de `pom.xml` al preparar una nueva entrega.

```bash
jpackage --type app-image --name GestionTransporte --app-version 1.1.1 --module-path target/aplicacion --module entregable_u3/entregable_u3.MainLauncher --dest target/distribucion
```

La carpeta `target/distribucion/GestionTransporte` contiene el producto final. El flujo [Pruebas y distribución](.github/workflows/distribucion.yml) construye los ZIP y comprueba los ejecutables después de extraerlos en Windows y Linux. Para publicar una nueva versión, se crea sobre `main` una etiqueta `v` seguida de la versión de `pom.xml`. Tras completar las dos compilaciones, GitHub Actions publica los ZIP y sus sumas SHA-256 en Releases.

## AUTOR DEL REPOSITORIO

<table>
  <tr>
    <td align="center" valign="middle" width="120">
      <a href="https://github.com/James20i789"><img src="https://avatars.githubusercontent.com/u/197356014?v=4" width="92" height="92" alt="Avatar de James Rios"></a>
    </td>
    <td valign="middle">
      <strong><code> JamesRios</code></strong><br>
     Programador en formación <strong> | Desarrollo - Sistemas de Gestión de Transporte CORREGIDO </strong>.
      <br><br>
      <a href="https://github.com/James20i789">@James20i789</a> · <a href="https://www.instagram.com/jamechouu.rs__/">Instagram</a> · <a href="https://web.facebook.com/james.alfredo.3979489/">Facebook</a>
    </td>
  </tr>
</table>

<sub>© 2026 James Rios</sub>
