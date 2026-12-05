package model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Builds the right kind of account for a role. Volunteers get a
 * VolunteerProfile, and every other role gets a plain User.
 * 
 * Keys read from details: username, password, firstName, lastName,
 * phoneNumber, email, address. Volunteers may also give skills and
 * equipment (comma separated text or a List) and transportationAccess
 * ("true" or "false").
 * @author Team Tech-vengers
 */
public class AccountFactory {
    private AccountFactory() {
    }

    /**
     * Builds a volunteer profile or ordinary account according to the requested role.
     * @return the new account, or null if the role, username or password is missing
     * @param role account role to create or check
     * @param details account fields described in {@link AccountFactory}
     */
    public static User createAccount(AccountRole role, Map<String, ?> details) {
        if (role == null || details == null) {
            return null;
        }
        String username = text(details, "username");
        String password = text(details, "password");
        if (username.isEmpty() || password.isEmpty()) {
            return null;
        }

        User user = new User(username, PasswordHash.encode(password));
        user.setFirstName(text(details, "firstName"));
        user.setLastName(text(details, "lastName"));
        user.setPhoneNumber(text(details, "phoneNumber"));
        user.setEmail(text(details, "email"));
        user.setAddress(text(details, "address"));
        user.getRoles().add(role);

        if (role != AccountRole.VOLUNTEER) {
            return user;
        }
        // A new volunteer must pass a background check before claiming requests.
        return new VolunteerProfile(user,
                list(details.get("skills")),
                list(details.get("equipment")),
                BackgroundCheckStatus.PENDING,
                Boolean.parseBoolean(text(details, "transportationAccess")),
                AvailabilityStatus.AVAILABLE);
    }
    /**
     * Extracts a text value from the details map.
     * @param details the details
     * @param key the key
     * @return the text, or an empty string
     */
    private static String text(Map<String, ?> details, String key) {
        Object value = details.get(key);
        return value == null ? "" : String.valueOf(value).trim();
    }
    /**
     * Converts a value to a list of strings. If the value is a List, each item is converted to text.
     * If the value is a String, it is split on commas. Empty items are ignored.
     * @param value the value
     * @return the list of strings
     */
    private static List<String> list(Object value) {
        List<String> items = new ArrayList<>();
        JsonNode node = new ObjectMapper().valueToTree(value);
        if (node != null && node.isArray()) {
            for (JsonNode item : node) {
                String text = item.asText().trim();
                if (!text.isEmpty()) items.add(text);
            }
        } else if (value != null) {
            for (String item : String.valueOf(value).split(",")) {
                if (!item.trim().isEmpty()) {
                    items.add(item.trim());
                }
            }
        }
        return items;
    }
}
