package org.joget.mokxa.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a plain Team ID out of the forms Microsoft Graph uses:
 * id, /teams('id'), /teams(id), /teams/id and /teams('id')/operations('operationId').
 */
public class TeamIdUtil {
    private static final String GUID = "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";
    private static final Pattern PLAIN = Pattern.compile(GUID);
    private static final Pattern IN_PATH = Pattern.compile("(?:^|/)teams(?:\\('?|/)(" + GUID + ")(?:'?\\)|/|$)");

    private TeamIdUtil() {
    }

    /** Returns the plain Team ID, or null when the value does not hold one. */
    public static String extract(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (PLAIN.matcher(text).matches()) {
            return text;
        }
        Matcher matcher = IN_PATH.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Same as extract, but fails with a clear message instead of sending a bad ID to Microsoft. */
    public static String require(String value) throws Exception {
        String teamId = extract(value);
        if (teamId == null) {
            throw new Exception("Not a valid Team ID: " + value);
        }
        return teamId;
    }
}
