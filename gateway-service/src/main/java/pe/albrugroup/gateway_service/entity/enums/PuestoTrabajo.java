package pe.albrugroup.gateway_service.entity.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public enum PuestoTrabajo {
    ADMINISTRADOR("admin"),
    RECLUTADOR("recruiter"),
    RRHH("rrhh"),
    CAPACITADOR("trainer"),

    DESARROLLADOR("developer"),
    CONTADOR("accountant"),
    COMMUNITY("community"),
    COMMUNITY_JUNIOR("community-junior"),
    MONITOR("monitor"),
    SUPERVISOR_VENTAS("supsales"),
    ASESOR_VENTAS("sales"),
    OJT("ojt"),
    SUPERVISOR_BACKOFFICE("supback"),
    ASESOR_BACKOFFICE("back"),
    SUPERVISOR_GTR("supgtr"),
    ASESOR_GTR("gtr"),
    FREELANCE("freelance"),
    SUPERVISOR_POSTVENTA("suppost"),
    ASESOR_POSTVENTA("post"),
    ASESOR_COBRANZA("collection");

    private final String englishName;
}
