package dev.rdac.iso8583.parser;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.SortedSet;

import static org.assertj.core.api.Assertions.*;

public class BitmapTest {

    @Test
    void parseBitmap() {
        var bmap = Bitmap.parse("7020000002000000");

        assertThat(bmap.presentFields()).isEqualTo(Set.of(2, 3, 4, 11, 39));
    }

    @Test
    void parseSecondaryBitmapTrue() {
        var bmap = Bitmap.parse("8000000000000000");

        assertThat(bmap.hasSecondaryBitmap()).isTrue();
        assertThat(bmap.presentFields()).isEmpty();
    }

    @Test
    void includesFieldSixtyFour() {
        var bmap = Bitmap.parse("0000000000000001");

        assertThat(bmap.presentFields()).contains(64);
    }

    @Test
    void presentFieldsIsSorted() {
        var bmap = Bitmap.parse("7020000002000000") ;
        assertThat(bmap.presentFields()).containsExactly(2, 3, 4, 11, 39);
    }

    @Test
    void nullBitmapRejected() {
        assertThatThrownBy(()->Bitmap.parse(null)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("null");
    }

    @Test
    void incorrectLengthRejected() {
        String message = "01234567891234567";  //Should be 16
        assertThatThrownBy(()->Bitmap.parse(message)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("Must be 16");
    }

    @Test
    void nonHexRejected() {
        String message = "RGEJHDJYYYYYYYYY";
        assertThatThrownBy(()->Bitmap.parse(message)).isInstanceOf(Iso8583ParseException.class).hasMessageContaining("R");
    }
}
