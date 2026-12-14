package pe.albrugroup.rrhh_service.entity.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CategoriaPersonalTest {

    @Test
    void clasificaPuestosAdministrativosComoEstructurales() {
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.ADMINISTRADOR))
                .isEqualTo(CategoriaPersonal.ESTRUCTURAL);
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.RRHH))
                .isEqualTo(CategoriaPersonal.ESTRUCTURAL);
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.CONTADOR))
                .isEqualTo(CategoriaPersonal.ESTRUCTURAL);
    }

    @Test
    void clasificaPuestosDeOperacionComoOperativos() {
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.ASESOR_VENTAS))
                .isEqualTo(CategoriaPersonal.OPERATIVO);
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.SUPERVISOR_BACKOFFICE))
                .isEqualTo(CategoriaPersonal.OPERATIVO);
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.OJT))
                .isEqualTo(CategoriaPersonal.OPERATIVO);
        assertThat(CategoriaPersonal.desdePuestoTrabajo(PuestoTrabajo.COMMUNITY_JUNIOR))
                .isEqualTo(CategoriaPersonal.OPERATIVO);
    }

    @Test
    void noInventaCategoriaCuandoNoExistePuestoLegado() {
        assertThat(CategoriaPersonal.desdePuestoTrabajo(null)).isNull();
    }

    @Test
    void mantenimientoNoTienePuestoLegadoAsociado() {
        // MANTENIMIENTO se envia siempre explicitamente; ningun PuestoTrabajo lo deriva.
        for (PuestoTrabajo puesto : PuestoTrabajo.values()) {
            assertThat(CategoriaPersonal.desdePuestoTrabajo(puesto))
                    .isNotEqualTo(CategoriaPersonal.MANTENIMIENTO);
        }
    }
}
