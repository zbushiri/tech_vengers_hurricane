package model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The facade for the Gamecock Relief Network. A UI only needs this class:
 * it loads and saves the data, keeps track of who is logged in, and passes
 * each action on to UserList, ShelterList and ReliefRequestCatalog.
 * 
 * DataLoader and DataWriter are used through their static methods, since
 * both are utility classes that cannot be created with new.
 * @author Team Tech-vengers
 * @author nate sheffield
 */
public class HurricaneReliefApp {
    /** Starting point used when no valid volunteer departure address is saved. */
    public static final String DEFAULT_DEPARTURE_ADDRESS = "1400 Greene Street, Columbia, SC 29208";
    private UserList userList;
    private ShelterList shelterList;
    private ReliefRequestCatalog reliefRequestCatalog;
    private ArrayList<HurricaneEvent> hurricanes;
    private User currentUser;
    private final location.RoutingService routes;

    /**
     * Creates the application facade using the live mapping service.
     */
    public HurricaneReliefApp() { this(location.MapTools.getInstance()); }

    /**
     * Creates the facade with an interchangeable driving-route provider.
     * @param routes driving distances and directions for matching and exports
     */
    public HurricaneReliefApp(location.RoutingService routes) {
        this.routes = java.util.Objects.requireNonNull(routes);
        userList = UserList.getInstance();
        shelterList = ShelterList.getInstance();
        reliefRequestCatalog = ReliefRequestCatalog.getInstance();
        hurricanes = new ArrayList<>();
        currentUser = null;
    }

    /**
     * Gets the app ready to use by loading everything from the JSON files.
     */
    public void initialize() {
        loadData();
    }

    /**
     * Reads users, shelters, requests and hurricanes from the JSON files.
     * Users load first so shelters can find their operators. Users, shelters and
     * requests that are already loaded are kept; hurricanes are always reread.
     */
    public void loadData() {
        DataWriter.beginLoad();
        userList = DataLoader.getUsers();
        shelterList = DataLoader.getShelters();
        reliefRequestCatalog = DataLoader.getRequests();
        hurricanes = DataLoader.getHurricanes();
        DataWriter.finishLoad();
        for (User user : userList.getUsers()) {
            VolunteerProfile profile = user.getVolunteerProfile();
            if (profile != null && profile.getAvailabilityStatus() == AvailabilityStatus.ON_ASSIGNMENT
                    && reliefRequestCatalog.getRequests().stream().noneMatch(request ->
                            request.isOpen() && request.getAssignedVolunteer() == profile)) {
                profile.setAvailability(AvailabilityStatus.AVAILABLE);
            }
        }
        System.out.println("Data loaded: " + userList.getUsers().size() + " users, "
                + shelterList.getShelters().size() + " shelters, "
                + reliefRequestCatalog.getRequests().size() + " requests, "
                + hurricanes.size() + " hurricanes.");
    }

    /**
     * Writes users, shelters and requests back to the JSON files.
     * @return true only if users, shelters and requests were all saved successfully
     */
    public boolean saveData() {
        return DataWriter.saveState(userList.getUsers(), shelterList.getShelters(), reliefRequestCatalog.getRequests());
    }

    public boolean hasSaveConflict() { return DataWriter.hasSaveConflict(); }

    /**
     * Authenticates an account and makes it the current user.
     * @param username account username, matched without regard to case
     * @param password password text compared directly with the stored value; no hashing is performed
     * @return true if the credentials matched an account; false otherwise
     */
    public synchronized boolean login(String username, String password) {
        User user = userList.getUser(username, password);
        if (user == null) {
            return false;
        }
        currentUser = user;
        return true;
    }

    /**
     * Finds open shelters within the specified driving distance.
     * @param location full street address where help is needed
     * @param maxDistance maximum driving distance in miles
     * @return eligible shelters ordered by driving distance
     */
    public ArrayList<Shelter> searchByProximity(String location, double maxDistance) {
        return shelterList.searchByProximity(location, maxDistance, routes);
    }

    /**
     * Logs out the current user and clears the active session.
     */
    public synchronized void logout() {
        if (currentUser == null) {
            System.out.println("No user is currently logged in.");
            return;
        }
        currentUser.logout();
        currentUser = null;
    }
    /**
     * Returns every shelter so a screen can list or map them.
     * @return the loaded shelters
     */
    public ArrayList<Shelter> getShelters() {
        return shelterList.getShelters();
    }

    /**
     * Returns the current user.
     * @return the current user
     */
    public User getCurrentUser() {
        return currentUser;
    }

    /**
     * Checks whether an account is currently signed in.
     * @return true if there is a current user
     */
    public boolean isLoggedIn() {
        return currentUser != null;
    }

    /**
     * Creates an account through AccountFactory and adds it to UserList.
     * See AccountFactory for the keys details can hold.
     * 
     * @return true if the new account was added; false if required fields are missing or the username is taken
     * @param role account role to create or check
     * @param details account fields described in {@link AccountFactory}
     */
    public boolean createAccount(AccountRole role, Map<String, ?> details) {
        User user = AccountFactory.createAccount(role, details);
        if (user == null) {
            System.out.println("A role, username and password are required.");
            return false;
        }
        if (!userList.addUser(user)) {
            System.out.println("Account details are invalid or the username is already taken.");
            return false;
        }
        System.out.println("Account created successfully for user: " + user.getUsername());
        return true;
    }
    /**
     * The result of updating the signed-in account.
     */
    public enum ProfileUpdateResult {
        SAVED, INVALID_EMAIL, INVALID_PHONE, INVALID_ADDRESS, INVALID_BIRTH_DATE, INVALID_FAMILY, EMAIL_TAKEN, SAVE_FAILED
    }

