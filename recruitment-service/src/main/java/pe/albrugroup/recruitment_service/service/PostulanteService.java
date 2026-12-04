package pe.albrugroup.recruitment_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.recruitment_service.entity.Postulante;
import pe.albrugroup.recruitment_service.entity.enums.Documento;
import pe.albrugroup.recruitment_service.entity.request.ActualizarDatosPostulanteRequest;
import pe.albrugroup.recruitment_service.entity.request.PostulanteRequest;
import pe.albrugroup.recruitment_service.exception.BadRequestException;
import pe.albrugroup.recruitment_service.exception.ConflictException;
import pe.albrugroup.recruitment_service.exception.ForbiddenException;
import pe.albrugroup.recruitment_service.repository.PostulanteRepository;
import pe.albrugroup.recruitment_service.service.mapper.PostulacionMapper;

import java.util.Objects;

@Service
@Transactional
@RequiredArgsConstructor
public class PostulanteService {

    private final PostulanteRepository postulanteRepository;
    private final PostulacionMapper postulacionMapper;

    public Postulante crearOActualizar(PostulanteRequest request) {
        String documento = normalizarTexto(request.getDocumento());
        String celular = normalizarTexto(request.getCelular());
        String numeroExclusivoLlamadas = normalizarTexto(request.getNumeroExclusivoLlamadas());
        validarDocumento(request.getTipoDocumento(), documento);
        validarTelefono(celular, true, "Celular");
        validarTelefono(numeroExclusivoLlamadas, false, "Número exclusivo de llamadas");

        Postulante postulante = postulanteRepository.findByTipoDocumentoAndDocumento(
                        request.getTipoDocumento(),
                        documento
                )
                .orElseGet(() -> {
                    Postulante nuevoPostulante = postulacionMapper.toEntity(request);
                    nuevoPostulante.setEsListaNegra(Boolean.FALSE);
                    return nuevoPostulante;
                });

        String usuarioMeta = normalizarUsuarioMeta(request.getUsuarioMeta());
        validarUsuarioMetaDisponible(usuarioMeta, postulante.getId());

        postulante.setNombres(request.getNombres());
        postulante.setApellidos(request.getApellidos());
        postulante.setTipoDocumento(request.getTipoDocumento());
        postulante.setDocumento(documento);
        postulante.setCelular(celular);
        if (numeroExclusivoLlamadas != null) {
            postulante.setNumeroExclusivoLlamadas(numeroExclusivoLlamadas);
        }
        if (usuarioMeta != null) {
            postulante.setUsuarioMeta(usuarioMeta);
        }
        postulante.setFechaNacimiento(request.getFechaNacimiento());
        if (postulante.getEsListaNegra() == null) {
            postulante.setEsListaNegra(Boolean.FALSE);
        }

        return postulanteRepository.save(postulante);
    }

    public Postulante crearDesdeUsuarioMeta(String usuarioMeta) {
        String normalizado = normalizarUsuarioMeta(usuarioMeta);
        if (normalizado == null) {
            throw new BadRequestException("El usuario Meta es obligatorio");
        }
        validarUsuarioMetaDisponible(normalizado, null);

        return postulanteRepository.save(Postulante.builder()
                .usuarioMeta(normalizado)
                .esListaNegra(Boolean.FALSE)
                .build());
    }

    public Postulante actualizarDatos(Postulante postulante, ActualizarDatosPostulanteRequest request) {
        return actualizarDatos(postulante, request, false);
    }

