package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.domain.Sort;
import pe.albrugroup.lead_service.entity.enums.ColumnaExplorador;

import java.util.List;

/** Busqueda paginada y export Excel del Explorador: filtro + columnas, orden y agrupacion. */
@Getter @Setter
public class ExploradorLeadsRequest {

    @Valid
    @NotNull
    private ExploradorLeadsFilter filter;

    /** Columnas en el orden en que se muestran. Vacio = las de por defecto de la vista. */
    private List<ColumnaExplorador> columnas;

    /** Null = orden por defecto de la vista. */
    private ColumnaExplorador ordenarPor;
    private Sort.Direction direccion;

    /** Null = sin agrupar. */
    private ColumnaExplorador agruparPor;

    @Min(0)
    private int page = 0;

    @Min(1)
    @Max(200)
    private int size = 50;
}
