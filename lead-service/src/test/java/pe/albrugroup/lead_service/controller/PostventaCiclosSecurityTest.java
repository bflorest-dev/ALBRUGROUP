package pe.albrugroup.lead_service.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pe.albrugroup.lead_service.security.JWTUtil;
import pe.albrugroup.lead_service.service.CiclosPostventaService;
import pe.albrugroup.lead_service.service.PostventaBandejaService;
import pe.albrugroup.lead_service.service.FacturacionPostventaService;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@SpringBootTest(properties={"spring.cache.type=simple","spring.flyway.enabled=false"})
class PostventaCiclosSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JWTUtil jwtUtil;
    @MockitoBean CiclosPostventaService ciclos;
    @MockitoBean PostventaBandejaService bandeja;
    @MockitoBean FacturacionPostventaService facturacion;

    @Test @WithMockUser(authorities="READ_LEADS_GTR")
    void otroPermisoNoAutorizaPostventa() throws Exception {
        mvc.perform(get("/postventa/ciclos")).andExpect(status().isForbidden());
        mvc.perform(get("/postventa/bandeja").param("ciclo","16")).andExpect(status().isForbidden());
        mvc.perform(get("/postventa/leads/71/periodos")).andExpect(status().isForbidden());
    }

    @Test @WithMockUser(username="postventa",authorities="READ_LEADS_POSTVENTA")
    void postventaPuedeConsultarCiclosYBandejaPeroNoEditarFactura() throws Exception {
        mvc.perform(get("/postventa/ciclos")).andExpect(status().isOk());
        mvc.perform(get("/postventa/bandeja").param("ciclo","16")).andExpect(status().isOk());
        mvc.perform(patch("/postventa/periodos/71/factura").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(username="administrador",authorities={"READ_LEADS_POSTVENTA","READ_POSTVENTA_FACTURACION","UPDATE_POSTVENTA_FACTURACION"})
    void administradorConAuthoritiesPuedeConsultarYConfirmarFactura() throws Exception {
        mvc.perform(get("/postventa/ciclos")).andExpect(status().isOk());
        mvc.perform(get("/postventa/leads/71/periodos")).andExpect(status().isOk());
        mvc.perform(patch("/postventa/periodos/71/factura").with(csrf()).contentType("application/json")
                .content("{\"fechaVencimientoConfirmado\":\"2027-01-20\"}"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles="ADMINISTRADOR")
    void nombreDeRolSinAuthorityNoEvitaElControlDelBackend() throws Exception {
        mvc.perform(get("/postventa/ciclos")).andExpect(status().isForbidden());
    }
}
