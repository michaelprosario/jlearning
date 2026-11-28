package com.jlearning.infrastructure.common;

import com.jlearning.core.shared.port.IdGenerator;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Time-ordered UUIDv7 (RFC 9562): 48-bit Unix milliseconds, then random bits. Sequential inserts
 * keep the {@code _id} index compact (rule R3, decision DM-11).
 */
@Component
public class UuidV7IdGenerator implements IdGenerator {

    private final SecureRandom random = new SecureRandom();

    @Override
    public UUID newId() {
        return newId(System.currentTimeMillis());
    }

    UUID newId(long epochMillis) {
        byte[] randomBytes = new byte[10];
        random.nextBytes(randomBytes);

        long msb = (epochMillis & 0xFFFF_FFFF_FFFFL) << 16;
        msb |= 0x7000L;                                            // version 7
        msb |= ((randomBytes[0] & 0x0FL) << 8) | (randomBytes[1] & 0xFFL); // 12 random bits

        long lsb = 0;
        for (int i = 2; i < 10; i++) {
            lsb = (lsb << 8) | (randomBytes[i] & 0xFFL);
        }
        lsb = (lsb & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L; // IETF variant
        return new UUID(msb, lsb);
    }
}
