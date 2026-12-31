package pe.albrugroup.billing_service.entity.enums;

public enum Concepto {
    SUELDO_AFECTO,
    BONO_PRODUCTIVIDAD,
    BONO_PUNTUALIDAD,
    BONO_MOVILIDAD,
    BONO_LIDERAZGO,
    BONO_CAPACITACION,
    BONO_ADICIONAL,
    HORAS_EXTRA,
    // Rework 70: liquidacion de horas del mes (superavit / deficit).
    HORAS_ADICIONALES,
    DESCUENTO_DEFICIT_HORAS,
    DESCUENTO_TARDANZAS,
    DESCUENTO_FALTAS,
    ADELANTO_SUELDO,
    VENTAS_VALIDAS,
    TARDANZA_REGISTRADA,
    FALTA_REGISTRADA
}