    /** Volunteer-controlled fields saved with the rest of the account profile. */
    public record VolunteerDetails(List<String> skills, List<String> equipment, boolean transportationAccess) {}

    public synchronized ProfileUpdateResult updateProfile(String email, String phone, String address) {
        User user = currentUser;
        return user == null ? ProfileUpdateResult.SAVE_FAILED
                : updateProfile(email, phone, address, user.getBirthDate(), user.getAssociatedPeople());
    }

    public ProfileUpdateResult updateProfile(String email, String phone, String address,
            LocalDate birthDate, List<Person> family) {
        return updateProfile(email, phone, address, birthDate, family, null);
    }

    public synchronized ProfileUpdateResult updateProfile(String email, String phone, String address,
            LocalDate birthDate, List<Person> family, VolunteerDetails volunteerDetails) {
        User user = currentUser;
        if (user == null) return ProfileUpdateResult.SAVE_FAILED;
        if ((birthDate != null || user.getBirthDate() != null) && !Person.isValidBirthDate(birthDate)) {
            return ProfileUpdateResult.INVALID_BIRTH_DATE;
        }
        ArrayList<Person> previousFamily = user.getAssociatedPeople();
        if (family == null || (family != previousFamily && family.stream().anyMatch(person -> person == null
                || person.getFirstName() == null || person.getFirstName().isBlank()
                || person.getLastName() == null || person.getLastName().isBlank()
                || (!Person.isValidBirthDate(person.getBirthDate()) && !previousFamily.contains(person))))) {
            return ProfileUpdateResult.INVALID_FAMILY;
        }
        TripContact contact = new TripContact("", phone, email);
        email = contact.email();
        phone = contact.phone();
        address = address == null ? "" : address.strip();
        if (!UserList.isValidEmail(email)) return ProfileUpdateResult.INVALID_EMAIL;
        if (!contact.hasValidPhone()) return ProfileUpdateResult.INVALID_PHONE;
        location.Address postalAddress = location.Address.fromString(address);
        if (!address.isEmpty() && (postalAddress == null || !postalAddress.hasPostalFormat())) {
            return ProfileUpdateResult.INVALID_ADDRESS;
        }
        String updatedEmail = email;
        boolean emailTaken = userList.getUsers().stream()
                .anyMatch(other -> other != user && (updatedEmail.equalsIgnoreCase(other.getEmail())
                        || updatedEmail.equalsIgnoreCase(other.getUsername())));
        if (emailTaken) return ProfileUpdateResult.EMAIL_TAKEN;

        String previousEmail = user.getEmail();
        String previousPhone = user.getPhoneNumber();
        String previousAddress = user.getAddress();
        user.setEmail(email);
        user.setPhoneNumber(phone);
        user.setAddress(address);
        LocalDate previousBirthDate = user.getBirthDate();
        user.setBirthDate(birthDate);
        user.setAssociatedPeople(new ArrayList<>(family));

        VolunteerProfile volunteer = volunteerDetails == null ? null : user.getVolunteerProfile();
        VolunteerDetails previousVolunteerDetails = null;
        if (volunteer != null) {
            previousVolunteerDetails = new VolunteerDetails(
                    volunteer.getSkills(), volunteer.getEquipment(), volunteer.hasTransportationAccess());
            volunteer.setSkills(cleanVolunteerItems(volunteerDetails.skills()));
            volunteer.setEquipment(cleanVolunteerItems(volunteerDetails.equipment()));
            volunteer.setTransportationAccess(volunteerDetails.transportationAccess());
        }

        if (userList.save()) return ProfileUpdateResult.SAVED;
        user.setEmail(previousEmail);
        user.setPhoneNumber(previousPhone);
        user.setAddress(previousAddress);
        user.setBirthDate(previousBirthDate);
        user.setAssociatedPeople(previousFamily);
        if (previousVolunteerDetails != null) {
            volunteer.setSkills(previousVolunteerDetails.skills());
            volunteer.setEquipment(previousVolunteerDetails.equipment());
            volunteer.setTransportationAccess(previousVolunteerDetails.transportationAccess());
        }
        return ProfileUpdateResult.SAVE_FAILED;
    }

    private static List<String> cleanVolunteerItems(List<String> items) {
        if (items == null) return new ArrayList<>();
        return new ArrayList<>(items.stream().filter(Objects::nonNull)
                .map(String::strip).filter(item -> !item.isEmpty()).toList());
    }

    /** Results of registering a new account. */
    public enum RegistrationResult {
        CREATED, INVALID_DETAILS, INVALID_EMAIL, INVALID_PASSWORD, INVALID_ADDRESS, INVALID_PHONE,
        INVALID_BIRTH_DATE, USERNAME_TAKEN, EMAIL_TAKEN, SAVE_FAILED
    }

