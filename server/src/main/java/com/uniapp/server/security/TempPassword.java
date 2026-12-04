package com.uniapp.server.security;

import java.security.SecureRandom;

// Makes the temporary passwords given to new accounts and after a reset.
// SecureRandom is built for security use, unlike java.util.Random, whose output can be predicted.
// Letters and digits that look alike (0 O 1 l I) are left out so a password can be read out or copied by hand.
public class TempPassword {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final int LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String generate() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}