package pe.albrugroup.lead_service.service;

import org.junit.jupiter.api.Test;
import pe.albrugroup.lead_service.service.ClasificacionVenta.Bloque;

import static org.assertj.core.api.Assertions.assertThat;

class ClasificacionVentaTest {

    @Test
    void mapeaLaMatrizWinALosBloquesDelDashboard() {
        assertThat(ClasificacionVenta.bloqueCohorte("GRABADO", 3)).isEqualTo(Bloque.SIN_INGRESAR);
        assertThat(ClasificacionVenta.bloqueCohorte("RECUPERABLE", 7)).isEqualTo(Bloque.SUBSANABLE);
        assertThat(ClasificacionVenta.bloqueCohorte("NO GESTIONABLE", 6)).isEqualTo(Bloque.RECHAZADA);
    }

    @Test
    void mantieneLaMatrizClaro() {
        assertThat(ClasificacionVenta.bloqueCohorte(null, null)).isEqualTo(Bloque.SIN_INGRESAR);
        assertThat(ClasificacionVenta.bloqueCohorte("SIN INGRESAR", 3)).isEqualTo(Bloque.SIN_INGRESAR);
        assertThat(ClasificacionVenta.bloqueCohorte("INGRESADO", 4)).isEqualTo(Bloque.REGISTRADA);
        assertThat(ClasificacionVenta.bloqueCohorte("PROGRAMADO", 5)).isEqualTo(Bloque.PROGRAMADA);
        assertThat(ClasificacionVenta.bloqueCohorte("SUBSANABLE", 2)).isEqualTo(Bloque.SUBSANABLE);
        assertThat(ClasificacionVenta.bloqueCohorte("INSTALADO", 6)).isEqualTo(Bloque.INSTALADA);
        assertThat(ClasificacionVenta.bloqueCohorte("NO RECUPERABLE", 5)).isEqualTo(Bloque.RECHAZADA);
    }

    @Test
    void alcanzoIngresadoSeDecidePorOrdenNoPorCodigo() {
        // WIN: SUBSANABLE (5) y RECUPERABLE (7) están por encima de INGRESADO (4).
        assertThat(ClasificacionVenta.alcanzoIngresado(5)).isTrue();
        assertThat(ClasificacionVenta.alcanzoIngresado(7)).isTrue();
        // CLARO / matriz vieja de WIN: SUBSANABLE en orden 2 = nunca ingresó. GRABADO (3) tampoco.
        assertThat(ClasificacionVenta.alcanzoIngresado(2)).isFalse();
        assertThat(ClasificacionVenta.alcanzoIngresado(3)).isFalse();
        assertThat(ClasificacionVenta.alcanzoIngresado(null)).isFalse();
    }

    @Test
    void rechazoTerminalQueNuncaIngresoQuedaFueraDePreventas() {
        assertThat(ClasificacionVenta.esPreventa("NO GESTIONABLE", 3)).isFalse();
        assertThat(ClasificacionVenta.bloqueCohorte("NO GESTIONABLE", 3)).isNull();
        assertThat(ClasificacionVenta.esPreventa("NO RECUPERABLE", 1)).isFalse();
        assertThat(ClasificacionVenta.esPreventa("NO GESTIONABLE", 5)).isTrue();
        assertThat(ClasificacionVenta.esPreventa("SUBSANABLE", 2)).isTrue();
        assertThat(ClasificacionVenta.esPreventa(null, null)).isTrue();
    }

    @Test
    void codigoDesconocidoNoSeAsignaAUnBloqueYSeDetecta() {
        assertThat(ClasificacionVenta.bloqueCohorte("CODIGO NUEVO", 4)).isNull();
        assertThat(ClasificacionVenta.esDesconocido("CODIGO NUEVO")).isTrue();
        assertThat(ClasificacionVenta.esDesconocido("RECUPERABLE")).isFalse();
        assertThat(ClasificacionVenta.esDesconocido(null)).isFalse();
    }
}
