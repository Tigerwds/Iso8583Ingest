package dev.rdac.iso8583.parser;

import org.apache.kafka.common.utils.Bytes;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public record Bitmap(boolean hasSecondaryBitmap, SortedSet<Integer> presentFields) {
    public Bitmap {

        // Check null
        Objects.requireNonNull(presentFields, "presentFields must not be null");
        //presentFields = Set.copyOf(presentFields);  // Make immutable copy and rejects nulls. Set.copyOf() deliberately randomize iteration order per JVM run, using a salt seeded at startup
        presentFields  = Collections.unmodifiableSortedSet(new TreeSet<>(presentFields));   //Make a copy but keep sorted.
        //Each char is 4 bits.  there are 16 chars in the input hex string. So a single bitmap is 4x16 = 64
        // Need presentFields sorted to match the input (bits 1 - 64) when parsing.

        // Field 1 should not be in presentFields.
        if (presentFields.contains(1))
            throw new IllegalArgumentException("Fields 1 should not be in presentFields. Field 1 is the secondary bitmap flag, not a field");
        // Only fields 2 to 64 are valid
        for (int n : presentFields) {
            if (n < 2 || n > 64)
                throw new IllegalArgumentException("Field number %d not in range 2-64".formatted(n));
        }
    }

    /*
    n = 39
    bytes = [0x70, 0x20, 0x00, 0x00, 0x02, 0x00, 0x00, 0x00]
                                    ↑ index 4
     */
    private static boolean isSet(byte[] byteArray, int n) {
        int byteIndex = (n-1)/8;
        int bitPosition = (n-1)%8;

        // Get the bit mask which sets the position n to 1 by shifting binary 1 (8) to the right by bitPositions
        int mask = 0x80 >> bitPosition;

        // Apply the mask to the byte at index byteIndex
        return (byteArray[byteIndex] & mask) > 0;
    }

    private static final Pattern NON_HEX = Pattern.compile("[^0-9A-Fa-f]"); //^[^...] is a negated class — matches anything that isn't hex
    private static final HexFormat HEX_FORMAT = HexFormat.of(); // Static factory which returns an instance of a hex formatter.  Used for Hex->byte/binary conversion.

    /**
     * Parses a 16-character hex primary bitmap.
     * @param hexStr 16 hex characters, e.g. {@code "7020000002000000"}
     * @return the parsed bitmap, with bit 1 exposed as {@code hasSecondaryBitmap}
     *         and bits 2–64 as {@code presentFields}
     * @throws Iso8583ParseException if {@code hexStr} is null, not exactly 16
     *  *         characters, or contains non-hex characters
     */
    public static Bitmap parse(String hexStr) {
        //primary bitmap    64 bits    fields 1–64
        //secondary bitmap  64 bits    fields 65–128   (only present if bit 1 is set)
        //Each char is 4 bits.  there are 16 chars in the input hex string.
        //Bit 1 means secondary bitmap follows

        // Reject null
        if (hexStr == null)
            throw new Iso8583ParseException("Bitmap hex string must not be null.");

        // Reject reject length != 16
        if (hexStr.length() != 16)
            throw new Iso8583ParseException("Incorrect bitmap hex string length.  Must be 16");

        // Reject non-hex characters
        var m = NON_HEX.matcher(hexStr);
        if (m.find())
            throw new Iso8583ParseException("Invalid hex '%s' at index %d".formatted(m.group(), m.start()));

        //decode to byte[]
        byte[] bytes = HEX_FORMAT.parseHex(hexStr);

        //bit 1 → the boolean
        //boolean hasSecondaryBitmap = bytes[0]==1;
        boolean hasSecondaryBitmap = isSet(bytes, 1);

        //bits 2–64 → the set
        //1 based index, 1-64, not 0-63
        SortedSet<Integer> presentFields = IntStream.rangeClosed(2, 64).filter(i -> isSet(bytes, i)).boxed().collect(Collectors.toCollection(TreeSet::new));  //Supplier, same as: ()->new TreeSet<>()

        return new Bitmap(hasSecondaryBitmap, presentFields);
    }

}