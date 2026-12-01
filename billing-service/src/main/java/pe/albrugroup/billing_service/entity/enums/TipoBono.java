package pe.albrugroup.billing_service.entity.enums;

/**
 * Catalogo de tipos de bono. Extensible: agregar un bono = alta en el catalogo + su CalculadoraBono.
 * El calculo de cada bono esta desacoplado (ver paquete service.bono).
 */
public enum TipoBono {
    PUNTUALIDAD,
    MOVILIDAD,
    PRODUCTIVIDAD,
    LIDERAZGO,
    CAPACITACION,
    ADICIONAL
}
