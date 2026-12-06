package model;

/** The contact for this particular request, which can differ from the account holder. */
public record TripContact(String name, String phone, String email) {
    public TripContact {
        name = clean(name);
        phone = clean(phone);
        email = clean(email);
    }

    public boolean hasContactMethod() { return !phone.isBlank() || !email.isBlank(); }

    private static final java.util.regex.Pattern CALLBACK_PHONE = java.util.regex.Pattern.compile(
            "(?:\\+?1[ .-]?)?(?:\\([2-9][0-9]{2}\\)|[2-9][0-9]{2})[ .-]?[2-9][0-9]{2}[ .-]?[0-9]{4}");

    public boolean hasValidPhone() { return phone.isBlank() || CALLBACK_PHONE.matcher(phone).matches(); }

    public TripContact withDefaultEmail(String accountEmail) {
        return email.isBlank() && UserList.isValidEmail(clean(accountEmail))
                ? new TripContact(name, phone, accountEmail) : this;
    }

    public boolean hasValidEmail() { return email.isBlank() || UserList.isValidEmail(email); }

    static TripContact fromAccount(User user, String phone, String email) {
        String first = java.util.Objects.toString(user.getFirstName(), "");
        String last = java.util.Objects.toString(user.getLastName(), "");
        return new TripContact(first + " " + last, phone, email);
    }

    private static String clean(String value) { return value == null ? "" : value.strip(); }
}
