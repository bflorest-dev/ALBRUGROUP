package pe.albrugroup.recruitment_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.recruitment_service.configuration.CurrentUser;
import pe.albrugroup.recruitment_service.entity.Evento;
import pe.albrugroup.recruitment_service.entity.Postulacion;
import pe.albrugroup.recruitment_service.entity.enums.Accion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoBandejaPostulacion;
import pe.albrugroup.recruitment_service.entity.enums.Etapa;
import pe.albrugroup.recruitment_service.repository.EventoRepository;
import pe.albrugroup.recruitment_service.repository.PostulacionRepository;
import pe.albrugroup.recruitment_service.service.mapper.EventoMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventoServiceTest {

    @Mock
    private EventoRepository eventoRepository;

    @Mock
    private PostulacionRepository postulacionRepository;

    @Mock
    private EventoMapper eventoMapper;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private PaginationService paginationService;

    @InjectMocks
    private EventoService service;

    @Test
    void registraBajaConComentarioLargoSinConcatenarMetadatos() {
        String comentario = "x".repeat(2000);
        Postulacion postulacion = Postulacion.builder()
                .etapa(Etapa.RECLUTAMIENTO)
                .build();
        when(currentUser.empleadoID()).thenReturn(950020L);

        service.registrarBajaPostulacion(
                postulacion,
                "No desea continuar",
                EstadoBandejaPostulacion.SIN_CONTACTO,
                comentario
        );

        ArgumentCaptor<Evento> captor = ArgumentCaptor.forClass(Evento.class);
        verify(eventoRepository).save(captor.capture());
        Evento evento = captor.getValue();

        assertEquals(Accion.BAJA_POSTULACION, evento.getAccion());
        assertEquals("No desea continuar", evento.getMotivoBaja());
        assertEquals(EstadoBandejaPostulacion.SIN_CONTACTO, evento.getEstadoBandejaAnterior());
        assertEquals(comentario, evento.getObservacion());
        assertEquals(2000, evento.getObservacion().length());
    }
}
