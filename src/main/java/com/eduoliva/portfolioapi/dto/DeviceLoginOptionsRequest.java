package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceLoginOptionsRequest(
        @Schema(description = "deviceId que devolvio el login al recordar el dispositivo") @NotBlank @Size(max = 64) String deviceId) {
}
