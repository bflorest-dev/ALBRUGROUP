package pe.albrugroup.lead_service.service;

import org.junit.jupiter.api.Test;
import pe.albrugroup.lead_service.entity.CalendarioFacturacionPostventa;
import pe.albrugroup.lead_service.entity.Proveedor;
import pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion;
import pe.albrugroup.lead_service.repository.ProveedorRepository;
import pe.albrugroup.lead_service.exception.BadRequestException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CiclosPostventaServiceTest {
    @Test
    void sugiereCiclo16ElDosDeDiciembreYNoMezclaProveedores() {
        var repo = mock(ProveedorRepository.class);
        var scope = mock(PostventaAsesorProveedorService.class);
        when(scope.resolverScopeActual()).thenReturn(new ProveedorScopeService.Scope(true,Set.of(2L),Set.of("CLARO")));
        when(repo.listarPorActivo(true)).thenReturn(List.of(
                Proveedor.builder().id(1L).nombre("WIN").tipoReglaFacturacion(TipoReglaFacturacion.WIN).build(),
                Proveedor.builder().id(2L).nombre("CLARO").tipoReglaFacturacion(TipoReglaFacturacion.CLARO).build()));
        var servicio = new CiclosPostventaService(repo,scope);
        var respuesta=servicio.listar(LocalDate.of(2026,12,2));
        assertThat(respuesta.proveedores()).hasSize(1);
        assertThat(respuesta.proveedores().get(0).cicloSugerido()).isEqualTo(16);
        assertThat(respuesta.proveedores().get(0).ciclos()).hasSize(19);
        assertThatThrownBy(() -> servicio.validarCiclo(2)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void sinAsignacionNoExponeCatalogos() {
        var repo=mock(ProveedorRepository.class);
        var scope=mock(PostventaAsesorProveedorService.class);
        when(scope.resolverScopeActual()).thenReturn(new ProveedorScopeService.Scope(true,Set.of(),Set.of()));
        assertThat(new CiclosPostventaService(repo,scope).listar(null).proveedores()).isEmpty();
        verifyNoInteractions(repo);
    }

    @Test
    void cicloExigeProveedorUnicoParaNoMezclarWinYClaro() {
        var repo=mock(ProveedorRepository.class);
        var scope=mock(PostventaAsesorProveedorService.class);
        when(scope.resolverScopeActual()).thenReturn(ProveedorScopeService.Scope.sinRestriccion());
        when(repo.listarPorActivo(true)).thenReturn(List.of(
                Proveedor.builder().id(1L).nombre("WIN").tipoReglaFacturacion(TipoReglaFacturacion.WIN).build(),
                Proveedor.builder().id(2L).nombre("CLARO").tipoReglaFacturacion(TipoReglaFacturacion.CLARO).build()));
        assertThatThrownBy(()->new CiclosPostventaService(repo,scope).validarCiclo(1))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Selecciona un proveedor");
    }

    @Test
    void ventanaNoConfundeMesRealDelLunesConNumeroDeRecibo() {
        var calendario=CalendarioFacturacionPostventa.builder().tipoReglaProveedor(TipoReglaFacturacion.CLARO)
                .fechaInstalacion(LocalDate.of(2028,4,11)).diaCorte(12).build();
        var ventana=CiclosPostventaService.ventana(calendario,LocalDate.of(2028,5,1));
        assertThat(ventana.numeroRecibo()).isEqualTo(1);
        assertThat(ventana.vencimiento()).isEqualTo(LocalDate.of(2028,5,1));
        assertThat(CiclosPostventaService.ventana(calendario,LocalDate.of(2028,5,2)).numeroRecibo()).isEqualTo(2);
    }
}
