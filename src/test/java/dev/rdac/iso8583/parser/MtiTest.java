package dev.rdac.iso8583.parser;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

public class MtiTest {

    // 0220 parses into its four components — versio n 0, class 2 (financial), function 2 (advice), originator 0 (acquirer)
    @Test
    void parsesMtiAllFourComponents() {
        // Act
        var mti = Mti.parse("0220");

        // Assert
        assertThat(mti).isEqualTo(new Mti(0, 2, 2, 0));
    }

    @Test
    void rejectMtiLengthNotFourException() {
        // Act
        // Assert
        assertThatThrownBy(() -> Mti.parse("022")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Length must be 4");
    }

    @Test
    void rejectNonNumericMti() {
        // Act
        // Assert
        assertThatThrownBy(() -> Mti.parse("d111")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("MTI must be 4 digits");
    }

    @Test
    void rejectVersionsNot0to9() {
        // Act
        // Assert
        assertThatThrownBy(() -> new Mti(12, 1, 1, 1)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("MTI version must be 0-9. Got");
    }
}
