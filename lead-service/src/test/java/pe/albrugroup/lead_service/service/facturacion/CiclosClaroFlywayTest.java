package pe.albrugroup.lead_service.service.facturacion;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

/** Ejecutar en red Docker con PLAN71_JDBC_URL apuntando a la copia V108 plan71_test.
 * Cada caso crea y elimina solamente una base plan71_case_* aislada del trabajo. */
@EnabledIfEnvironmentVariable(named = "PLAN71_JDBC_URL", matches = ".*/plan71_test")
class CiclosClaroFlywayTest {
    private static final String BASE_URL = System.getenv("PLAN71_JDBC_URL");
    private static final String OBJETIVO = """
        FROM calendario_facturacion_postventa c JOIN lead l ON l.id=c.id_lead
        WHERE c.tipo_regla_proveedor='CLARO' AND l.etapa IN ('POSTVENTA','COBRANZA')
        """;

    @Test
    void migraTodaLaCopiaYNuevosRegistrosPreservandoPagosYEdicionesPosteriores() throws Exception {
        conBase("success", url -> {
            long nuevo;
            try (var c=conexion(url); var s=c.createStatement()) {
                var r=s.executeQuery("""
                    INSERT INTO lead(prefijo,lead,etapa,id_proveedor,id_proveedor_origen,nombre_proveedor_snapshot,id_origen)
                    SELECT '+51','999000071','POSTVENTA',l.id_proveedor,l.id_proveedor_origen,'CLARO',l.id_origen
                    """ + OBJETIVO + " LIMIT 1 RETURNING id");
                r.next(); nuevo=r.getLong(1); r.close();
                r=s.executeQuery("""
                    INSERT INTO calendario_facturacion_postventa(id_lead,fecha_instalacion,tipo_regla_proveedor,proveedor_snapshot,activo)
                    VALUES (%d,DATE '2028-02-11','CLARO','CLARO',true) RETURNING id
                    """.formatted(nuevo));
                r.next(); long calendario=r.getLong(1); r.close();
                s.executeUpdate("""
                    INSERT INTO periodo_facturacion_postventa(id_lead,id_calendario_facturacion,numero_periodo,estado)
                    VALUES (%d,%d,1,'ABIERTO'),(%d,%d,13,'ABIERTO')
                    """.formatted(nuevo,calendario,nuevo,calendario));
            }
            Map<Long,String> pagos=filas(url,"SELECT id,to_jsonb(p)::text FROM pago_postventa p");
            Map<Long,String> win=filas(url,"SELECT c.id,to_jsonb(c)::text FROM calendario_facturacion_postventa c WHERE tipo_regla_proveedor='WIN'");
            Map<Long,String> confirmados=filas(url,"SELECT p.id,p.fecha_vencimiento_confirmado::text FROM periodo_facturacion_postventa p");
            Map<Long,String> emisiones=filas(url,"SELECT p.id,p.fecha_emision_confirmada::text FROM periodo_facturacion_postventa p");
            assertThat(flyway(url).migrate().migrationsExecuted).isEqualTo(1);
            assertThat(filas(url,"SELECT id,to_jsonb(p)::text FROM pago_postventa p")).isEqualTo(pagos);
            assertThat(filas(url,"SELECT c.id,to_jsonb(c)::text FROM calendario_facturacion_postventa c WHERE tipo_regla_proveedor='WIN'")).isEqualTo(win);
            try(var c=conexion(url); var s=c.createStatement(); var r=s.executeQuery("""
                SELECT p.id,c.fecha_instalacion,c.dia_corte,c.dia_emision_estimado,l.dia_corte_facturacion,
                       p.numero_periodo,p.fecha_emision_estimada,p.fecha_vencimiento_estimado,p.fecha_vencimiento_confirmado,p.fecha_emision_confirmada
                FROM periodo_facturacion_postventa p JOIN calendario_facturacion_postventa c ON c.id=p.id_calendario_facturacion
                JOIN lead l ON l.id=c.id_lead
                WHERE c.tipo_regla_proveedor='CLARO' AND l.etapa IN ('POSTVENTA','COBRANZA')
                """)) {
                int cantidad=0;
                while(r.next()) {
                    LocalDate instalacion=r.getObject(2,LocalDate.class);
                    int ciclo=MatrizCiclosClaro.desdeInstalacion(instalacion).ciclo();
                    assertThat(r.getInt(3)).isEqualTo(ciclo);
                    assertThat(r.getInt(4)).isEqualTo(ciclo);
                    assertThat(r.getInt(5)).isEqualTo(ciclo);
                    assertThat(r.getObject(7,LocalDate.class)).isEqualTo(MatrizCiclosClaro.emision(instalacion,r.getInt(6)));
                    LocalDate esperado=MatrizCiclosClaro.vencimiento(instalacion,r.getInt(6));
                    assertThat(r.getObject(8,LocalDate.class)).isEqualTo(esperado);
                    assertThat(r.getObject(9,LocalDate.class)).isEqualTo(confirmados.get(r.getLong(1))==null ? null : esperado);
                    assertThat(r.getObject(10,LocalDate.class)).isEqualTo(emisiones.get(r.getLong(1))==null ? null : MatrizCiclosClaro.emision(instalacion,r.getInt(6)));
                    cantidad++;
                }
                assertThat(cantidad).isGreaterThan(3000);
            }
            try(var c=conexion(url); var s=c.createStatement()) {
                var r=s.executeQuery("SELECT fecha_vencimiento_estimado FROM periodo_facturacion_postventa WHERE id_lead="+nuevo+" AND numero_periodo=1");
                r.next(); assertThat(r.getObject(1,LocalDate.class)).isEqualTo(LocalDate.of(2028,2,29)); r.close();
                s.executeUpdate("UPDATE periodo_facturacion_postventa SET fecha_vencimiento_confirmado=DATE '2028-03-10' WHERE id_lead="+nuevo+" AND numero_periodo=1");
            }
            assertThat(flyway(url).migrate().migrationsExecuted).isZero();
            try(var c=conexion(url); var s=c.createStatement(); var r=s.executeQuery("SELECT fecha_vencimiento_confirmado FROM periodo_facturacion_postventa WHERE id_lead="+nuevo+" AND numero_periodo=1")) {
                r.next(); assertThat(r.getObject(1,LocalDate.class)).isEqualTo(LocalDate.of(2028,3,10));
            }
        });
    }

