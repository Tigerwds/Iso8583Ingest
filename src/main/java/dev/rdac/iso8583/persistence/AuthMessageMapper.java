package dev.rdac.iso8583.persistence;

import dev.rdac.iso8583.parser.Iso8583Message;
import dev.rdac.iso8583.parser.Mti;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Converts the parser's domain type into the JPA entity.
 *
 * <p>Kept separate from both sides so the parser stays free of JPA and a schema change
 * does not ripple into parsing. This is also the one place sensitive data is made safe to
 * store: the PAN (field 2) is masked before it reaches the entity, so the full card number
 * never gets written to the database.
 */
public final class AuthMessageMapper {

    /** ISO 8583 field 2: Primary Account Number. */
    static final int PAN_FIELD = 2;

    private AuthMessageMapper() {
    }

    public static AuthMessage toEntity(Iso8583Message message, Instant receivedAt) {
        Objects.requireNonNull(message, "message must not be null");
        Objects.requireNonNull(receivedAt, "receivedAt must not be null");

        Map<Integer, String> fields = new TreeMap<>(message.fields());
        fields.computeIfPresent(PAN_FIELD, (number, pan) -> maskPan(pan));

        return new AuthMessage(toWire(message.mti()), receivedAt, fields);
    }

    /** Rebuilds the 4-digit wire form, e.g. Mti(0, 2, 2, 0) becomes "0220". */
    static String toWire(Mti mti) {
        return "" + mti.version() + mti.clzz() + mti.function() + mti.originator();
    }

    /**
     * Masks a PAN for storage, following the PCI DSS display rule of at most the first 6
     * and last 4 digits.
     *
     * <ul>
     *   <li>13 or more digits: keep the first 6 (the BIN) and the last 4,
     *       so 4111111111111111 becomes 411111******1111.</li>
     *   <li>5 to 12 digits: keep only the last 4. Keeping 6 + 4 would leave too few
     *       digits hidden.</li>
     *   <li>4 or fewer: mask everything.</li>
     * </ul>
     */
    static String maskPan(String pan) {
        int length = pan.length();
        if (length >= 13) {
            return pan.substring(0, 6) + "*".repeat(length - 10) + pan.substring(length - 4);
        }
        if (length > 4) {
            return "*".repeat(length - 4) + pan.substring(length - 4);
        }
        return "*".repeat(length);
    }
}
