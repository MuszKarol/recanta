package io.github.muszkarol.recanta.privacy.detection;

import java.math.BigInteger;
import java.time.DateTimeException;
import java.time.LocalDate;

/** Checksum validation for Polish identifiers; a regex match without a valid checksum is not reported. */
public final class PolishChecksums {

    private PolishChecksums() {}

    public static boolean pesel(String digits) {
        if (!digits.matches("\\d{11}")) {
            return false;
        }
        int[] weights = {1, 3, 7, 9, 1, 3, 7, 9, 1, 3};
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            sum += weights[i] * (digits.charAt(i) - '0');
        }
        int control = (10 - sum % 10) % 10;
        return control == digits.charAt(10) - '0' && peselDateValid(digits);
    }

    private static boolean peselDateValid(String d) {
        int year = Integer.parseInt(d.substring(0, 2));
        int month = Integer.parseInt(d.substring(2, 4));
        int day = Integer.parseInt(d.substring(4, 6));
        int century = switch (month / 20) {
            case 0 -> 1900;
            case 1 -> 2000;
            case 2 -> 2100;
            case 3 -> 2200;
            default -> 1800;
        };
        try {
            LocalDate.of(century + year, month % 20, day);
            return true;
        } catch (DateTimeException e) {
            return false;
        }
    }

    public static boolean nip(String digits) {
        if (!digits.matches("\\d{10}")) {
            return false;
        }
        int[] weights = {6, 5, 7, 2, 3, 4, 5, 6, 7};
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += weights[i] * (digits.charAt(i) - '0');
        }
        int control = sum % 11;
        return control != 10 && control == digits.charAt(9) - '0';
    }

    public static boolean regon(String digits) {
        if (digits.matches("\\d{9}")) {
            return mod11(digits, new int[] {8, 9, 2, 3, 4, 5, 6, 7});
        }
        if (digits.matches("\\d{14}")) {
            return regon(digits.substring(0, 9)) && mod11(digits, new int[] {2, 4, 8, 5, 0, 9, 7, 3, 6, 1, 2, 4, 8});
        }
        return false;
    }

    private static boolean mod11(String digits, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += weights[i] * (digits.charAt(i) - '0');
        }
        int control = sum % 11 == 10 ? 0 : sum % 11;
        return control == digits.charAt(weights.length) - '0';
    }

    /** ISO 13616 mod-97 check; spaces must be removed beforehand. */
    public static boolean iban(String iban) {
        String value = iban.toUpperCase();
        if (!value.matches("[A-Z]{2}\\d{2}[A-Z0-9]{10,30}")) {
            return false;
        }
        if (value.startsWith("PL") && value.length() != 28) {
            return false;
        }
        String rearranged = value.substring(4) + value.substring(0, 4);
        StringBuilder numeric = new StringBuilder();
        for (char c : rearranged.toCharArray()) {
            numeric.append(Character.isDigit(c) ? String.valueOf(c) : String.valueOf(c - 'A' + 10));
        }
        return new BigInteger(numeric.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
    }

    /** Polish identity card: three letters and six digits, control digit in position four. */
    public static boolean idCard(String value) {
        String v = value.toUpperCase();
        if (!v.matches("[A-Z]{3}\\d{6}")) {
            return false;
        }
        int[] weights = {7, 3, 1, 0, 7, 3, 1, 7, 3};
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            if (i == 3) {
                continue;
            }
            char c = v.charAt(i);
            int n = Character.isLetter(c) ? c - 'A' + 10 : c - '0';
            sum += weights[i] * n;
        }
        return sum % 10 == v.charAt(3) - '0';
    }
}
