package com.bankati.issuer.exception;

import org.springframework.http.HttpStatus;

/**
 * Erreur attendue, avec un code stable (voir le schéma Problem de contracts/common.yaml).
 * Un refus bancaire n'est PAS une erreur : c'est une réponse 200 avec le statut REFUSEE.
 */
public class BusinessException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public static BusinessException badRequest(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    /** Le détail est écrit pour le client : l'écran peut l'afficher tel quel. */
    public static BusinessException invalidLimits(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_LIMITS", message);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN_OPERATION", message);
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(HttpStatus.NOT_FOUND, "UNKNOWN_RESOURCE", message);
    }

    public static BusinessException conflict(String code, String message) {
        return new BusinessException(HttpStatus.CONFLICT, code, message);
    }

    public static BusinessException unprocessable(String code, String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
