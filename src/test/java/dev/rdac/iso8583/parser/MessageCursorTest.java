package dev.rdac.iso8583.parser;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MessageCursorTest {
    @Test
    void takeFour() {
        var mc = new MessageCursor("0220XXXX");

        String res = mc.take(4);

        assertThat(res).isEqualTo("0220");
        assertThat(mc.currentPos()).isEqualTo(4);
    }

    @Test
    void takeIntTwo() {
        var mc = new MessageCursor("161738");

        int res = mc.takeInt(2);

        assertThat(res).isEqualTo(16);
    }

    @Test
    void takePassEndOfString() {
        var mc = new MessageCursor("123456");

        assertThatThrownBy(()->mc.take(7)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("7");
    }

    @Test
    void takeIntOnNonNumber() {
        var mc = new MessageCursor("ABC123");

        assertThatThrownBy(()->mc.takeInt(2)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("AB");
    }

    @Test
    void  consecutiveTakes() {
        var mc = new MessageCursor("022016");

        mc.take(4);
        assertThat(mc.takeInt(2)).isEqualTo(16);
    }
}
