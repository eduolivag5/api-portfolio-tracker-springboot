package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.exception.BusinessException;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Interpreta lo que envia el atajo de Cartera: importe con su formato local, comercio y tarjeta. */
public final class WalletCards {

    /** Palabras que se dejan en minuscula al pasar a "Tipo Titulo" un comercio en mayusculas. */
    private static final Set<String> SMALL_WORDS = Set.of("de", "del", "la", "las", "el", "los", "y", "e", "en");

    private WalletCards() {
    }

    public record Money(BigDecimal amount, String currency) {
    }

    /** Sin tildes, en minusculas y sin espacios de mas: para comparar nombres de tarjetas y comercios. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    /**
     * Importe tal cual lo da iOS segun el idioma del iPhone: "12,34 €", "€12.34", "1.234,56 €", "12,5"...
     * El ultimo separador seguido de 1 o 2 cifras es el decimal; el resto, de miles. La moneda sale del simbolo
     * (por defecto euros). Siempre positivo: el signo no importa, es un pago.
     */
    public static Money parseAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException("Falta el importe");
        }
        String upper = raw.toUpperCase(Locale.ROOT);
        String currency = upper.contains("$") || upper.contains("USD") ? "USD"
                : upper.contains("£") || upper.contains("GBP") ? "GBP"
                : "EUR";
        String number = raw.replaceAll("[^0-9,.]", "");
        if (number.replaceAll("[,.]", "").isEmpty()) {
            throw new BusinessException("Importe no válido: " + raw);
        }
        int separator = Math.max(number.lastIndexOf(','), number.lastIndexOf('.'));
        int decimals = separator < 0 ? 0 : number.length() - separator - 1;
        String integerPart = decimals >= 1 && decimals <= 2 ? number.substring(0, separator) : number;
        String decimalPart = decimals >= 1 && decimals <= 2 ? number.substring(separator + 1) : "";
        integerPart = integerPart.replaceAll("[,.]", "");
        BigDecimal amount = new BigDecimal((integerPart.isEmpty() ? "0" : integerPart)
                + (decimalPart.isEmpty() ? "" : "." + decimalPart));
        if (amount.signum() <= 0) {
            throw new BusinessException("Importe no válido: " + raw);
        }
        if (amount.compareTo(new BigDecimal("1000000")) > 0) {
            throw new BusinessException("Importe demasiado alto: " + raw);
        }
        return new Money(amount, currency);
    }

    /**
     * Nombre de comercio legible a partir del que pone el datafono: sin referencias ("AMZN Mktp ES*AB12CD" -> "AMZN Mktp ES"),
     * sin numeros de tienda de 4 o mas cifras ("MERCADONA 1234" -> "Mercadona"), sin "S.A." o "S.L." al final y,
     * si viene todo en mayusculas, en tipo titulo. Null si no queda nada.
     */
    public static String cleanMerchant(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        int star = text.indexOf('*');
        if (star > 0) {
            text = text.substring(0, star);
        }
        List<String> words = new ArrayList<>();
        for (String word : text.split("\\s+")) {
            if (word.replaceAll("\\D", "").length() >= 4) {
                continue;
            }
            words.add(word);
        }
        text = String.join(" ", words)
                .replaceAll("(?i)[,\\s]+(s\\.?\\s?a\\.?\\s?u?\\.?|s\\.?\\s?l\\.?\\s?u?\\.?)$", "")
                .replaceAll("[\\s,.-]+$", "")
                .trim();
        if (text.isEmpty()) {
            return null;
        }
        boolean allCaps = text.chars().anyMatch(Character::isLetter) && text.equals(text.toUpperCase(Locale.ROOT));
        if (allCaps) {
            text = titleCase(text);
        }
        return text.length() > 255 ? text.substring(0, 255) : text;
    }

    private static String titleCase(String text) {
        String[] words = text.toLowerCase(Locale.of("es")).split(" ");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (i > 0) {
                result.append(' ');
            }
            if (i > 0 && SMALL_WORDS.contains(w)) {
                result.append(w);
            } else if (!w.isEmpty()) {
                result.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        return result.toString();
    }
}
