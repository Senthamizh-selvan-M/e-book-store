package com.ebookstore.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ReferenceGeneratorTest {

    private final ReferenceGenerator generator =
            new ReferenceGenerator(Clock.fixed(Instant.parse("2025-01-15T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void orderNumberContainsDateAndRandomPart() {
        assertThat(generator.newOrderNumber()).matches("EBS-20250115-[A-Z0-9]{8}");
    }

    @Test
    void transactionReferencesAreUnique() {
        String a = generator.newTransactionReference();
        String b = generator.newTransactionReference();
        assertThat(a).matches("TXN-[A-Z0-9]{12}");
        assertThat(a).isNotEqualTo(b);
    }
}
