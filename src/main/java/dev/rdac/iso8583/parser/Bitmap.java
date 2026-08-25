package dev.rdac.iso8583.parser;

import org.apache.kafka.common.utils.Bytes;

import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.regex.Pattern;

public record Bitmap(boolean hasSecondaryBitmap, Set<Integer> presentFields) {
    public Bitmap {
        presentFields = Set.copyOf(presentFields);  // Make immutable copy and rejects nulls
        //Each char is 4 bits.  there are 16 chars in the input hex string. So a single bitmap is 4x16 = 64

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
    private final static HexFormat HEX_FORMAT = HexFormat.of();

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
        /*Set<Character> hexChars = new HashSet<Character>(Set.of('A','B','C','D','E','F','0','1','2','3','4','5','6','7','8','9'));
        for (char c : hexStr.toCharArray()) {
            if (!hexChars.contains(c)) {
                throw new IllegalArgumentException("The input string does not contain valid hex characters");
            }
        }*/
        /*if (!hexStr.matches("[0-9A-Fa-f]{16}"))
            throw new IllegalArgumentException("The input string does not contain valid hex characters");*/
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
        Set<Integer> presentFields = new HashSet<Integer>();
        for (int i=2; i<=64; i++) {
            if (isSet(bytes, i)) {
                presentFields.add(i);
            }
        }

        return new Bitmap(hasSecondaryBitmap, presentFields);
    }

}