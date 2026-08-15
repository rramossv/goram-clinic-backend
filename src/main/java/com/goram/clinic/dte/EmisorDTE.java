package com.goram.clinic.dte;

import com.goram.clinic.factura.Factura;

// Abstraccion sobre la firma+transmision del DTE ante el Ministerio de
// Hacienda (CLAUDE.md seccion 6: JSON segun esquema DGII, firma JWS RS512
// con certificado emitido por Hacienda, transmision REST). Requiere
// prerequisitos no tecnicos que este proyecto todavia no tiene (NIT/NRC
// activos, establecimiento registrado via F-210, certificado de firma) --
// por eso la unica implementacion activa por ahora es EmisorDTESimulado.
// El resto del sistema (DteService) no depende de cual sea.
public interface EmisorDTE {

    ResultadoEmisionDte emitir(Factura factura);

    String nombre();
}
