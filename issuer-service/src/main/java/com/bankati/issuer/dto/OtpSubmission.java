package com.bankati.issuer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpSubmission(@NotNull @Pattern(regexp = "[0-9]{6}", message = "doit contenir 6 chiffres") String code) {

    @Override
    public String toString() {
        return "OtpSubmission[masqué]";
    }
}
