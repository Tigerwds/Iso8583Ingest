package dev.rdac.iso8583.parser;

import java.util.SortedMap;
import java.util.TreeMap;

public final class Iso8583Parser {
    private Iso8583Parser() {};
    public static Iso8583Message parse(String message) {
        SortedMap<Integer, String> genericMap = new TreeMap<>();
        // Init the message cursor
        MessageCursor mc = new MessageCursor(message);
        //MTI
        Mti mti = Mti.parse(mc.take(4));
        //Bitmap
        Bitmap bm = Bitmap.parse(mc.take(16));
        if (bm.hasSecondaryBitmap())
            throw new Iso8583ParseException("Secondary bitmaps are not supported");
        //Loop through each field
        for (int fNum : bm.presentFields()) {
            //- Get the definition for the field number
            String value;
            FieldDefinition fDef;
            try {
                fDef = FieldRegistry.definitionFor(fNum);
            } catch (IllegalArgumentException e){
                throw new Iso8583ParseException("Field %d at %d does not exist".formatted(fNum, mc.currentPos()), e);
            }
            //-  Based on the definition parse the value from the raw input message
            value = switch(fDef) {
                case FieldDefinition.Fixed f -> mc.take(f.length());
                case FieldDefinition.LlVar v -> {
                    int l = mc.takeInt(2);
                    if (l <= v.maxLength())
                        yield mc.take(l);
                    else
                        throw new Iso8583ParseException("LlVar field %d length, %d, is greater than the max length %d".formatted(fNum, l, v.maxLength()));
                    }

                case FieldDefinition.LllVar v -> {
                    int l = mc.takeInt(3);
                    if (l <= v.maxLength())
                        yield mc.take(l);
                    else
                        throw new Iso8583ParseException("LllVar field %d length, %d, is greater than the max length %d".formatted(fNum, l, v.maxLength()));
                }
            };

            //- Put in map
            genericMap.put(fNum, value);
        }

        //Throw exception if there are more unprocessed characters after the loop is ended. Should be all used up.
        if (!mc.isExhausted()) {
            throw new Iso8583ParseException("There is left over data after all parsing has been completed. Processed %d but message length is %d".formatted(mc.currentPos(), message.length()));
        }

        //Return IsoMNMessage with both the MTI and the field map
        return new Iso8583Message(mti, genericMap);
    }
}
