package pe.albrugroup.schedule_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.request.horario.BloqueHorarioRequest;
import pe.albrugroup.schedule_service.entity.response.horario.JornadaEfectivaResponse;
import pe.albrugroup.schedule_service.entity.response.horario.TramoJornadaResponse;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.repository.EmpleadoPersonaRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CruceEmpleosValidatorTest {

    private static final Long EMPLEO_RUNA = 2L;
    private static final Long EMPLEO_LYBTEL = 99L;
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);

    @Mock private EmpleadoPersonaRepository empleadoPersonaRepository;
    @Mock private HorarioRepository horarioRepository;
    @Mock private JornadaEfectivaResolver jornadaResolver;

    @InjectMocks private CruceEmpleosValidator validator;

    private static BloqueHorarioRequest bloque(Dia dia, String entrada, String salida, boolean laborable) {
        return BloqueHorarioRequest.builder().dia(dia)
                .horaEntrada(LocalTime.parse(entrada)).horaSalida(LocalTime.parse(salida))
                .laborable(laborable).build();
    }

    private static Horario horarioRuna(String entrada, String salida) {
        Horario horario = Horario.builder().id(1L).idEmpleado(EMPLEO_RUNA).fechaInicio(LUNES.minusMonths(1)).build();
        horario.getDetalles().add(HorarioDetalle.builder().horario(horario).dia(Dia.LUNES)
                .horaEntrada(LocalTime.parse(entrada)).horaSalida(LocalTime.parse(salida)).laborable(true).build());
        return horario;
    }

    private void personaConDosEmpleos() {
        when(empleadoPersonaRepository.existsById(EMPLEO_LYBTEL)).thenReturn(true);
        when(empleadoPersonaRepository.findOtrosEmpleosDeLaPersona(EMPLEO_LYBTEL)).thenReturn(List.of(EMPLEO_RUNA));
    }

    @Test
    void bloqueaUnHorarioBaseQueSeCruzaConElDelOtroEmpleo() {
        personaConDosEmpleos();
        when(horarioRepository.findSolapamientos(EMPLEO_RUNA, LUNES, null, null))
                .thenReturn(List.of(horarioRuna("08:00", "12:00")));

        assertThatThrownBy(() -> validator.validarHorarioBase(EMPLEO_LYBTEL, LUNES, null,
                List.of(bloque(Dia.LUNES, "11:00", "15:00", true))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("LUNES");
    }

    @Test
    void permiteHorariosContiguosSinCruce() {
        personaConDosEmpleos();
        when(horarioRepository.findSolapamientos(EMPLEO_RUNA, LUNES, null, null))
                .thenReturn(List.of(horarioRuna("08:00", "12:00")));

        assertThatCode(() -> validator.validarHorarioBase(EMPLEO_LYBTEL, LUNES, null,
                List.of(bloque(Dia.LUNES, "13:00", "17:00", true),
                        bloque(Dia.MARTES, "08:00", "12:00", true))))
                .doesNotThrowAnyException();
    }

    @Test
    void ignoraLosDiasDeDescanso() {
        personaConDosEmpleos();
        when(horarioRepository.findSolapamientos(EMPLEO_RUNA, LUNES, null, null))
                .thenReturn(List.of(horarioRuna("08:00", "12:00")));

        assertThatCode(() -> validator.validarHorarioBase(EMPLEO_LYBTEL, LUNES, null,
                List.of(bloque(Dia.LUNES, "08:00", "12:00", false))))
                .doesNotThrowAnyException();
    }

    @Test
    void soloComparaLosDiasQueCaenEnElRangoCompartido() {
        personaConDosEmpleos();
        LocalDate martes = LUNES.plusDays(1);
        // Rango compartido: solo martes y miercoles -> el lunes del otro empleo no cuenta.
        when(horarioRepository.findSolapamientos(EMPLEO_RUNA, martes, martes.plusDays(1), null))
                .thenReturn(List.of(horarioRuna("08:00", "12:00")));

        assertThatCode(() -> validator.validarHorarioBase(EMPLEO_LYBTEL, martes, martes.plusDays(1),
                List.of(bloque(Dia.LUNES, "08:00", "12:00", true))))
                .doesNotThrowAnyException();
    }

    @Test
    void unaPersonaConUnSoloEmpleoNoSeValida() {
        when(empleadoPersonaRepository.existsById(EMPLEO_RUNA)).thenReturn(true);
        when(empleadoPersonaRepository.findOtrosEmpleosDeLaPersona(EMPLEO_RUNA)).thenReturn(List.of());

        validator.validarHorarioBase(EMPLEO_RUNA, LUNES, null, List.of(bloque(Dia.LUNES, "08:00", "12:00", true)));

        verify(horarioRepository, never()).findSolapamientos(any(), any(), any(), any());
    }

    @Test
    void bloqueaUnaJornadaPuntualQueSeCruzaConLaJornadaEfectivaDelOtroEmpleo() {
        personaConDosEmpleos();
        TramoJornadaResponse tramo = new TramoJornadaResponse();
        tramo.setInicio(LUNES.atTime(8, 0));
        tramo.setFin(LUNES.atTime(12, 0));
        JornadaEfectivaResponse jornada = new JornadaEfectivaResponse();
        jornada.setTramos(List.of(tramo));
        when(jornadaResolver.resolverSiExiste(EMPLEO_RUNA, LUNES)).thenReturn(Optional.of(jornada));

        assertThatThrownBy(() -> validator.validarJornadaPuntual(
                EMPLEO_LYBTEL, LUNES, LocalTime.of(11, 30), LocalTime.of(14, 0)))
                .isInstanceOf(ConflictException.class);
        assertThatCode(() -> validator.validarJornadaPuntual(
                EMPLEO_LYBTEL, LUNES, LocalTime.of(12, 0), LocalTime.of(14, 0)))
                .doesNotThrowAnyException();
    }
}
