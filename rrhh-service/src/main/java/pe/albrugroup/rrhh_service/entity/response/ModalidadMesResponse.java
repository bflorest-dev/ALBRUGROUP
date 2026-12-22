package pe.albrugroup.rrhh_service.entity.response;

import pe.albrugroup.rrhh_service.entity.enums.Modalidad;

import java.time.LocalDate;
import java.util.List;

/**
 * Modalidad contractual de un empleado a lo largo de un mes, segun su HISTORIAL de contratos.
 * Cada tramo es un rango continuo de dias con la misma modalidad. Los dias del mes sin contrato no
 * aparecen en ningun tramo ({@code diasConContrato} < {@code diasMes} cuando ingresa o cesa a mitad de mes).
 * Sirve para prorratear metas que dependen de la modalidad (p. ej. cuotas de comision).
 */
public record ModalidadMesResponse(
        Long idEmpleado,
        int diasMes,
        int diasConContrato,
        List<Tramo> tramos
) {
    public record Tramo(Modalidad modalidad, LocalDate desde, LocalDate hasta, int dias) {
    }
}