    /**
     * Registers an account and saves the user list before reporting success.
     * @param role the role of the account to create
     * @param details the details of the account to create
     * @return the result of the registration attempt
     */
    public RegistrationResult registerAccount(AccountRole role, Map<String, ?> details) {
        if (details == null) return RegistrationResult.INVALID_DETAILS;
        if (!(details.get("password") instanceof String password) || !PasswordRules.isValid(password)
                || !password.equals(password.strip())) return RegistrationResult.INVALID_PASSWORD;
        Object address = details.get("address");
        if (address != null && !address.toString().isBlank() && !validAddress(address.toString())) {
            return RegistrationResult.INVALID_ADDRESS;
        }
        User user = AccountFactory.createAccount(role, details);
        if (user == null) return RegistrationResult.INVALID_DETAILS;
        String email = user.getEmail();
        if (!UserList.isValidEmail(email)) return RegistrationResult.INVALID_EMAIL;
        if (!new TripContact("", user.getPhoneNumber(), "").hasValidPhone()) return RegistrationResult.INVALID_PHONE;
        LocalDate birthDate = Person.parseBirthDate(java.util.Objects.toString(details.get("birthDate"), ""));
        if (birthDate == null) return RegistrationResult.INVALID_BIRTH_DATE;
        user.setBirthDate(birthDate);
        if (userList.getUser(user.getUsername()) != null || userList.getUserByEmail(user.getUsername()) != null) {
            return RegistrationResult.USERNAME_TAKEN;
        }
        if (userList.getUserByEmail(email) != null || userList.getUser(email) != null) {
            return RegistrationResult.EMAIL_TAKEN;
        }
        if (!userList.addUser(user)) return RegistrationResult.INVALID_DETAILS;
        if (userList.save()) return RegistrationResult.CREATED;

        userList.getUsers().remove(user);
        return RegistrationResult.SAVE_FAILED;
    }

    /**
     * Creates an account from the original terminal UI fields.
     * @param firstName account holder's first name
     * @param lastName account holder's last name
     * @param email contact email address
     * @param phoneNumber contact telephone number
     * @param address account holder's street address
     * @param username account username, matched without regard to case
     * @param password password text compared directly with the stored value; no hashing is performed
     * @param roles account roles that determine available actions
     * @param lastKnownLocation most recently reported location or address
     * @return true if the new account was added; false if required fields are missing or the username is taken
     */
    public boolean createAccount(String firstName, String lastName, String email,
            String phoneNumber, String address, String username, String password,
            ArrayList<AccountRole> roles, String lastKnownLocation) {
        return userList.addUser(firstName, lastName, email, phoneNumber, address,
                username, password, roles, lastKnownLocation);
    }

    /**
     * Submits a request for the logged in user. The catalog checks for
     * duplicates at the same location and sets the priority. The request is
     * linked to the active hurricane, if there is one.
     * 
     * @return false if nobody is logged in or the details are missing
     * @param type kind of relief assistance requested
     * @param description description of the household situation and requested help
     * @param location full street address where help is needed
     * @param numberOfPeopleNeeded number of people needing assistance
     */
    public boolean submitReliefRequest(RequestType type, String description, String location,
                                       int numberOfPeopleNeeded) {
        if (currentUser == null) {
            System.out.println("You must be logged in to submit a relief request.");
            return false;
        }
        if (type == null || description == null || description.trim().isEmpty() || location == null || location.trim().isEmpty() || numberOfPeopleNeeded < 1) {
            System.out.println("A request needs a type, a location and at least one person.");
            return false;
        }
        ReliefRequest request = new ReliefRequest(type, description, location.trim(), numberOfPeopleNeeded);
        request.setSubmittedBy(currentUser);
        request.setForHurricane(getActiveHurricane());
        currentUser.submitReliefRequest(request);
        System.out.println("Relief request submitted with " + request.getPriority() + " priority.");
        if (request.getIsDuplicateOf() != null) {
            System.out.println("A similar request at this location is already open.");
        }
        return true;
    }

    /**
     * Finds shelters near a location. With no location, the logged in
     * user's own location or address is used.
     * @param location full street address where help is needed
     * @param radiusMiles maximum driving distance in miles when an explicit address is provided
     * @return open shelters within the driving radius, ordered by distance; a blank location uses the current user and the default radius
     */
    public List<Shelter> findNearestShelters(String location, double radiusMiles) {
        if ((location == null || location.trim().isEmpty()) && currentUser != null) {
            return searchByProximity(currentUser.getDepartureAddress(), ShelterList.DEFAULT_RADIUS_MILES);
        }
        return searchByProximity(location, radiusMiles);
    }

    
    /**
     * Marks the signed-in user safe and records the update time.
     * @return true if the user was marked safe, false otherwise
     */
    public void markSafe() {
        if (currentUser == null) {
            System.out.println("No user is currently logged in.");
            return;
        }
        currentUser.markSafe();
        System.out.println("Safety status updated to SAFE for user: " + currentUser.getUsername());
    }

    /** Records the signed-in user's unsafe status. */
    public void markUnsafe() {
        if (currentUser != null) currentUser.reportSafety(SafetyStatusType.UNSAFE);
    }

    /**
     * Returns the active hurricane.
     * @return the first ACTIVE hurricane, or null if none is active
     */
    public HurricaneEvent getActiveHurricane() {
        for (HurricaneEvent hurricane : hurricanes) {
            if (hurricane.getStatus() == EventStatus.ACTIVE) {
                return hurricane;
            }
        }
        return null;
    }

    /**
     * Returns the hurricanes.
     * @return the hurricanes
     */
    public List<HurricaneEvent> getHurricanes() {
        return hurricanes;
    }

    /**
     * Returns the open requests by urgency.
     * @return the open requests by urgency
     */
    public List<ReliefRequest> getOpenRequestsByUrgency() {
        return reliefRequestCatalog.getOpenRequestsByUrgency();
    }

    /**
     * Returns the open requests for volunteers.
     * @return the open requests for volunteers
     */
    public List<ReliefRequest> getOpenRequestsForVolunteers() {
        return isVerifiedVolunteer() ? reliefRequestCatalog.getOpenRequestsForVolunteers() : List.of();
    }

