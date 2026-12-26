package com.fundpulse.admin.domain;

import java.util.HexFormat;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Component;

/** Encrypts the secrets of the one-time codes, so that a copy of the database is not enough to sign in. */
@Component
class CodeSecrets {

    private final String key;

    CodeSecrets(AdminSettings settings) {
        this.key = settings.codeKey();
    }

    boolean available() {
        return !key.isEmpty();
    }

    /** AES-256 in GCM mode. The random salt is stored in front. */
    String encrypt(byte[] secret) {
        String salt = KeyGenerators.string().generateKey();
        return salt + ":" + HexFormat.of().formatHex(Encryptors.stronger(key, salt).encrypt(secret));
    }

    /** @throws IllegalStateException when the key is not the one that was used to encrypt */
    byte[] decrypt(String stored) {
        String[] parts = stored.split(":");
        return Encryptors.stronger(key, parts[0]).decrypt(HexFormat.of().parseHex(parts[1]));
    }
}
