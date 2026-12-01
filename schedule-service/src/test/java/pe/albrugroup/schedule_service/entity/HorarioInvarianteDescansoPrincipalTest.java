package pe.albrugroup.schedule_service.entity;

import org.junit.jupiter.api.Test;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.exception.BadRequestException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Defensa a nivel de persistencia: el callback @PrePersist/@PreUpdate de {@link Horario} debe impedir
 * guardar un horario con descansos sin EXACTAMENTE un descanso principal, por cualquier camino.
 */
class HorarioInvarianteDescansoPrincipalTest {

    private static HorarioDetalle detalle(Dia dia, boolean laborable, boolean principal) {
        return HorarioDetalle.builder()
                .dia(dia)
                .laborable(laborable)
                .descansoPrincipal(principal)
                .build();
    }

    private static Horario horarioCon(List<HorarioDetalle> detalles) {
        Horario horario = Horario.builder().idEmpleado(123L).build();
        horario.setDetalles(detalles);
        return horario;
    }

    @Test
    void descansoUnicoSinPrincipal_lanza() {
        Horario horario = horarioCon(List.of(
                detalle(Dia.LUNES, true, false),
                detalle(Dia.DOMINGO, false, false) // descanso sin principal
        ));

        assertThatThrownBy(horario::validarInvarianteDescansoPrincipal)
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exactamente un descanso principal");
    }

    @Test
    void variosDescansosSinPrincipal_lanza() {
        Horario horario = horarioCon(List.of(
                detalle(Dia.LUNES, false, false),   // secundario
                detalle(Dia.DOMINGO, false, false)  // secundario
        ));

        assertThatThrownBy(horario::validarInvarianteDescansoPrincipal)
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void variosDescansosConDosPrincipales_lanza() {
        Horario horario = horarioCon(List.of(
                detalle(Dia.SABADO, false, true),
                detalle(Dia.DOMINGO, false, true)
        ));

        assertThatThrownBy(horario::validarInvarianteDescansoPrincipal)
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void unDescansoPrincipalMasUnoSecundario_pasa() {
        Horario horario = horarioCon(List.of(
                detalle(Dia.LUNES, true, false),
                detalle(Dia.MARTES, false, false),  // secundario
                detalle(Dia.DOMINGO, false, true)   // principal
        ));

        assertThatCode(horario::validarInvarianteDescansoPrincipal).doesNotThrowAnyException();
    }

    @Test
    void sinDescansos_pasa() {
        Horario horario = horarioCon(List.of(
                detalle(Dia.LUNES, true, false),
                detalle(Dia.MARTES, true, false)
        ));

        assertThatCode(horario::validarInvarianteDescansoPrincipal).doesNotThrowAnyException();
    }
}
