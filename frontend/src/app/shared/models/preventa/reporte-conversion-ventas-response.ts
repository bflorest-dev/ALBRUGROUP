export interface ReporteConversionVentasFila {
  idAsesor: number | null;
  idProveedor: number | null;
  nombreProveedor: string;
  nombreAsesor: string;
  gestionados: number;
  preventas: number;
  ventas: number;
  comisionados: number;
  porcentajeGestionadosAPreventas: number | null;
  porcentajePreventasAVentas: number | null;
  porcentajeVentasAComisionados: number | null;
}

export interface ReporteConversionVentasResponse {
  anio: number;
  mes: number;
  desde: string;
  hasta: string;
  resumen: {
    gestionados: number;
    preventas: number;
    ventas: number;
    comisionados: number;
    porcentajeGestionadosAPreventas: number | null;
    porcentajePreventasAVentas: number | null;
    porcentajeVentasAComisionados: number | null;
  };
  filas: ReporteConversionVentasFila[];
}
