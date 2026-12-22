package pe.albrugroup.auth_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import pe.albrugroup.auth_service.entity.Rol;
import pe.albrugroup.auth_service.entity.Usuario;
import pe.albrugroup.auth_service.entity.request.RegistrarUsuarioRequest;
import pe.albrugroup.auth_service.repository.UsuarioRepository;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private SessionInvalidationService sessionInvalidationService;

    @InjectMocks private UsuarioService service;

    @Test
    void elPasoDeAccesoAvisaDelCambioDeDominioConElUsernameViejo() {
        when(usuarioRepository.findByUsername("F71083767V@albru.pe")).thenReturn(java.util.Optional.empty());
        when(usuarioRepository.existeUsernameMigradoPorDominio("F71083767V@albru.pe")).thenReturn(true);

        assertThatThrownBy(() -> service.getEstadoAcceso(" F71083767V@albru.pe "))
                .hasMessage(UsuarioService.MENSAJE_USERNAME_CAMBIO_DOMINIO);
    }

    @Test
    void elPasoDeAccesoConUnUsernameDesconocidoSigueSinRevelarNada() {
        when(usuarioRepository.findByUsername("nadie@albru.pe")).thenReturn(java.util.Optional.empty());
        when(usuarioRepository.existeUsernameMigradoPorDominio("nadie@albru.pe")).thenReturn(false);

        assertThatThrownBy(() -> service.getEstadoAcceso("nadie@albru.pe"))
                .hasMessage("Usuario no encontrado");
    }

    @Test
    void identidadNuevaSeCreaSinRolesConUsernameEstable() {
        when(usuarioRepository.findByEmpleadoId(15L)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.upsertUsuario(request(15L, "Nayeli", "Palacios", "70000001", "postventa@albru.pe", "albru.pe"));

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(captor.capture());
        Usuario creado = captor.getValue();
        assertThat(creado.getUsername()).isEqualTo("N70000001P@albru.pe");
        assertThat(creado.getRoles()).isEmpty();
        assertThat(creado.getRolPrincipal()).isNull();
        assertThat(creado.getFechaIngresoEmpleado()).isEqualTo(LocalDate.of(2026, 9, 7));
    }

    @Test
    void sincronizarIdentidadExistenteNoModificaRoles() {
        Rol principal = Rol.builder().id(1L).nombre("ASESOR_POSTVENTA").build();
        Rol secundario = Rol.builder().id(2L).nombre("ASESOR_BACKOFFICE").build();
        Usuario existente = Usuario.builder()
                .id(10L)
                .empleadoId(15L)
                .username("N70000001P@albru.pe")
                .email("anterior@albru.pe")
                .dni("70000001")
                .fechaIngresoEmpleado(LocalDate.of(2026, 9, 7))
                .activo(false)
                .roles(new LinkedHashSet<>(java.util.List.of(principal, secundario)))
                .rolPrincipal(principal)
                .build();
        when(usuarioRepository.findByEmpleadoId(15L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.save(existente)).thenReturn(existente);

        service.upsertUsuario(request(15L, "Nayeli", "Palacios", "70000001", "nuevo@albru.pe", null));

        assertThat(existente.getRoles()).containsExactlyInAnyOrder(principal, secundario);
        assertThat(existente.getRolPrincipal()).isSameAs(principal);
        assertThat(existente.getActivo()).isTrue();
        verify(refreshTokenService, never()).revokeActiveTokens(any());
    }

    @Test
    void segundoEmpleoDeLaMismaPersonaRecibeUsernameConElDominioDeSuEmpresaYPuedeCompartirEmail() {
        when(usuarioRepository.findByEmpleadoId(99L)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.upsertUsuario(request(99L, "Fabrizzio", "Veliz", "71083767", "personal@gmail.com", "lybtel.pe"));

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(captor.capture());
        assertThat(captor.getValue().getUsername()).isEqualTo("F71083767V@lybtel.pe");
    }

    @Test
    void crearSinDominioFalla() {
        when(usuarioRepository.findByEmpleadoId(99L)).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        service.upsertUsuario(request(99L, "Fabrizzio", "Veliz", "71083767", "p@gmail.com", null)))
                .hasMessageContaining("dominio");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void cambioDeDominioRegeneraElUsernameEInvalidaSesiones() {
        Usuario existente = Usuario.builder()
                .id(10L).empleadoId(15L).username("N70000001P@albru.pe").email("x@albru.pe").dni("70000001")
                .activo(true).roles(new LinkedHashSet<>()).build();
        when(usuarioRepository.findByEmpleadoId(15L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.save(existente)).thenReturn(existente);

        service.upsertUsuario(request(15L, "Nayeli", "Palacios", "70000001", "x@albru.pe", "runa.pe"));

        assertThat(existente.getUsername()).isEqualTo("N70000001P@runa.pe");
        verify(refreshTokenService).revokeActiveTokens(existente);
    }

    @Test
    void fechaDeIngresoCorregidaEnRrhhSeActualizaEInvalidaSesiones() {
        Usuario existente = Usuario.builder()
                .id(10L).empleadoId(15L).username("N70000001P@albru.pe").email("x@albru.pe").dni("70000001")
                .fechaIngresoEmpleado(LocalDate.of(2026, 12, 11))
                .activo(true).roles(new LinkedHashSet<>()).build();
        when(usuarioRepository.findByEmpleadoId(15L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.save(existente)).thenReturn(existente);

        // request() envia 2026-09-07: el contrato se corrigio hacia atras.
        service.upsertUsuario(request(15L, "Nayeli", "Palacios", "70000001", "x@albru.pe", null));

        assertThat(existente.getFechaIngresoEmpleado()).isEqualTo(LocalDate.of(2026, 9, 7));
        verify(refreshTokenService).revokeActiveTokens(existente);
    }

    private RegistrarUsuarioRequest request(Long empleadoId, String nombres, String apellidos, String dni, String email,
                                            String dominioUsuario) {
        return RegistrarUsuarioRequest.builder()
                .empleadoId(empleadoId)
                .nombres(nombres)
                .apellidos(apellidos)
                .dni(dni)
                .email(email)
                .fechaIngresoEmpleado(LocalDate.of(2026, 9, 7))
                .dominioUsuario(dominioUsuario)
                .build();
    }
}