    /**
     * Lets the logged in volunteer claim a request.
     * 
     * @return false if the user is not a volunteer or cannot take the request
     * @param requestId unique identifier of the relief request
     */
    public boolean claimRequest(UUID requestId) {
        if (currentUser == null || !(currentUser.getRoles().contains(AccountRole.VOLUNTEER))) {
            System.out.println("Only volunteers can claim requests.");
            return false;
        }
        VolunteerProfile volunteer = currentUser.getVolunteerProfile();
        if (volunteer == null) return false;
        if (!volunteer.canClaimRequests()) {
            System.out.println("You must be available and have a verified background check to claim requests.");
            return false;
        }
        if (hasActiveAssignment()) {
            System.out.println("Complete your active assignment before claiming another request.");
            return false;
        }
        if (!reliefRequestCatalog.claimRequest(requestId, volunteer)) {
            System.out.println("That request is no longer open.");
            return false;
        }
        System.out.println("Request claimed. Thank you for helping!");
        return true;
    }

    /**
     * Checks whether the logged-in volunteer still has a claimed request that is not finished.
     * A volunteer must complete that assignment before claiming another request.
     * @return true when the volunteer has an assigned or in-progress request
     */
    public boolean hasActiveAssignment() {
        return !getMyAssignments().isEmpty();
    }

    /**
     * Lists volunteers awaiting a background-check review.
     * @return pending volunteers, or an empty list for residents and signed-out users
     */
    public List<User> getPendingVolunteers() {
        if (!canVerifyVolunteers()) return List.of();
        return userList.getUsers().stream().filter(user -> user.getVolunteerProfile() != null
                && user.getVolunteerProfile().getBackgroundCheckStatus() == BackgroundCheckStatus.PENDING).toList();
    }

    /**
     * Updates shelter status and services for a signed-in volunteer.
     * @param shelter an existing shelter
     * @param status selected operating status
     * @param services selected accommodations
     * @return true when the update was authorized and applied
     */
    public synchronized boolean updateShelter(Shelter shelter, ShelterStatus status, List<Accommodation> services) {
        if (!getManagedShelters().contains(shelter) || status == null || services == null
                || services.stream().anyMatch(java.util.Objects::isNull)) return false;
        if (!shelter.updateStatus(status, currentUser)) return false;
        shelter.setAccommodations(new ArrayList<>(services));
        return true;
    }

    public enum ShelterSaveResult { SAVED, REJECTED, SAVE_FAILED }

    public synchronized ShelterSaveResult saveShelterAvailability(Shelter shelter,
            ShelterStatus status, int capacity, int occupancy) {
        if (!getManagedShelters().contains(shelter) || status == null || capacity < 0
                || occupancy < shelter.getOccupants().size() || occupancy > capacity
                || (status == ShelterStatus.FULL && occupancy < capacity)) return ShelterSaveResult.REJECTED;

        int previousCapacity = shelter.getCapacity();
        int previousOccupancy = shelter.getOccupancy();
        ShelterStatus previousStatus = shelter.getStatus();
        var previousUpdate = shelter.getLastUpdated();
        applyAvailability(shelter, status, capacity, occupancy);
        shelter.setLastUpdated(java.time.LocalDateTime.now());
        if (shelterList.save()) return ShelterSaveResult.SAVED;

        applyAvailability(shelter, previousStatus, previousCapacity, previousOccupancy);
        shelter.setStatus(previousStatus);
        shelter.setLastUpdated(previousUpdate);
        return ShelterSaveResult.SAVE_FAILED;
    }

    private static void applyAvailability(Shelter shelter, ShelterStatus status, int capacity, int occupancy) {
        if (capacity < shelter.getOccupancy()) shelter.setOccupancy(occupancy);
        shelter.setCapacity(capacity);
        shelter.setOccupancy(occupancy);
        shelter.setStatus(status == ShelterStatus.OPEN && occupancy >= capacity ? ShelterStatus.FULL : status);
    }

    public synchronized ShelterSaveResult saveShelterServices(Shelter shelter, List<Accommodation> services) {
        if (!getManagedShelters().contains(shelter) || services == null
                || services.stream().anyMatch(java.util.Objects::isNull)) return ShelterSaveResult.REJECTED;
        List<Accommodation> previousServices = shelter.getAccommodations();
        var previousUpdate = shelter.getLastUpdated();
        shelter.setAccommodations(new ArrayList<>(services));
        shelter.setLastUpdated(java.time.LocalDateTime.now());
        if (shelterList.save()) return ShelterSaveResult.SAVED;

        shelter.setAccommodations(previousServices);
        shelter.setLastUpdated(previousUpdate);
        return ShelterSaveResult.SAVE_FAILED;
    }

    /** Saves a custom list for a managed shelter and restores the previous list if writing fails. */
    public synchronized ShelterSaveResult saveShelterBringItems(Shelter shelter, List<String> items) {
        if (!getManagedShelters().contains(shelter) || items == null
                || items.stream().anyMatch(java.util.Objects::isNull)) return ShelterSaveResult.REJECTED;

        var previousItems = shelter.bringItemsOverride();
        var previousUpdate = shelter.getLastUpdated();
        shelter.setBringItemsOverride(items.stream().map(String::strip).filter(item -> !item.isEmpty()).toList());
        shelter.setLastUpdated(java.time.LocalDateTime.now());
        if (shelterList.save()) return ShelterSaveResult.SAVED;

        shelter.setBringItemsOverride(previousItems);
        shelter.setLastUpdated(previousUpdate);
        return ShelterSaveResult.SAVE_FAILED;
    }

