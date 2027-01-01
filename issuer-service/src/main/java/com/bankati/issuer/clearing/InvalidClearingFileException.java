package com.bankati.issuer.clearing;

/** Fichier de compensation à refuser en entier. */
public class InvalidClearingFileException extends RuntimeException {

    public InvalidClearingFileException(String message) {
        super(message);
    }
}
