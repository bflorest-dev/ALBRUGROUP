package pe.albrugroup.lead_service.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pe.albrugroup.lead_service.security.JWTUtil;
import pe.albrugroup.lead_service.security.UserSession;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;
import java.util.HashSet;
import java.util.ArrayList;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

/** API real + PostgreSQL de la copia V108. Autenticación de prueba, servicios/repositorios reales. */
@EnabledIfEnvironmentVariable(named="PLAN71_JDBC_URL",matches=".*/plan71_test")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@SpringBootTest(properties={"spring.cache.type=simple","spring.flyway.enabled=true",
        "spring.flyway.locations=filesystem:src/main/resources/db/migration",
        "spring.jpa.hibernate.ddl-auto=none","spring.jpa.show-sql=false"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostventaCiclosPostgresTest {
    private static final String BASE=System.getenv("PLAN71_JDBC_URL");
    private static String url;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DataSource datasource;
    @MockitoBean JWTUtil jwtUtil;
    private long claro;
    private long win;

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry p) throws Exception {
        String admin=BASE.substring(0,BASE.lastIndexOf('/')+1)+"postgres";
        url=BASE.substring(0,BASE.lastIndexOf('/')+1)+"plan71_api";
        try(var c=DriverManager.getConnection(admin,"postgres","postgres");var s=c.createStatement()) {
            s.execute("CREATE DATABASE plan71_api TEMPLATE plan71_test");
        }
        p.add("spring.datasource.url",()->url);
        p.add("spring.datasource.username",()->"postgres");
        p.add("spring.datasource.password",()->"postgres");
        p.add("spring.datasource.driver-class-name",()->"org.postgresql.Driver");
    }

    @BeforeAll
    void asignacionAislada() throws Exception {
        claro=numero("SELECT id FROM proveedor WHERE tipo_regla_facturacion='CLARO' LIMIT 1");
        win=numero("SELECT id FROM proveedor WHERE tipo_regla_facturacion='WIN' LIMIT 1");
        try(var c=datasource.getConnection();var s=c.createStatement()) {
            s.executeUpdate("INSERT INTO usuario_proveedor(id_empleado,id_proveedor,ambito,activo) VALUES(710000071,"+claro+",'POSTVENTA',true)");
        }
    }

    @Test
    void catalogoSugerenciaYPaginacionCoincidenConLaBase() throws Exception {
        var catalogo=leer("/postventa/ciclos?fechaGestion=2026-12-02",admin(),claro);
        assertThat(catalogo.path("proveedores")).hasSize(1);
        assertThat(catalogo.at("/proveedores/0/cicloSugerido").asInt()).isEqualTo(16);
        assertThat(catalogo.at("/proveedores/0/ciclos")).hasSize(19);
        long esperado=numero("SELECT COUNT(*) FROM calendario_facturacion_postventa c JOIN lead l ON l.id=c.id_lead WHERE c.tipo_regla_proveedor='CLARO' AND c.dia_corte=16 AND c.activo=true AND l.etapa='POSTVENTA'");
        var a=leer("/postventa/bandeja?ciclo=16&pageSize=3&fechaGestion=2027-01-02",admin(),claro);
        var b=leer("/postventa/bandeja?ciclo=16&pageSize=3&pageNumber=1&fechaGestion=2027-01-02",admin(),claro);
        assertThat(a.path("totalElements").asLong()).isEqualTo(esperado);
        assertThat(b.path("totalElements").asLong()).isEqualTo(esperado);
        var ids=new HashSet<Long>();
        for(var pagina:List.of(a,b)) for(var fila:pagina.path("content")) {
            assertThat(fila.path("ciclo").asInt()).isEqualTo(16);
            assertThat(fila.path("proveedor").asText()).isEqualTo("CLARO");
            assertThat(fila.path("fechaVencimientoGestion").asText()).isEqualTo("2027-01-04");
            assertThat(ids.add(fila.path("idLead").asLong())).isTrue();
        }
    }

    @Test
    void todosLosCiclosCubrenLaBandejaSinPerderCohortes() throws Exception {
        long total=0;
        var catalogo=leer("/postventa/ciclos",postventa(),claro);
        for(var ciclo:catalogo.at("/proveedores/0/ciclos")) {
            total+=leer("/postventa/bandeja?pageSize=1&ciclo="+ciclo.path("ciclo").asInt(),postventa(),claro)
                    .path("totalElements").asLong();
        }
        assertThat(total).isEqualTo(numero("SELECT COUNT(*) FROM calendario_facturacion_postventa c JOIN lead l ON l.id=c.id_lead WHERE c.tipo_regla_proveedor='CLARO' AND c.activo=true AND l.etapa='POSTVENTA'"));
        var winCatalogo=leer("/postventa/ciclos",admin(),win);
        assertThat(winCatalogo.at("/proveedores/0/ciclos")).hasSize(2);
        assertThat(winCatalogo.at("/proveedores/0/cicloSugerido").isNull()).isTrue();
    }

    @Test
    void scopeResisteProveedorAjenoYFechasManualesPersisten() throws Exception {
        assertThat(leer("/postventa/ciclos",postventa(),win).path("proveedores")).isEmpty();
        assertThat(leer("/postventa/bandeja",postventa(),win).path("totalElements").asLong()).isZero();
        long ajeno=numero("SELECT c.id_lead FROM calendario_facturacion_postventa c WHERE tipo_regla_proveedor='WIN' LIMIT 1");
        mvc.perform(get("/postventa/leads/"+ajeno+"/periodos").with(postventa()).header("X-Proveedor-Id",claro)).andExpect(status().isForbidden());
        long periodo=numero("SELECT p.id FROM periodo_facturacion_postventa p JOIN calendario_facturacion_postventa c ON c.id=p.id_calendario_facturacion WHERE c.tipo_regla_proveedor='CLARO' AND p.estado='ABIERTO' ORDER BY p.id DESC LIMIT 1");
        mvc.perform(patch("/postventa/periodos/"+periodo+"/factura").with(postventa()).with(csrf())
                .header("X-Proveedor-Id",claro).contentType("application/json")
                .content("{\"fechaVencimientoConfirmado\":\"2029-01-20\"}"))
                .andExpect(status().isOk());
        assertThat(leer("/postventa/periodos/"+periodo,postventa(),claro).path("fechaVencimientoConfirmado").asText())
                .isEqualTo("2029-01-20");
        mvc.perform(get("/postventa/bandeja?ciclo=2").with(postventa()).header("X-Proveedor-Id",claro)).andExpect(status().isBadRequest());
    }

    @Test
    void metricasClaroEjecutanQueryYCountConLaMismaRegla() throws Exception {
        var gestion=leer("/postventa/facturacion/gestion-mensual?proveedor=CLARO&mesGestion=2026-12-01",admin(),claro);
        long total=0;
        for(var fila:gestion.path("filas")) total+=fila.path("total").asLong();
        var detalle=leer("/postventa/facturacion/detalle-metrica?modo=MENSUAL&proveedor=CLARO&mesReferencia=2026-12-01&categoria=TOTAL&pageSize=1",admin(),claro);
        assertThat(detalle.path("totalElements").asLong()).isEqualTo(total);
        var cohorte=leer("/postventa/facturacion/gestion-por-cohorte?proveedor=CLARO&mesCohorte=2026-11-01",admin(),claro);
        assertThat(cohorte.at("/ventanaDecision/multiplesVencimientos").asBoolean()).isTrue();
    }

    private JsonNode leer(String path,RequestPostProcessor identidad,long proveedor) throws Exception {
        String body=mvc.perform(get(path).with(identidad).header("X-Proveedor-Id",proveedor))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    @Test
    void gruposGlobalesYSemaforosConcuerdanConTodasLasFilas() throws Exception {
        for (long proveedor : new long[]{claro,win}) {
            var filas=new ArrayList<JsonNode>();
            var primera=leer("/postventa/bandeja?agruparPorRecibo=true&pageSize=100",admin(),proveedor);
            primera.path("content").forEach(filas::add);
            for(int pagina=1;pagina<primera.path("totalPages").asInt();pagina++) {
                leer("/postventa/bandeja?agruparPorRecibo=true&pageSize=100&pageNumber="+pagina,admin(),proveedor)
                        .path("content").forEach(filas::add);
            }
            assertThat(filas).hasSize(primera.path("totalElements").asInt());
            int anterior=0;
            for(var fila:filas) {
                int recibo=fila.path("numeroReciboGestion").asInt();
                assertThat(recibo).isGreaterThanOrEqualTo(anterior);
                anterior=recibo;
            }
            for(String estado:List.of("ACTIVO","SUSPENDIDO","BAJA")) {
                comprobarSemaforos(filas,proveedor,estado,null);
                for(String pago:List.of("POR_EMITIR","PENDIENTE_PAGO","VENCIDA","PAGADA")) {
                    comprobarSemaforos(filas,proveedor,estado,pago);
                }
            }
            for(String pago:List.of("POR_EMITIR","PENDIENTE_PAGO","VENCIDA","PAGADA")) {
                comprobarSemaforos(filas,proveedor,null,pago);
            }
            var multiple=leer("/postventa/bandeja?agruparPorRecibo=true&pageSize=1&estadoCliente=ACTIVO&estadoCliente=SUSPENDIDO&estadoPago=VENCIDA&estadoPago=PENDIENTE_PAGO",admin(),proveedor);
            long esperado=filas.stream().filter(f->List.of("ACTIVO","SUSPENDIDO").contains(f.path("estadoCliente").asText())
                    && List.of("VENCIDA","PENDIENTE_PAGO").contains(f.path("estadoPago").asText())).count();
            assertThat(multiple.path("totalElements").asLong()).isEqualTo(esperado);
        }
    }

    private void comprobarSemaforos(List<JsonNode> filas,long proveedor,String estado,String pago) throws Exception {
        comprobarSemaforos(filas,proveedor,estado,pago,"");
    }

    private void comprobarSemaforos(List<JsonNode> filas,long proveedor,String estado,String pago,String filtro) throws Exception {
        String path="/postventa/bandeja?agruparPorRecibo=true&pageSize=100"
                +filtro
                +(estado==null?"":"&estadoCliente="+estado)+(pago==null?"":"&estadoPago="+pago);
        long esperado=filas.stream().filter(f->(estado==null||f.path("estadoCliente").asText().equals(estado))
                && (pago==null||f.path("estadoPago").asText().equals(pago))).count();
        var pagina=leer(path,admin(),proveedor);
        assertThat(pagina.path("totalElements").asLong()).as("proveedor %s, estado %s, pago %s",proveedor,estado,pago).isEqualTo(esperado);
        for(var fila:pagina.path("content")) {
            if(estado!=null)assertThat(fila.path("estadoCliente").asText()).isEqualTo(estado);
            if(pago!=null)assertThat(fila.path("estadoPago").asText()).isEqualTo(pago);
        }
    }

    @Test
    void cortesSoloWinConservanTotalesYSemaforos() throws Exception {
        assertThat(leer("/postventa/cortes",admin(),claro)).isEmpty();
        var cortes=leer("/postventa/cortes",admin(),win);
        assertThat(cortes).isNotEmpty();
        for(var corte:cortes) {
            String mes=corte.path("mesCorteBase").asText();
            int numero=corte.path("numeroCorteBase").asInt();
            long esperado=numero("SELECT COUNT(*) FROM calendario_facturacion_postventa c JOIN lead l ON l.id=c.id_lead WHERE c.tipo_regla_proveedor='WIN' AND c.activo=true AND l.etapa='POSTVENTA' AND c.mes_corte_base=DATE '"+mes+"' AND c.numero_corte_base="+numero);
            var pagina=leer("/postventa/bandeja?mesCorteBase="+mes+"&numeroCorteBase="+numero+"&pageSize=1",admin(),win);
            assertThat(pagina.path("totalElements").asLong()).isEqualTo(esperado);
        }
        String filtro="&mesCorteBase="+cortes.get(0).path("mesCorteBase").asText()+"&numeroCorteBase="+cortes.get(0).path("numeroCorteBase").asInt();
        var filas=new ArrayList<JsonNode>();
        var primera=leer("/postventa/bandeja?agruparPorRecibo=true&pageSize=100"+filtro,admin(),win);
        primera.path("content").forEach(filas::add);
        for(int n=1;n<primera.path("totalPages").asInt();n++)
            leer("/postventa/bandeja?agruparPorRecibo=true&pageSize=100&pageNumber="+n+filtro,admin(),win).path("content").forEach(filas::add);
        for(String estado:List.of("ACTIVO","SUSPENDIDO","BAJA")) {
            comprobarSemaforos(filas,win,estado,null,filtro);
            for(String pago:List.of("POR_EMITIR","PENDIENTE_PAGO","VENCIDA","PAGADA"))
                comprobarSemaforos(filas,win,estado,pago,filtro);
        }
        for(String pago:List.of("POR_EMITIR","PENDIENTE_PAGO","VENCIDA","PAGADA"))
            comprobarSemaforos(filas,win,null,pago,filtro);
        for(String invalido:List.of("?mesCorteBase=2026-12-01", "?numeroCorteBase=1", "?mesCorteBase=2026-12-02&numeroCorteBase=1", "?mesCorteBase=2026-12-01&numeroCorteBase=3"))
            mvc.perform(get("/postventa/bandeja"+invalido).with(admin()).header("X-Proveedor-Id",win)).andExpect(status().isBadRequest());
        mvc.perform(get("/postventa/bandeja?mesCorteBase=2026-12-01&numeroCorteBase=1").with(admin()).header("X-Proveedor-Id",claro)).andExpect(status().isBadRequest());
        long buscado=numero("SELECT c.id_lead FROM calendario_facturacion_postventa c JOIN lead l ON l.id=c.id_lead WHERE c.tipo_regla_proveedor='WIN' AND c.activo=true AND l.etapa='POSTVENTA' ORDER BY c.fecha_instalacion DESC LIMIT 1");
        String documento;
        try(var c=datasource.getConnection();var s=c.createStatement();var rs=s.executeQuery("SELECT dp.numero_documento_titular_servicio FROM datos_preventa dp JOIN lead l ON l.id_datos_preventa=dp.id WHERE l.id="+buscado)) { rs.next(); documento=rs.getString(1); }
        var busqueda=leer("/postventa/bandeja?mesCorteBase=2000-01-01&numeroCorteBase=1&buscar="+documento,admin(),win);
        assertThat(busqueda.path("totalElements").asLong()).isGreaterThan(0);
    }

    private long numero(String sql) throws Exception {
        try(var c=datasource.getConnection();var s=c.createStatement();var r=s.executeQuery(sql)) {r.next();return r.getLong(1);}
    }

    private static RequestPostProcessor admin() {return identidad("ADMINISTRADOR",1L,true);}
    private static RequestPostProcessor postventa() {return identidad("ASESOR_POSTVENTA",710000071L,false);}
    private static RequestPostProcessor identidad(String rol,long empleado,boolean global) {
        var permisos=new ArrayList<>(List.of("READ_LEADS_POSTVENTA","READ_POSTVENTA_FACTURACION","UPDATE_POSTVENTA_FACTURACION","READ_POSTVENTA_GESTION_MENSUAL"));
        if(global)permisos.add("VER_TODOS_LOS_EQUIPOS");
        var usuario=new UserSession("plan71",empleado,"Prueba plan 71",LocalDate.of(2026,1,1),List.of(rol),permisos,List.of());
        return authentication(new UsernamePasswordAuthenticationToken(usuario,null,permisos.stream().map(SimpleGrantedAuthority::new).toList()));
    }

    @AfterAll
    void cerrarBaseAislada() throws Exception {
        if(datasource instanceof HikariDataSource pool)pool.close();
        if(url!=null && url.endsWith("/plan71_api")) {
            String admin=BASE.substring(0,BASE.lastIndexOf('/')+1)+"postgres";
            try(var c=DriverManager.getConnection(admin,"postgres","postgres");var s=c.createStatement()) {
                s.execute("DROP DATABASE plan71_api WITH (FORCE)");
            }
        }
    }
}
