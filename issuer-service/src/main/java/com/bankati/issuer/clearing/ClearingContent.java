package com.bankati.issuer.clearing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.bankati.issuer.domain.Money;

/**
 * Contenu d'un fichier de compensation, vérifié ligne par ligne (format dans contracts/EVENEMENTS.md).
 * Au premier défaut, le fichier ENTIER est refusé : importer une moitié de journée serait pire que rien.
 */
public record ClearingContent(List<Line> lines, BigDecimal capturesTotal, BigDecimal refundsTotal) {

    private static final String VERSION = "1.0";

    public record Line(OperationType type, UUID operationId, UUID transactionId, BigDecimal amount) {
    }

    /** @throws InvalidClearingFileException si une règle du format n'est pas respectée */
    public static ClearingContent parse(String content, UUID fileId, LocalDate clearingDate) {
        String[] rows = content.split("\n");
        if (rows.length < 2) {
            throw new InvalidClearingFileException("fichier incomplet");
        }
        try {
            checkHeader(rows[0].split(";", -1), fileId, clearingDate);
            List<Line> lines = new ArrayList<>();
            Set<UUID> seen = new HashSet<>();
            for (int i = 1; i < rows.length - 1; i++) {
                Line line = line(rows[i].split(";", -1));
                if (!seen.add(line.operationId())) {
                    throw new InvalidClearingFileException("opération en double, ligne " + (i + 1));
                }
                lines.add(line);
            }
            ClearingContent parsed = new ClearingContent(lines, total(lines, OperationType.CAPTURE),
                    total(lines, OperationType.REMBOURSEMENT));
            parsed.checkTotals(rows[rows.length - 1].split(";", -1));
            return parsed;
        } catch (IllegalArgumentException ex) {
            throw new InvalidClearingFileException("valeur illisible");
        }
    }

    private static void checkHeader(String[] header, UUID fileId, LocalDate clearingDate) {
        if (header.length != 7 || !header[0].equals("H") || !header[1].equals(VERSION)) {
            throw new InvalidClearingFileException("en-tête incorrect");
        }
        if (!header[2].equals(fileId.toString()) || !header[3].equals(clearingDate.toString())) {
            throw new InvalidClearingFileException("identifiant ou journée différents de l'annonce");
        }
    }

    private static Line line(String[] row) {
        if (row.length != 8 || !row[0].equals("D") || !row[5].equals("MAD")) {
            throw new InvalidClearingFileException("ligne d'opération incorrecte");
        }
        return new Line(OperationType.valueOf(row[1]), UUID.fromString(row[2]), UUID.fromString(row[3]),
                Money.fromCents(Long.parseLong(row[4])));
    }

    private void checkTotals(String[] footer) {
        if (footer.length != 5 || !footer[0].equals("T")) {
            throw new InvalidClearingFileException("ligne de totaux absente");
        }
        if (Integer.parseInt(footer[1]) != lines.size()) {
            throw new InvalidClearingFileException("nombre de lignes incorrect");
        }
        if (!same(footer[2], capturesTotal) || !same(footer[3], refundsTotal)
                || !same(footer[4], capturesTotal.subtract(refundsTotal))) {
            throw new InvalidClearingFileException("totaux incorrects");
        }
    }

    private static boolean same(String cents, BigDecimal amount) {
        return Money.fromCents(Long.parseLong(cents)).compareTo(amount) == 0;
    }

    private static BigDecimal total(List<Line> lines, OperationType type) {
        return lines.stream().filter(l -> l.type() == type).map(Line::amount)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }
}
