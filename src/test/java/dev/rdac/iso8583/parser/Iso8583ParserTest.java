package dev.rdac.iso8583.parser;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    public void fieldsAreInAscendingFieldNumberOrder() {
        // isEqualTo(Map.of(...)) above ignores order, so check iteration order explicitly.
        // With the old Map.copyOf this was unspecified and varied per JVM run (e.g. 3, 4, 39, 11, 2).
        String message = "0220702000000200000016411111111111111100000000000001000000012300";

        Iso8583Message parsedMessage = Iso8583Parser.parse(message);

        assertThat(parsedMessage.fields().keySet()).containsExactly(2, 3, 4, 11, 39);
    }

    @Test
    public void secondaryBitmapRejected() {
        String message = "0220802000000200000016411111111111111100000000000001000000012300";
        assertThatThrownBy(()->Iso8583Parser.parse(message)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("Secondary");
    }

    @Test
    public void unknownFieldRejected() {
        String message = "0220" + "0800000000000000";  //No data.  bit 5 is on
        assertThatThrownBy(()->Iso8583Parser.parse(message)).hasMessageContaining("Field 5").hasCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void overLlVarMaxLength() {
        String message = "0220702000000200000077411111111111111100000000000001000000012300";
        assertThatThrownBy(()->Iso8583Parser.parse(message)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("LlVar");
    }

//    @Test
//    // An LLLVAR prefix is three digits — maximum value 999. l <= 999 is always true. That branch is unreachable given the current registry.
//    public void overLllVarMaxLength() {
//
//        String message = "0220702000000200020077411111111111111100000000000001000000012300FFF00000";
//        assertThatThrownBy(()->Iso8583Parser.parse(message)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("LllVar");
//    }

    @Test
    public void rejectTrailingData() {
        // Exhausted
        String message = "02207020000002000000164111111111111111000000000000010000000123001111111111";
        assertThatThrownBy(()->Iso8583Parser.parse(message)).hasMessageContaining("There is left over data");
    }
}
