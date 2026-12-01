package pe.albrugroup.billing_service.service.bono;

import java.math.BigDecimal;

/** Valor de configuracion de un bono ya resuelto para una modalidad: monto y params propios. */
public record ConfigBonoValor(BigDecimal monto, Integer ventasMinimas) {
}
