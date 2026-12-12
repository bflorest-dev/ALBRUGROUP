package pe.albrugroup.lead_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.configuration.CurrentUser;
import pe.albrugroup.lead_service.entity.Evento;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.request.RegistrarEventoRequest;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.EventoRepository;
import pe.albrugroup.lead_service.repository.LeadRepository;
import pe.albrugroup.lead_service.service.mapper.EventoMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventoServiceTimestampTest {

    @Mock private EventoRepository eventoRepository;
    @Mock private LeadRepository leadRepository;
    @Mock private CurrentUser currentUser;
    @Mock private EventoMapper eventoMapper;
    @Mock private PaginationService paginationService;

    @InjectMocks private EventoService eventoService;

    @Test
    void conservaElTimestampExplicitoDelRegistroRetroactivo() {
        Instant attributedAt = Instant.parse("2026-01-01T00:00:00Z");
        RegistrarEventoRequest request = RegistrarEventoRequest.builder()
                .idLead(25202L)
                .idCampana(7L)
                .idOrigen(1L)
                .accion(Accion.REGISTRO)
                .etapa(Etapa.PREVENTA)
                .build();
        when(leadRepository.existsById(25202L)).thenReturn(true);
        when(currentUser.empleadoID()).thenReturn(41L);
        when(currentUser.nombreCompleto()).thenReturn("GTR Prueba");
        when(currentUser.rolActivo()).thenReturn("GTR");
        when(eventoRepository.save(any(Evento.class))).thenAnswer(invocation -> invocation.getArgument(0));

        eventoService.registrarEvento(request, attributedAt);

        ArgumentCaptor<Evento> captor = ArgumentCaptor.forClass(Evento.class);
        verify(eventoRepository).save(captor.capture());
        assertThat(captor.getValue().getCreatedAt()).isEqualTo(attributedAt);
        assertThat(captor.getValue().getIdOrigen()).isEqualTo(1L);
    }

    @Test
    void rechazaIngresoSinOrigen() {
        for (Accion accion : new Accion[] {Accion.REGISTRO, Accion.NUEVA_OPORTUNIDAD}) {
            RegistrarEventoRequest request = RegistrarEventoRequest.builder()
                    .idLead(25202L)
                    .idCampana(7L)
                    .accion(accion)
                    .etapa(Etapa.PREVENTA)
                    .build();
            when(leadRepository.existsById(25202L)).thenReturn(true);

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> eventoService.registrarEvento(request)
            );

            assertThat(exception.getMessage()).contains("sin origen de ingreso");
        }
        verify(eventoRepository, never()).save(any());
    }

    @Test
    void rechazaFechaInstalacionFutura() {
        RegistrarEventoRequest request = RegistrarEventoRequest.builder()
                .idLead(25202L)
                .idCampana(7L)
                .accion(Accion.TIPIFICACION)
                .etapa(Etapa.VENTA)
                .fechaInstalacion(OperationalDateTime.today().plusDays(1))
                .build();
        when(leadRepository.existsById(25202L)).thenReturn(true);

        BadRequestException exception = assertThrows(
                BadRequestException.class,
                () -> eventoService.registrarEvento(request)
        );

        assertThat(exception.getMessage()).contains("La fecha de instalacion no puede ser futura");
        verify(eventoRepository, never()).save(any());
    }
}
