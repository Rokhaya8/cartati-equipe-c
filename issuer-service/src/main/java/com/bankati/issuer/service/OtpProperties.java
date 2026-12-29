package com.bankati.issuer.service;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bankati.otp")
public record OtpProperties(Duration validity, int maxAttempts, Duration useWithin) {
}
