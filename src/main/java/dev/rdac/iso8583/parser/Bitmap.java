package dev.rdac.iso8583.parser;

import org.apache.kafka.common.utils.Bytes;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public record Bitmap(boolean hasSecondaryBitmap, SortedSet<Integer> presentFields) {
    public Bitmap {
        //presentFields = Set.copyOf(presentFields);  // Make immutable copy and rejects nulls. Set.copyOf() deliberately randomize iteration order per JVM run, using a salt seeded at startup
        presentFields  = Collections.unmodifiableSortedSet(new TreeSet<>(presentFields));   //Make a copy but keep sorted.
        //Each char is 4 bits.  there are 16 chars in the input hex string. So a single bitmap is 4x16 = 64

        // Need presentFields sorted to match the input (bits 1 - 64) when parsing.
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
    private final static HexFormat HEX_FORMAT = HexFormat.of(); // Static factory which returns an instance of a hex formatter.  Used for Hex->byte/binary conversion.

    public static Bitmap parse(String hexStr) {
        //primary bitmap    64 bits    fields 1–64
        //secondary bitmap  64 bits    fields 65–128   (only present if bit 1 is set)
        //Each char is 4 bits.  there are 16 chars in the input hex string.
        //Bit 1 means secondary bitmap follows

        // Reject null
        if (hexStr == null)
            throw new IllegalArgumentException("Bitmap hex string must not be null.");

        // Reject reject length != 16
        if (hexStr.length() != 16)
            throw new IllegalArgumentException("Incorrect bitmap hex string length.  Must be 16");

        // Reject non-hex characters
        var m = NON_HEX.matcher(hexStr);
        if (m.find())
            throw new IllegalArgumentException("Invalid hex '%s' at index %d".formatted(m.group(), m.start()));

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