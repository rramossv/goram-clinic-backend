package com.goram.clinic.tenant;

import java.time.ZoneId;
import java.util.List;

// Pais de la clinica (V32/V33). Cambia etiquetas, formatos y la zona horaria;
// la logica es la misma. Las clinicas anteriores a V32 quedaron como SV.
public enum Pais {
    SV("America/El_Salvador"),
    GT("America/Guatemala"),
    HN("America/Tegucigalpa"),
    NI("America/Managua"),
    CR("America/Costa_Rica"),
    PA("America/Panama"),
    // Mexico tiene varias zonas: Centro, Sureste (Quintana Roo), Pacifico,
    // Sonora y Noroeste (Baja California)
    MX("America/Mexico_City", "America/Cancun", "America/Mazatlan", "America/Hermosillo", "America/Tijuana");

    private final List<String> zonas;

    Pais(String... zonas) {
        this.zonas = List.of(zonas);
    }

    public String zonaPorDefecto() {
        return zonas.get(0);
    }

    /** La zona pedida si es de este pais; si no, la del pais. */
    public String zonaValida(String pedida) {
        return pedida != null && zonas.contains(pedida) ? pedida : zonaPorDefecto();
    }

    public boolean admite(String zona) {
        return zonas.contains(zona);
    }

    public static ZoneId zona(String zonaHoraria) {
        return ZoneId.of(zonaHoraria == null ? SV.zonaPorDefecto() : zonaHoraria);
    }
}
