package model;

import java.util.ArrayList;

/**
 * Stores all user accounts.
 * @author Team Tech-vengers
 */
public class UserList {
    private static UserList instance;
    private final ArrayList<User> users = new ArrayList<>();

    private UserList() { }
    /**
     * Returns the shared user list.
     * @return the shared instance, created on first access
     */
    public static UserList getInstance() {
        if (instance == null) instance = new UserList();
        return instance;
    }
    /**
     * Returns the users.
     * @return the users
     */
    public ArrayList<User> getUsers() { return users; }

    /**
     * Finds an account by username without checking a password.
     * @param username account username, matched without regard to case
     * @return matching account, or null when no account has that username
     */
    public User getUser(String username) {
        if (username == null) return null;
        for (User user : users) {
            if (username.equalsIgnoreCase(user.getUsername())) return user;
        }
        return null;
    }

    /**
     * Finds an account by username, checking its password when supplied.
     * @param username account username, matched without regard to case
     * @param password password text compared directly with the stored value; no hashing is performed
     * @return matching account, or null when the account or supplied credentials do not match
     */
    public User getUser(String username, String password) {
        User user = getUser(username);
        if (user == null) {
            user = getUserByEmail(username);
        }
        return user != null && user.login(user.getUsername(), password) ? user : null;
    }

    /**
     * Finds an account by email address without checking a password.
     * @param email account email, matched without regard to case 
     * @return matching account, or null when no account has that email
     */
    public User getUserByEmail(String email) {
        if (email == null) return null;
        for (User user : users) {
            if (email.equalsIgnoreCase(user.getEmail())) return user;
        }
        return null;
    }

    /**
     * Finds the account whose username and password match the supplied credentials.
     * @param username account username, matched without regard to case
     * @param password password text compared directly with the stored value; no hashing is performed
     * @return matching account, or null if authentication fails
     */
    public User authenticate(String username, String password) { return getUser(username, password); }

    /**
     * Adds an account only when its username is not already registered.
     * @param user account to add to the shared list
     * @return true if the account was added; false if it is invalid or its username is taken
     */
    public boolean addUser(User user) {
        if (user == null || user.getUsername() == null || user.getUsername().strip().length() < 6) {
            return false;
        }
        String email = user.getEmail();
        if (email != null && !email.isBlank() && !isValidEmail(email)) {
            return false;
        }
        return restoreUser(user);
    }

    static boolean isValidEmail(String email) {
        if (email == null || email.length() > 254) return false;
        int at = email.indexOf('@');
        if (at < 1 || at > 64 || at != email.lastIndexOf('@')) return false;
        String local = email.substring(0, at);
        String domain = email.substring(at + 1);
        return !local.startsWith(".") && !local.endsWith(".") && !local.contains("..")
                && local.matches("[\\p{L}\\p{N}.!#$%&'*+/=?^_`{|}~-]+")
                && domain.matches("(?:[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]{0,61}[\\p{L}\\p{N}])?\\.)+[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]{0,61}[\\p{L}\\p{N}])?");
    }

    // Stored accounts may predate the current registration rules.
    boolean restoreUser(User user) {
        if (user == null || user.getUsername() == null || getUser(user.getUsername()) != null) return false;
        return users.add(user);
    }

    /**
     * Creates and adds an account; volunteer roles receive a pending background-check profile.
     * @param firstName account holder's first name
     * @param lastName account holder's last name
     * @param email contact email address
     * @param phoneNumber contact telephone number
     * @param address account holder's street address
     * @param username account username, matched without regard to case
     * @param password password text compared directly with the stored value; no hashing is performed
     * @param roles account roles that determine available actions
     * @param lastKnownLocation most recently reported location or address
     * @return true if the account was added; false if it is invalid or its username is taken
     */
    public boolean addUser(String firstName, String lastName, String email, String phoneNumber,
            String address, String username, String password, ArrayList<AccountRole> roles,
            String lastKnownLocation) {

        User user = new User(firstName, lastName, email, phoneNumber, address,
                username, password, roles, lastKnownLocation);

        if(user.hasRole(AccountRole.VOLUNTEER)) {
            user = new VolunteerProfile(user, new ArrayList<String>(), new ArrayList<String>(),
                                        BackgroundCheckStatus.PENDING, false,
                                        AvailabilityStatus.AVAILABLE);
        }
        return addUser(user);
    }

    /**
     * Saves all accounts in the shared user list to JSON.
     * @return true if the users JSON file was written successfully
     */
    public boolean save() { return DataWriter.saveUsers(users); }
}
