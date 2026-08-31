package dev.rdac.iso8583.parser;

import java.util.Objects;

class MessageCursor {
    private final String message;
    private int currentPos = 0;

    public MessageCursor(String message) {
        this.message = Objects.requireNonNull(message, "message must not be null");
    }

    public int currentPos() {
        return currentPos;
    }

    public String take(int numChars) {
        if (currentPos + numChars > message.length())
            throw new Iso8583ParseException("Number of chars %d from position %d will extend past the end of the message length %d".formatted(numChars, currentPos, message.length() ));
        String subStr = message.substring(currentPos, currentPos+numChars);
        currentPos+=numChars;
        return subStr;
    }

    public int takeInt(int numChars) {
        String subStr = take(numChars);
        int num;
        try {
            num = Integer.parseInt(subStr);
        } catch (NumberFormatException e)  {
            throw new Iso8583ParseException("takeInt(%d), %s has non numeric characters".formatted(numChars,subStr), e);
        }
        return num;
    }

    public boolean isExhausted() {
        return message.length()-1 < currentPos;
    }
}