    @Test
    void recuperaInstalacionNulaDesdeEvento() throws Exception {
        conBase("recover", url -> {
            try(var c=conexion(url);var s=c.createStatement()) {
                s.executeUpdate("UPDATE calendario_facturacion_postventa SET fecha_instalacion=NULL WHERE id_lead="+leadValido(s));
            }
            assertThat(flyway(url).migrate().migrationsExecuted).isEqualTo(1);
        });
    }

    @ParameterizedTest
    @CsvSource({"missing_calendar","missing_date","discrepancy","manual_cut","invalid_period","provider","foreign_period"})
    void abortaSinAplicarCambiosAnteDatosAmbiguos(String caso) throws Exception {
        conBase(caso,url -> {
            try(var c=conexion(url);var s=c.createStatement()) {
                long lead=leadValido(s);
                switch(caso) {
                    case "missing_calendar" -> s.executeUpdate("""
                        INSERT INTO lead(prefijo,lead,etapa,id_proveedor,nombre_proveedor_snapshot,id_origen)
                        SELECT '+51','999000072','POSTVENTA',id_proveedor,'CLARO',id_origen FROM lead WHERE id=
                        """+lead);
                    case "missing_date" -> {
                        s.executeUpdate("UPDATE calendario_facturacion_postventa SET fecha_instalacion=NULL WHERE id_lead="+lead);
                        s.executeUpdate("UPDATE evento SET fecha_instalacion=NULL WHERE id_lead="+lead);
                    }
                    case "discrepancy" -> s.executeUpdate("UPDATE calendario_facturacion_postventa SET fecha_instalacion=fecha_instalacion+1 WHERE id_lead="+lead);
                    case "manual_cut" -> s.executeUpdate("UPDATE calendario_facturacion_postventa SET corte_corregido=true WHERE id_lead="+lead);
                    case "invalid_period" -> s.executeUpdate("UPDATE periodo_facturacion_postventa SET numero_periodo=NULL WHERE id_lead="+lead+" AND numero_periodo=1");
                    case "provider" -> s.executeUpdate("UPDATE lead SET id_proveedor=(SELECT id FROM proveedor WHERE tipo_regla_facturacion='WIN' LIMIT 1) WHERE id="+lead);
                    case "foreign_period" -> s.executeUpdate("UPDATE periodo_facturacion_postventa SET id_lead=(SELECT id FROM lead WHERE id<>"+lead+" ORDER BY id LIMIT 1),numero_periodo=710071 WHERE id_lead="+lead+" AND numero_periodo=1");
                    default -> throw new IllegalArgumentException(caso);
                }
            }
            Map<Long,String> antes=filas(url,"SELECT id,to_jsonb(c)::text FROM calendario_facturacion_postventa c");
            assertThatThrownBy(() -> flyway(url).migrate()).isInstanceOf(FlywayException.class).hasStackTraceContaining("P71:");
            assertThat(filas(url,"SELECT id,to_jsonb(c)::text FROM calendario_facturacion_postventa c")).isEqualTo(antes);
            assertThat(filas(url,"SELECT installed_rank,version FROM flyway_schema_history WHERE version='109'")).isEmpty();
        });
    }