    public Postulante actualizarDatos(
            Postulante postulante,
            ActualizarDatosPostulanteRequest request,
            boolean soloCompletarCamposVacios
    ) {
        String usuarioMeta = normalizarUsuarioMeta(request.getUsuarioMeta());
        String documento = normalizarTexto(request.getDocumento());
        Documento tipoDocumento = request.getTipoDocumento();

        if ((tipoDocumento == null) != (documento == null)) {
            throw new BadRequestException("Tipo y número de documento deben enviarse juntos");
        }

        validarDocumento(tipoDocumento, documento);
        validarTelefono(normalizarTexto(request.getCelular()), false, "Celular");
        validarTelefono(normalizarTexto(request.getNumeroExclusivoLlamadas()), false, "Número exclusivo de llamadas");

        validarUsuarioMetaDisponible(usuarioMeta, postulante.getId());
        if (tipoDocumento != null && postulanteRepository.findByTipoDocumentoAndDocumento(tipoDocumento, documento)
                .filter(otro -> !otro.getId().equals(postulante.getId()))
                .isPresent()) {
            throw new ConflictException("Ya existe un postulante con el tipo y número de documento indicado");
        }

        if (soloCompletarCamposVacios) {
            validarCampoNoEditable("nombres", postulante.getNombres(), request.getNombres());
            validarCampoNoEditable("apellidos", postulante.getApellidos(), request.getApellidos());
            validarCampoNoEditable("documento", postulante.getDocumento(), documento);
            validarCampoNoEditable("celular", postulante.getCelular(), request.getCelular());
            validarCampoNoEditable("número exclusivo de llamadas", postulante.getNumeroExclusivoLlamadas(), request.getNumeroExclusivoLlamadas());
            validarCampoNoEditable("usuario Meta", postulante.getUsuarioMeta(), usuarioMeta);
            if (postulante.getTipoDocumento() != null && !Objects.equals(postulante.getTipoDocumento(), tipoDocumento)) {
                throw new ForbiddenException("El campo tipo de documento ya está registrado y no se puede modificar");
            }
            if (postulante.getFechaNacimiento() != null && !Objects.equals(postulante.getFechaNacimiento(), request.getFechaNacimiento())) {
                throw new ForbiddenException("El campo fecha de nacimiento ya está registrado y no se puede modificar");
            }

            postulante.setNombres(completarSiVacio(postulante.getNombres(), request.getNombres()));
            postulante.setApellidos(completarSiVacio(postulante.getApellidos(), request.getApellidos()));
            postulante.setTipoDocumento(postulante.getTipoDocumento() == null ? tipoDocumento : postulante.getTipoDocumento());
            postulante.setDocumento(completarSiVacio(postulante.getDocumento(), documento));
            postulante.setCelular(completarSiVacio(postulante.getCelular(), request.getCelular()));
            postulante.setNumeroExclusivoLlamadas(postulante.getNumeroExclusivoLlamadas() == null
                    ? normalizarTexto(request.getNumeroExclusivoLlamadas())
                    : postulante.getNumeroExclusivoLlamadas());
            postulante.setUsuarioMeta(postulante.getUsuarioMeta() == null ? usuarioMeta : postulante.getUsuarioMeta());
            postulante.setFechaNacimiento(postulante.getFechaNacimiento() == null
                    ? request.getFechaNacimiento()
                    : postulante.getFechaNacimiento());
        } else {
            postulante.setNombres(normalizarTexto(request.getNombres()));
            postulante.setApellidos(normalizarTexto(request.getApellidos()));
            postulante.setTipoDocumento(tipoDocumento);
            postulante.setDocumento(documento);
            postulante.setCelular(normalizarTexto(request.getCelular()));
            postulante.setNumeroExclusivoLlamadas(normalizarTexto(request.getNumeroExclusivoLlamadas()));
            postulante.setUsuarioMeta(usuarioMeta);
            postulante.setFechaNacimiento(request.getFechaNacimiento());
        }
        if (postulante.getEsListaNegra() == null) {
            postulante.setEsListaNegra(Boolean.FALSE);
        }

        return postulanteRepository.save(postulante);
    }

    private void validarCampoNoEditable(String nombre, String actual, String solicitado) {
        String valorActual = normalizarTexto(actual);
        String valorSolicitado = normalizarTexto(solicitado);
        if (valorActual != null && !Objects.equals(valorActual, valorSolicitado)) {
            throw new ForbiddenException("El campo " + nombre + " ya está registrado y no se puede modificar");
        }
    }

    private String completarSiVacio(String actual, String solicitado) {
        String valorActual = normalizarTexto(actual);
        return valorActual == null ? normalizarTexto(solicitado) : valorActual;
    }

    public Postulante actualizarNumeroExclusivoLlamadas(Postulante postulante, String numero) {
        String normalizado = normalizarTexto(numero);
        validarTelefono(normalizado, false, "Número exclusivo de llamadas");
        postulante.setNumeroExclusivoLlamadas(normalizado);
        return postulanteRepository.save(postulante);
    }

    public static String normalizarUsuarioMeta(String usuarioMeta) {
        if (usuarioMeta == null) {
            return null;
        }
        String normalizado = usuarioMeta.trim().replaceFirst("^@+", "").trim();
        if (normalizado.isBlank()) {
            return null;
        }
        if (normalizado.length() > 80 || !normalizado.matches("[A-Za-z0-9._-]+")) {
            throw new BadRequestException("El usuario Meta solo puede contener letras, números, puntos, guiones o guion bajo");
        }
        return normalizado;
    }

    private void validarUsuarioMetaDisponible(String usuarioMeta, Long idPostulanteActual) {
        if (usuarioMeta == null) {
            return;
        }
        boolean existe = idPostulanteActual == null
                ? postulanteRepository.findByUsuarioMetaIgnoreCase(usuarioMeta).isPresent()
                : postulanteRepository.existsByUsuarioMetaIgnoreCaseAndIdNot(usuarioMeta, idPostulanteActual);
        if (existe) {
            throw new ConflictException("Ya existe un postulante con el usuario Meta indicado");
        }
    }

    private void validarDocumento(Documento tipoDocumento, String documento) {
        if (tipoDocumento == null || documento == null) {
            return;
        }
        boolean valido = tipoDocumento == Documento.DNI
                ? documento.matches("\\d{8}")
                : documento.matches("\\d{6,12}");
        if (!valido) {
            throw new BadRequestException(tipoDocumento == Documento.DNI
                    ? "El DNI debe tener exactamente 8 dígitos"
                    : "El CE debe tener entre 6 y 12 dígitos");
        }
    }

    private void validarTelefono(String telefono, boolean requerido, String etiqueta) {
        if (telefono == null) {
            if (requerido) {
                throw new BadRequestException(etiqueta + " es obligatorio");
            }
            return;
        }
        if (!telefono.matches("9\\d{8}")) {
            throw new BadRequestException(etiqueta + " debe tener 9 dígitos y comenzar en 9");
        }
    }

    private String normalizarTexto(String valor) {
        if (valor == null) {
            return null;
        }
        String normalizado = valor.trim();
        return normalizado.isBlank() ? null : normalizado;
    }
}
