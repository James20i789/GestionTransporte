CREATE INDEX pasaje_viaje ON pasaje(viajeId);
-- siguiente
CREATE INDEX pasaje_pasajero_viaje ON pasaje(pasajeroId, viajeId);
-- siguiente
CREATE INDEX viaje_conductor_horario ON viaje(conductorId, fecha_salida, fecha_llegada);
-- siguiente
CREATE INDEX viaje_vehiculo_horario ON viaje(vehiculoId, fecha_salida, fecha_llegada);
-- siguiente
CREATE TRIGGER viaje_al_programar BEFORE INSERT ON viaje
BEGIN
    SELECT RAISE(ABORT, 'El viaje debe tener horario futuro, itinerario y precio válidos')
    WHERE NEW.fecha_salida <= strftime('%Y-%m-%d %H:%M', 'now', 'localtime')
       OR NEW.fecha_llegada <= NEW.fecha_salida OR NEW.estado <> 'E'
       OR NEW.fecha_salida_real IS NOT NULL OR NEW.fecha_llegada_real IS NOT NULL
       OR NEW.origen_programado IS NULL OR NEW.destino_programado IS NULL
       OR NEW.precio_programado IS NULL OR NEW.precio_programado <= 0;

    SELECT RAISE(ABORT, 'El conductor o el vehículo ya está asignado en ese horario')
    WHERE EXISTS (
        SELECT 1 FROM viaje
        WHERE (conductorId = NEW.conductorId OR vehiculoId = NEW.vehiculoId)
          AND NEW.fecha_salida < fecha_llegada AND NEW.fecha_llegada > fecha_salida
    );
END;
-- siguiente
CREATE TRIGGER viaje_al_reprogramar
BEFORE UPDATE OF tarifaId, conductorId, vehiculoId, fecha_salida, fecha_llegada,
                 origen_programado, destino_programado, precio_programado ON viaje
BEGIN
    SELECT RAISE(ABORT, 'Solo se pueden editar los viajes en espera')
    WHERE OLD.estado <> 'E';

    SELECT RAISE(ABORT, 'La nueva programación debe tener fechas válidas y futuras')
    WHERE NEW.fecha_llegada <= NEW.fecha_salida
       OR ((NEW.fecha_salida IS NOT OLD.fecha_salida OR NEW.fecha_llegada IS NOT OLD.fecha_llegada)
           AND NEW.fecha_salida <= strftime('%Y-%m-%d %H:%M', 'now', 'localtime'));

    SELECT RAISE(ABORT, 'Los pasajes emitidos conservan su itinerario y horario')
    WHERE EXISTS (SELECT 1 FROM pasaje WHERE viajeId = OLD.idviaje)
      AND (NEW.tarifaId IS NOT OLD.tarifaId OR NEW.fecha_salida IS NOT OLD.fecha_salida
        OR NEW.fecha_llegada IS NOT OLD.fecha_llegada OR NEW.origen_programado IS NOT OLD.origen_programado
        OR NEW.destino_programado IS NOT OLD.destino_programado OR NEW.precio_programado IS NOT OLD.precio_programado);

    SELECT RAISE(ABORT, 'El vehículo no tiene capacidad para los pasajes ya emitidos')
    WHERE (SELECT capacidad FROM vehiculo WHERE idvehiculo = NEW.vehiculoId)
          < (SELECT COUNT(*) FROM pasaje WHERE viajeId = OLD.idviaje);

    SELECT RAISE(ABORT, 'El conductor o el vehículo ya está asignado en ese horario')
    WHERE EXISTS (
        SELECT 1 FROM viaje
        WHERE idviaje <> OLD.idviaje
          AND (conductorId = NEW.conductorId OR vehiculoId = NEW.vehiculoId)
          AND NEW.fecha_salida < fecha_llegada AND NEW.fecha_llegada > fecha_salida
    );
END;
-- siguiente
CREATE TRIGGER viaje_al_registrar_salida_o_llegada
BEFORE UPDATE OF estado, fecha_salida_real, fecha_llegada_real ON viaje
BEGIN
    SELECT RAISE(ABORT, 'Registre primero la salida real y luego la llegada')
    WHERE NOT (
        (OLD.estado = 'E' AND NEW.estado = 'T'
            AND NEW.fecha_salida_real IS NOT NULL AND NEW.fecha_llegada_real IS NULL)
        OR (OLD.estado = 'T' AND NEW.estado = 'D'
            AND OLD.fecha_salida_real IS NOT NULL AND NEW.fecha_salida_real IS OLD.fecha_salida_real
            AND NEW.fecha_llegada_real IS NOT NULL AND NEW.fecha_llegada_real >= OLD.fecha_salida_real)
    );

    SELECT RAISE(ABORT, 'El horario real no puede ser futuro')
    WHERE COALESCE(NEW.fecha_llegada_real, NEW.fecha_salida_real) > strftime('%Y-%m-%d %H:%M', 'now', 'localtime');

    SELECT RAISE(ABORT, 'La salida real debe respetar la fecha de emisión de los pasajes')
    WHERE NEW.estado = 'T' AND EXISTS (
        SELECT 1 FROM pasaje WHERE viajeId = OLD.idviaje AND fecha_emision > NEW.fecha_salida_real
    );

    SELECT RAISE(ABORT, 'El conductor o el vehículo sigue en tránsito en otro viaje')
    WHERE NEW.estado = 'T' AND EXISTS (
        SELECT 1 FROM viaje
        WHERE idviaje <> OLD.idviaje AND estado = 'T'
          AND (conductorId = OLD.conductorId OR vehiculoId = OLD.vehiculoId)
    );
