package com.goram.clinic.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record OlvidePasswordRequest(@NotBlank @Email String email) {
}