    private static long leadValido(Statement s) throws Exception {
        try(var r=s.executeQuery("""
            SELECT l.id FROM lead l JOIN calendario_facturacion_postventa c ON c.id_lead=l.id
            WHERE l.etapa IN ('POSTVENTA','COBRANZA') AND c.tipo_regla_proveedor='CLARO'
              AND l.id NOT IN (30025,28349,31523,30956,29784)
              AND EXISTS (SELECT 1 FROM evento e WHERE e.id_lead=l.id AND e.accion='TIPIFICACION'
                AND e.etapa='VENTA' AND e.tipificacion='INSTALADO' AND e.fecha_instalacion=c.fecha_instalacion)
            ORDER BY l.id LIMIT 1
            """)) { r.next();return r.getLong(1); }
    }

    private static Flyway flyway(String url) {
        return Flyway.configure().dataSource(url,"postgres","postgres")
                .locations("filesystem:src/main/resources/db/migration").target("109").load();
    }

    private static Connection conexion(String url) throws Exception {
        return DriverManager.getConnection(url,"postgres","postgres");
    }

    private static Map<Long,String> filas(String url,String sql) throws Exception {
        Map<Long,String> datos=new HashMap<>();
        try(var c=conexion(url);var s=c.createStatement();var r=s.executeQuery(sql)) {
            while(r.next())datos.put(r.getLong(1),r.getString(2));
        }
        return datos;
    }

    private static void conBase(String sufijo, Caso trabajo) throws Exception {
        String nombre="plan71_case_"+sufijo;
        if(!nombre.matches("plan71_case_[a-z_]+"))throw new IllegalArgumentException(nombre);
        String admin=BASE_URL.substring(0,BASE_URL.lastIndexOf('/')+1)+"postgres";
        String url=BASE_URL.substring(0,BASE_URL.lastIndexOf('/')+1)+nombre;
        try(var c=conexion(admin);var s=c.createStatement()) { s.execute("CREATE DATABASE "+nombre+" TEMPLATE plan71_test"); }
        try { trabajo.ejecutar(url); }
        finally {
            try(var c=conexion(admin);var s=c.createStatement()) { s.execute("DROP DATABASE "+nombre+" WITH (FORCE)"); }
        }
    }

    @FunctionalInterface interface Caso { void ejecutar(String url) throws Exception; }
}