    /**
     * Records a completed background-check approval, as confirmed by a volunteer.
     * @param username volunteer account to verify
     * @return true when verification was applied
     */
    public boolean verifyVolunteer(String username) {
        if (currentUser == null || !canVerifyVolunteers()) {
            System.out.println("Only volunteers can verify volunteers.");
            return false;
        }
        User user = userList.getUser(username);
        if (user == null || !(user.getRoles().contains(AccountRole.VOLUNTEER))) {
            System.out.println("No volunteer was found with that username.");
            return false;
        }
        VolunteerProfile volunteer = user.getVolunteerProfile();
        if (volunteer == null || user == currentUser
                || volunteer.getBackgroundCheckStatus() != BackgroundCheckStatus.PENDING) return false;
        volunteer.setBackgroundCheckStatus(BackgroundCheckStatus.VERIFIED);
        System.out.println("Background check verified for " + user.getUsername() + ".");
        return true;
    }

    /** Verifies a pending volunteer and persists the decision before reporting success. */
    public synchronized boolean verifyAndSaveVolunteer(String username) throws java.io.IOException {
        if (!verifyVolunteer(username)) return false;
        if (userList.save()) return true;
        userList.getUser(username).getVolunteerProfile().setBackgroundCheckStatus(BackgroundCheckStatus.PENDING);
        throw new java.io.IOException(hasSaveConflict()
                ? "Another app session saved newer data. Reopen the app before verifying again."
                : "Could not save verification. Please try again.");
    }

    /**
     * Checks whether the current account may verify volunteer background checks.
     * @return true if the current user is a volunteer
     */
    public boolean canVerifyVolunteers() {
        return isVerifiedVolunteer();
    }

    /**
     * Completes a request only for a volunteer after any required shelter check-in.
     * @param requestId unique identifier of the relief request
     * @return true if the authorized user completed an active assignment.
     */
    public synchronized boolean completeRequest(UUID requestId) {
        if (currentUser == null || (!currentUser.hasRole(AccountRole.VOLUNTEER))) {
            System.out.println("Only volunteers can complete requests.");
            return false;
        }
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        if (request == null || !request.completeRequest(currentUser)) {
            System.out.println(" The request must be active and any shelter check-in completed.");
            return false;
        }
        System.out.println("Request Complete (saved status: " + request.getStatus() + ").");
        return true;
    }

    /**
     * Finds the signed-in volunteer's assigned and in-progress requests.
     * @return current assignments, or an empty list when the user is not a volunteer
     */
    public ArrayList<ReliefRequest> getMyAssignments() {
        ArrayList<ReliefRequest> myAssignments = new ArrayList<>();
        if (currentUser == null || !(currentUser.getRoles().contains(AccountRole.VOLUNTEER))) {
            return myAssignments;
        }


        for (ReliefRequest request : reliefRequestCatalog.getRequests()) {
              VolunteerProfile volunteer = request.getAssignedVolunteer();
            if (volunteer != null &&
                volunteer.getUserId().equals(currentUser.getUserId()) &&
                (request.getStatus() == RequestStatus.ASSIGNED
                || request.getStatus() == RequestStatus.IN_PROGRESS)) {
                myAssignments.add(request);
            }
        }
        return myAssignments;
    }
    /**
     * Includes request history. Legacy requests without an owner belong to nobody.
     * @return the my requests
     */
    public ArrayList<ReliefRequest> getMyRequests() {
        ArrayList<ReliefRequest> result = new ArrayList<>();
        if (currentUser == null) return result;
        for (ReliefRequest request : reliefRequestCatalog.getRequests()) {
            User owner = request.getSubmittedBy();
            if (owner != null && owner.getUserId().equals(currentUser.getUserId())) {
                result.add(request);
            }
        }
        return result;
    }

    /**
     * Cancels an open request owned by the signed-in user.
     * @param requestId unique identifier of the relief request
     * @return true if the owner cancelled an open request; false if it was missing, closed or owned by someone else
     */
    public synchronized boolean cancelRequest(UUID requestId) {
        if (currentUser == null) return false;
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        if (!canCancelRequest(request)) {
            System.out.println("You can only cancel your own open requests before check-in.");
            return false;
        }
        request.cancel();
        System.out.println("Request cancelled.");
        return true;
    }

    /**
     * Starts work on the signed-in volunteer's assigned request.
     * @param requestId unique identifier of the relief request
     * @return true if the assignment changed to IN_PROGRESS; false if it could not be started
     */
    public synchronized boolean startRequest(UUID requestId) {
        if (currentUser == null) return false;
        VolunteerProfile volunteer = currentUser.getVolunteerProfile();
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        if (volunteer == null || request == null || !request.startRequest(volunteer)) {
            System.out.println("You can only start your own assigned requests.");
            return false;
        }
        System.out.println("Request is now in progress.");
        return true;
    }
     
    /**
     * Lets the signed-in volunteer mark their in-progress trip as complete.
     * @param requestId unique identifier of the relief request
     * @return true if the request is now FULFILLED; false if it could not be finished
     */
    public synchronized boolean finishRequest(UUID requestId) {
        if (currentUser == null) return false;
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        return request != null && request.finishByVolunteer(currentUser.getVolunteerProfile());
    }

