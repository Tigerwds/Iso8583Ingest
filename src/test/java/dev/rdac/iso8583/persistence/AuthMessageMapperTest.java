package dev.rdac.iso8583.persistence;

import dev.rdac.iso8583.parser.Iso8583Message;
import dev.rdac.iso8583.parser.Iso8583Parser;
import dev.rdac.iso8583.parser.Mti;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class AuthMessageMapperTest {

    private static final Instant RECEIVED_AT = Instant.parse("2026-12-17T10:15:30Z");

    // MTI 0220 with fields 2 (PAN 4111111111111111), 3, 4, 11 and 39.
    private static final String SAMPLE =
            "0220702000000200000016411111111111111100000000000001000000012300";

    @Test
    void mapsMtiToWireFormAndKeepsReceivedAt() {
        AuthMessage entity = AuthMessageMapper.toEntity(Iso8583Parser.parse(SAMPLE), RECEIVED_AT);

        assertThat(entity.getMti()).isEqualTo("0220");
        assertThat(entity.getReceivedAt()).isEqualTo(RECEIVED_AT);
        assertThat(entity.getId()).isNull(); // assigned by the sequence on save, not by the mapper
    }

    @Test
    void masksPanAndCopiesOtherFieldsUnchanged() {
        Iso8583Message parsed = Iso8583Parser.parse(SAMPLE);

        AuthMessage entity = AuthMessageMapper.toEntity(parsed, RECEIVED_AT);

        assertThat(entity.getFields())
                .containsEntry(2, "411111******1111")
                .containsEntry(3, parsed.fields().get(3))
                .containsEntry(4, parsed.fields().get(4))
                .containsEntry(11, parsed.fields().get(11))
                .containsEntry(39, parsed.fields().get(39))
                .hasSize(5);
    }

    @Test
    void doesNotModifyTheDomainMessage() {
        Iso8583Message parsed = Iso8583Parser.parse(SAMPLE);

        AuthMessageMapper.toEntity(parsed, RECEIVED_AT);

        assertThat(parsed.fields()).containsEntry(2, "4111111111111111");
    }

    @Test
    void messageWithoutPanMapsWithoutError() {
        TreeMap<Integer, String> fields = new TreeMap<>();
        fields.put(3, "000000");
        Iso8583Message message = new Iso8583Message(new Mti(0, 8, 0, 0), fields);

        AuthMessage entity = AuthMessageMapper.toEntity(message, RECEIVED_AT);

        assertThat(entity.getMti()).isEqualTo("0800");
        assertThat(entity.getFields()).containsExactlyEntriesOf(fields);
    }

    @ParameterizedTest
    @CsvSource({
            "4111111111111111,    411111******1111",    // 16 digits: first 6 + last 4
            "4222222222222,       422222***2222",       // 13 digits: shortest that keeps the BIN
            "4000000000000000006, 400000*********0006", // 19 digits: longest PAN
            "123456789012,        ********9012",        // 12 digits: last 4 only
            "12345,               *2345",
            "1234,                ****",
            "'',                  ''"
    })
    void masksPanByLength(String pan, String expected) {
        assertThat(AuthMessageMapper.maskPan(pan)).isEqualTo(expected);
    }

    @Test
    void rejectsNullArguments() {
        Iso8583Message parsed = Iso8583Parser.parse(SAMPLE);

        assertThatNullPointerException().isThrownBy(() -> AuthMessageMapper.toEntity(null, RECEIVED_AT));
        assertThatNullPointerException().isThrownBy(() -> AuthMessageMapper.toEntity(parsed, null));
    }
}
