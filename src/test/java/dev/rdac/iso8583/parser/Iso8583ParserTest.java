package dev.rdac.iso8583.parser;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;


public class Iso8583ParserTest {

    @Test
    public void iso8583Parse() {
        // "0220 7020000002000000 164111111111111111 000000 000000010000 000123 00";
        String message = "0220702000000200000016411111111111111100000000000001000000012300";

        //Expect: MTI (0,2,2,0), and fields {2: "4111111111111111", 3: "000000", 4: "000000010000", 11: "000123", 39: "00"}
        Iso8583Message parsedMessage = Iso8583Parser.parse(message);

        assertThat(parsedMessage.mti()).isEqualTo(new Mti(0,2,2,0));
        assertThat(parsedMessage.fields()).isEqualTo(Map.of(
                2, "4111111111111111",
                3, "000000",
                4, "000000010000",
                11, "000123",
                39, "00"
        ));
    }
}