    /**
     * Submits a named household with explicit medical needs and accompanying pets.
     * @param type kind of help
     * @param description household situation
     * @param location pickup address
     * @param people household members including the account holder
     * @param pets accompanying animals
     * @param medicalNeeds medical assistance required
     * @return created request, or null if validation or authentication fails
     */
    public ReliefRequest submitHouseholdRequest(RequestType type, String description, String location,
            List<Person> people, List<Pet> pets, String medicalNeeds) {
        return submitHouseholdRequest(type, description, location, people, pets, medicalNeeds, null);
    }

    /** Submits a request using an email or callback number supplied by the resident. */
    public synchronized ReliefRequest submitHouseholdRequest(RequestType type, String description, String location,
            List<Person> people, List<Pet> pets, String medicalNeeds, String phone, String email) {
        User resident = currentUser;
        if (resident == null) return null;
        TripContact contact = TripContact.fromAccount(resident, phone, email).withDefaultEmail(resident.getEmail());
        if (!contact.hasContactMethod() || !contact.hasValidPhone() || !contact.hasValidEmail()) return null;
        return submitHouseholdRequest(type, description, location, people, pets, medicalNeeds, contact);
    }

    /** Updates a submitted request, retaining the original details if the save fails. */
    public synchronized boolean editAndSaveRequest(ReliefRequest request, RequestType type, String description,
            String address, List<Person> people, List<Pet> pets, String medical, TripContact contact)
            throws java.io.IOException {
        if (request == null || reliefRequestCatalog.getRequest(request.getRequestId()) != request
                || !canEditRequest(request) || type == null || !validAddress(address)
                || description == null || description.isBlank() || people == null || people.isEmpty()
                || contact == null || !contact.hasContactMethod()
                || !contact.hasValidPhone() || !contact.hasValidEmail()) return false;

        var previous = new ReliefRequest(request);
        request.setType(type);
        request.setLocation(address);
        request.setDescription(description);
        request.setFamilyMembers(people);
        request.setNumberOfPeopleNeeded(people.size());
        if (pets != null) request.setPets(pets);
        request.setMedicalNeeds(medical);
        request.setTripContact(contact);
        if (saveData()) return true;

        request.setType(previous.getType());
        request.setLocation(previous.getLocation());
        request.setDescription(previous.getDescription());
        request.setFamilyMembers(previous.getFamilyMembers());
        request.setNumberOfPeopleNeeded(previous.getNumberOfPeopleNeeded());
        request.restorePets(previous.getPets());
        request.setNumberOfAnimals(previous.getNumberOfAnimals());
        request.setAnimalNotes(previous.getAnimalNotes());
        request.setMedicalNeeds(previous.getMedicalNeeds());
        request.setTripContact(previous.getTripContact());
        request.setPriority(previous.getPriority());
        throw requestSaveFailure();
    }

    /** Submits a new request only if it can also be saved. */
    public synchronized ReliefRequest submitAndSaveHouseholdRequest(RequestType type, String description, String location,
            List<Person> people, List<Pet> pets, String medicalNeeds, String phone, String email) throws java.io.IOException {
        ReliefRequest request = submitHouseholdRequest(type, description, location, people, pets, medicalNeeds, phone, email);
        if (request == null || saveData()) return request;
        reliefRequestCatalog.getRequests().remove(request);
        throw requestSaveFailure();
    }

    private ReliefRequest submitHouseholdRequest(RequestType type, String description, String location,
            List<Person> people, List<Pet> pets, String medicalNeeds, TripContact contact) {
        if (currentUser == null || type == null || description == null || description.isBlank()
                || location == null || !validAddress(location) || people == null || people.isEmpty() || pets == null
                || people.stream().anyMatch(p -> p == null || p.getAge() < 0 || p.getAge() > 120
                        || p.getFirstName() == null || p.getFirstName().isBlank()
                        || p.getLastName() == null || p.getLastName().isBlank()) || pets.stream().anyMatch(java.util.Objects::isNull)) return null;
        ReliefRequest request = new ReliefRequest(type, description, location.trim(), people.size());
        request.setFamilyMembers(people);
        request.setPets(pets);
        request.setMedicalNeeds(medicalNeeds);
        request.setTripContact(contact);
        request.setForHurricane(getActiveHurricane());
        currentUser.submitReliefRequest(request);
        return request;
    }

    /**
     * Ranks open requests by nearby specialty match, then priority and distance.
     * Already assigned work remains visible with the assignee's name in the UI.
     * @return explained recommendations for the current volunteer
     */
    public List<RequestRecommendation> getRecommendedRequests() {
        if (!isVerifiedVolunteer()) return List.of();
        VolunteerProfile volunteer = currentUser.getVolunteerProfile();
        String departure = volunteer.getDepartureAddress();
        List<RequestRecommendation> result = new ArrayList<>();
        double radiusMeters = ShelterList.DEFAULT_RADIUS_MILES * ShelterList.METERS_PER_MILE;
        for (ReliefRequest request : reliefRequestCatalog.getOpenRequestsByUrgency()) {
            boolean specialty = volunteer.getSkills().stream().anyMatch(skill -> skill.equalsIgnoreCase(request.getType().name()));
            double distance = Double.POSITIVE_INFINITY;
            String explanation;
            try {
                distance = routes.route(location.Address.fromString(departure), location.Address.fromString(request.getLocation())).distanceMeters();
                explanation = specialty && distance <= radiusMeters ? String.format(java.util.Locale.ROOT,
                        "Matches your %s specialty; nearby at %.1f driving miles.", request.getType().name().toLowerCase(java.util.Locale.ROOT), distance / ShelterList.METERS_PER_MILE)
                        : "No nearby specialty match.";
            } catch (java.io.IOException e) { explanation = "Driving distance unavailable; proximity cannot be verified."; }
            boolean recommended = specialty && distance <= radiusMeters && request.isClaimable();
            result.add(new RequestRecommendation(request, recommended, explanation, distance));
        }
        result.sort(java.util.Comparator.comparing(RequestRecommendation::recommended).reversed()
                .thenComparing(r -> r.request().getPriority(), java.util.Comparator.reverseOrder())
                .thenComparingDouble(RequestRecommendation::distanceMeters)
                .thenComparing(r -> r.request().getDateSubmitted()));
        return result;
    }

