package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** Export encriptado .alb (formato fijo para el GTR): solo depende del filtro, no de las columnas. */
@Getter @Setter
public class ExploradorLeadsAlbRequest {

    @Valid
    @NotNull
    private ExploradorLeadsFilter filter;

    @NotBlank
    private String origenCodigo;

    @Min(50)
    @Max(5000)
    private int maxLeadsPorArchivo = 1000;
}
