package com.goram.clinic.farmacia;

import java.util.UUID;

public record FarmaciaResponse(UUID id, String nombre, String url, String urlBusqueda) {

    public static FarmaciaResponse from(Farmacia f) {
        return new FarmaciaResponse(f.getId(), f.getNombre(), f.getUrl(), f.getUrlBusqueda());
    }
}