    /**
     * Finds the closest shelter by driving distance with room and required services.
     * @param request household needing shelter
     * @return closest eligible shelter, or null if none has room
     * @throws java.io.IOException if routes cannot be compared
     */
    public Shelter findShelter(ReliefRequest request) throws java.io.IOException {
        ArrayList<Accommodation> needs = new ArrayList<>();
        if (request.getNumberOfAnimals() > 0) needs.add(Accommodation.PET_FRIENDLY);
        if (!request.getMedicalNeeds().isBlank()) needs.add(Accommodation.MEDICAL_SUPPORT);
        return shelterList.findClosestShelter(location.Address.fromString(request.getLocation()), needs,
                request.getNumberOfPeopleNeeded(), request.getNumberOfAnimals(), routes);
    }

    /**
     * Selects a suitable shelter for the current volunteer's assignment.
     * @param requestId request being transported
     * @param shelter destination with room and required services
     * @return true if the destination was set
     */
    public synchronized boolean selectShelter(UUID requestId, Shelter shelter) {
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        if (request == null || currentUser == null || shelter == null || !shelterList.getShelters().contains(shelter)
                || !request.requiresShelterCheckIn() || request.getAssignedVolunteer() == null
                || !request.getAssignedVolunteer().getUserId().equals(currentUser.getUserId())
                || !request.isOpen() || !shelter.canAccommodate(request)) return false;
        if (shelterList.getShelters().stream().anyMatch(s -> s.hasAdmission(requestId))) return false;
        request.setDestinationShelterId(shelter.getShelterId());
        return true;
    }

    /**
     * Exports both trip legs for the signed-in volunteer's selected assignment.
     * @param requestId assigned household request
     * @param directory folder for uniquely named trip sheets
     * @return new UTF-8 text file
     * @throws java.io.IOException if routes or the output file are unavailable
     */
    public java.nio.file.Path exportTripSheet(UUID requestId, java.nio.file.Path directory) throws java.io.IOException {
        return writeTripSheet(requestId, directory, false).file();
    }

    /** The saved file and the route information used to write it. */
    public record TripSheetExport(java.nio.file.Path file, Shelter shelter, String departureAddress,
            location.RoutePlan firstLeg, location.RoutePlan secondLeg, ReliefRequest request) { }

    /**
     * Exports an assignment and returns its route information for the preview.
     * @param requestId assigned relief request
     * @param directory output directory
     * @return saved file, destination shelter if needed, and available directions
     * @throws java.io.IOException if the output file cannot be written
     */
    public TripSheetExport exportTripSheetPdf(UUID requestId, java.nio.file.Path directory)
            throws java.io.IOException {
        return writeTripSheet(requestId, directory, true);
    }

    private TripSheetExport writeTripSheet(UUID requestId, java.nio.file.Path directory, boolean pdf)
            throws java.io.IOException {
        ReliefRequest original;
        ReliefRequest request;
        User volunteer;
        Shelter shelter;
        String savedDeparture;
        synchronized (this) {
            original = reliefRequestCatalog.getRequest(requestId);
            volunteer = currentUser;
            shelter = exportDestination(original, volunteer);
            request = new ReliefRequest(original);
            request.setTripContact(original.getTripContact());
            savedDeparture = volunteer.getDepartureAddress();
        }
        location.Address departure = location.Address.fromString(savedDeparture);
        boolean defaultDeparture = departure == null || !departure.hasPostalFormat();
        if (defaultDeparture) departure = location.Address.fromString(DEFAULT_DEPARTURE_ADDRESS);
        String printedDeparture = departure.toString() + (defaultDeparture ? " (USC default)" : "");
        location.Address stop = location.Address.fromString(request.getLocation());
        location.RoutePlan firstLeg = tripLeg(departure, stop);
        location.RoutePlan secondLeg = shelter == null ? null
                : tripLeg(stop, location.Address.fromString(shelter.getAddress()));
        synchronized (this) {
            if (currentUser != volunteer || !java.util.Objects.equals(savedDeparture, volunteer.getDepartureAddress())
                    || exportDestination(original, volunteer) != shelter
                    || !java.util.Objects.equals(original.getLocation(), request.getLocation())
                    || !original.getFamilyMembers().equals(request.getFamilyMembers())
                    || !original.getPets().equals(request.getPets())
                    || !original.getTripContact().equals(request.getTripContact())) {
                throw new IllegalStateException("The assignment changed while directions were loading. Open the trip sheet again.");
            }
            java.nio.file.Path file = pdf
                    ? TripSheetPdf.save(request, shelter, printedDeparture, firstLeg, secondLeg, directory)
                    : DataWriter.saveTripSheet(request, shelter, printedDeparture, firstLeg, secondLeg, directory);
            return new TripSheetExport(file, shelter, printedDeparture, firstLeg, secondLeg, request);
        }
    }

