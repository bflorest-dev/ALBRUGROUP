package pe.albrugroup.billing_service.service.bono;

import pe.albrugroup.billing_service.entity.enums.ModalidadTrabajo;

import java.math.BigDecimal;

/**
 * Insumos por empleado para calcular sus bonos. Cada CalculadoraBono toma solo lo que necesita.
 * {@code categoria} (OPERATIVO/ESTRUCTURAL/MANTENIMIENTO) viene de rrhh; la elegibilidad por capa se
 * aplica al asignar el bono (empleado_bono), aqui queda disponible como contexto.
 * {@code montoManualLiderazgo} es el monto cargado para bonos no calculables (LIDERAZGO); null si no hay.
 */
public record ContextoBonoEmpleado(
        Long idEmpleado,
        ModalidadTrabajo modalidad,
        String categoria,
        int ingresosTarde,
        int tardanzas,
        int minutosJornada,
        int minutosObjetivo,
        int ventasValidas,
        boolean primerContratoEnMes,
        BigDecimal montoManualLiderazgo
) {
}