END;
-- siguiente
CREATE TRIGGER viaje_al_eliminar BEFORE DELETE ON viaje
WHEN OLD.estado <> 'E'
BEGIN
    SELECT RAISE(ABORT, 'El viaje ya tiene una salida registrada');
END;
-- siguiente
CREATE TRIGGER vehiculo_al_cambiar_capacidad BEFORE UPDATE OF capacidad ON vehiculo
WHEN NEW.capacidad < OLD.capacidad
BEGIN
    SELECT RAISE(ABORT, 'La nueva capacidad es menor que la cantidad de pasajes emitidos para un viaje activo')
    WHERE EXISTS (
        SELECT 1 FROM viaje
        WHERE vehiculoId = OLD.idvehiculo AND estado IN ('E', 'T')
          AND (SELECT COUNT(*) FROM pasaje WHERE viajeId = idviaje) > NEW.capacidad
    );
END;
-- siguiente
CREATE TRIGGER pasaje_al_emitir BEFORE INSERT ON pasaje
BEGIN
    SELECT RAISE(ABORT, 'Solo se venden pasajes para viajes en espera con salida futura')
    WHERE NOT EXISTS (
        SELECT 1 FROM viaje WHERE idviaje = NEW.viajeId
          AND estado = 'E' AND fecha_salida > strftime('%Y-%m-%d %H:%M', 'now', 'localtime')
          AND NEW.fecha_emision < fecha_salida
          AND NEW.fecha_emision <= strftime('%Y-%m-%d %H:%M', 'now', 'localtime')
    );

    SELECT RAISE(ABORT, 'El pasajero debe tener un solo asiento por viaje y horario')
    WHERE EXISTS (
        SELECT 1 FROM pasaje p
        JOIN viaje v ON v.idviaje = p.viajeId
        JOIN viaje nuevo ON nuevo.idviaje = NEW.viajeId
        WHERE p.pasajeroId = NEW.pasajeroId
          AND (v.idviaje = nuevo.idviaje
            OR (nuevo.fecha_salida < v.fecha_llegada AND nuevo.fecha_llegada > v.fecha_salida))
    );

    SELECT RAISE(ABORT, 'El viaje no tiene asientos disponibles')
    WHERE (SELECT COUNT(*) FROM pasaje WHERE viajeId = NEW.viajeId) >= (
        SELECT ve.capacidad FROM viaje v JOIN vehiculo ve ON ve.idvehiculo = v.vehiculoId
        WHERE v.idviaje = NEW.viajeId
    );
END;
-- siguiente
CREATE TRIGGER pasaje_al_editar BEFORE UPDATE OF pasajeroId, viajeId ON pasaje
BEGIN
    SELECT RAISE(ABORT, 'Solo se pueden cambiar pasajes de viajes en espera con salida futura')
    WHERE EXISTS (
        SELECT 1 FROM viaje WHERE idviaje IN (OLD.viajeId, NEW.viajeId)
          AND (estado <> 'E' OR fecha_salida <= strftime('%Y-%m-%d %H:%M', 'now', 'localtime'))
    );

    SELECT RAISE(ABORT, 'El pasajero debe tener un solo asiento por viaje y horario')
    WHERE EXISTS (
        SELECT 1 FROM pasaje p
        JOIN viaje v ON v.idviaje = p.viajeId
        JOIN viaje nuevo ON nuevo.idviaje = NEW.viajeId
        WHERE p.idpasaje <> OLD.idpasaje AND p.pasajeroId = NEW.pasajeroId
          AND (v.idviaje = nuevo.idviaje
            OR (nuevo.fecha_salida < v.fecha_llegada AND nuevo.fecha_llegada > v.fecha_salida))
    );

    SELECT RAISE(ABORT, 'El viaje no tiene asientos disponibles')
    WHERE (SELECT COUNT(*) FROM pasaje WHERE viajeId = NEW.viajeId AND idpasaje <> OLD.idpasaje) >= (
        SELECT ve.capacidad FROM viaje v JOIN vehiculo ve ON ve.idvehiculo = v.vehiculoId
        WHERE v.idviaje = NEW.viajeId
    );
END;
-- siguiente
CREATE TRIGGER pasaje_al_eliminar BEFORE DELETE ON pasaje
WHEN EXISTS (
    SELECT 1 FROM viaje WHERE idviaje = OLD.viajeId
      AND (estado <> 'E' OR fecha_salida <= strftime('%Y-%m-%d %H:%M', 'now', 'localtime'))
)
BEGIN
    SELECT RAISE(ABORT, 'Solo se pueden eliminar pasajes antes de la salida del viaje');
END;