    private Shelter exportDestination(ReliefRequest request, User volunteer) {
        if (request == null || volunteer == null || !request.isOpen()
                || request.getAssignedVolunteer() != volunteer) {
            throw new IllegalStateException("Only the assigned volunteer can export an active trip.");
        }
        if (!request.requiresShelterCheckIn()) return null;
        Shelter shelter = shelterList.getShelters().stream()
                .filter(item -> item.getShelterId().equals(request.getDestinationShelterId()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Select a shelter first."));
        if (!shelter.hasAdmission(request.getRequestId()) && !shelter.canAccommodate(request)) {
            throw new IllegalStateException("This shelter can no longer accept the household. Choose another before exporting.");
        }
        return shelter;
    }

    private location.RoutePlan tripLeg(location.Address from, location.Address to) {
        if (from == null || to == null) return null;
        try {
            return routes.route(from, to);
        } catch (java.io.IOException unavailable) {
            return null;
        }
    }

    /**
     * Returns the managed shelters.
     * @return the shelters available for volunteer management
     */
    public List<Shelter> getManagedShelters() {
        if (!isVerifiedVolunteer()) {
            return List.of();
        }

        return List.copyOf(shelterList.getShelters());
    }

    public boolean isVerifiedVolunteer() {
        VolunteerProfile profile = currentUser == null ? null : currentUser.getVolunteerProfile();
        return profile != null && profile.getBackgroundCheckStatus() == BackgroundCheckStatus.VERIFIED;
    }

    public boolean canEditRequest(ReliefRequest request) {
        return canCancelRequest(request) && request.getStatus() == RequestStatus.SUBMITTED;
    }

    public boolean canCancelRequest(ReliefRequest request) {
        return currentUser != null && request != null && request.getSubmittedBy() == currentUser
                && request.isOpen() && !hasAdmission(request.getRequestId());
    }

    private boolean hasAdmission(UUID requestId) {
        return shelterList.getShelters().stream().anyMatch(shelter -> shelter.hasAdmission(requestId));
    }

    public synchronized boolean releaseAssignment(UUID requestId) {
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        return currentUser != null && request != null && !hasAdmission(requestId)
                && request.releaseAssignment(currentUser.getVolunteerProfile());
    }

    public enum RequestAction { CLAIM, START, COMPLETE, RETURN, CANCEL, SELECT_SHELTER, CHECK_IN }

    /** Applies a workflow change and restores the previous state if persistence fails. */
    public synchronized boolean saveRequestAction(UUID requestId, RequestAction action, Shelter shelter)
            throws java.io.IOException {
        ReliefRequest request = reliefRequestCatalog.getRequest(requestId);
        if (request == null) return false;
        if (action == RequestAction.CHECK_IN) return checkInAndSave(requestId, shelter);

        RequestStatus previousStatus = request.getStatus();
        UUID previousDestination = request.getDestinationShelterId();
        VolunteerProfile previousVolunteer = request.getAssignedVolunteer();
        VolunteerProfile affectedVolunteer = previousVolunteer != null ? previousVolunteer
                : currentUser == null ? null : currentUser.getVolunteerProfile();
        AvailabilityStatus previousAvailability = affectedVolunteer == null ? null
                : affectedVolunteer.getAvailabilityStatus();

        boolean applied = switch (action) {
            case CLAIM -> claimRequest(requestId);
            case START -> startRequest(requestId);
            case COMPLETE -> finishRequest(requestId);
            case RETURN -> releaseAssignment(requestId);
            case CANCEL -> cancelRequest(requestId);
            case SELECT_SHELTER -> selectShelter(requestId, shelter);
            case CHECK_IN -> throw new IllegalStateException("Check-in uses its own rollback.");
        };
        if (!applied) return false;
        if (saveData()) return true;

        request.restoreStatus(previousStatus);
        request.setDestinationShelterId(previousDestination);
        request.setAssignedVolunteer(previousVolunteer);
        if (affectedVolunteer != null) affectedVolunteer.setAvailability(previousAvailability);
        throw requestSaveFailure();
    }

    private boolean checkInAndSave(UUID requestId, Shelter shelter) throws java.io.IOException {
        if (shelter == null || !getManagedShelters().contains(shelter)) return false;

        synchronized (shelter) {
            int occupancy = shelter.getOccupancy();
            ShelterStatus status = shelter.getStatus();
            var admissions = shelter.getAdmissions();
            var updated = shelter.getLastUpdated();
            if (!checkIn(requestId, shelter)) return false;
            if (saveData()) return true;

            shelter.restoreAdmissions(admissions);
            shelter.setOccupancy(occupancy);
            shelter.setStatus(status);
            shelter.setLastUpdated(updated);
            throw requestSaveFailure();
        }
    }

    private java.io.IOException requestSaveFailure() {
        return new java.io.IOException(hasSaveConflict()
                ? "Another session saved newer data. Reopen the app before making further changes."
                : "The request change could not be saved. Try again.");
    }

    /**
     * Checks an assigned household into a shelter managed by the signed-in user.
     * @param requestId household request
     * @param shelter destination shelter
     * @return whether the volunteer checked the household in
     */
    public synchronized boolean checkIn(UUID requestId, Shelter shelter) {
        return shelter != null && getManagedShelters().contains(shelter)
                && shelter.checkIn(reliefRequestCatalog.getRequest(requestId), currentUser);
    }

    /** Checks full pickup-address syntax before accepting household details.
     * @param text the address text
     * @return true if the text is a valid address
     */
    private static boolean validAddress(String text) {
        var address = location.Address.fromString(text);
        return address != null && address.hasPostalFormat();
    }

}
