package com.goram.clinic.notificacion;

public interface EmailSender {

    void enviar(String destinatario, String asunto, String cuerpoHtml);
}
