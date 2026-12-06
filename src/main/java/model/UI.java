package model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Presents interactive terminal menus and delegates user actions to {@link HurricaneReliefApp}.
 * @author Team Tech-vengers
 * @author nate sheffield
 */
public class UI {
    private Scanner scanner;

    /**
     * The main menu for the application.
     * @return true if the user wants to continue, false if they want to exit
     */
    private boolean startMenu() {
        System.out.println();
        System.out.println("1. Log in");
        System.out.println("2. Create an account");
        System.out.println("3. Find shelters");
        System.out.println("4. Exit");
        String choice = prompt("Choose an option: ");

        if (choice == null || choice.equals("4")) {
            return false;
        } else if (choice.equals("1")) {
            app.login(prompt("Username: "), prompt("Password: "));
        } else if (choice.equals("2")) {
            createAccountMenu();
        } else if (choice.equals("3")) {
            showShelters(app.findNearestShelters(prompt("Full address (street, city, ST ZIP): "), ShelterList.DEFAULT_RADIUS_MILES));
        } else {
            System.out.println("Please choose 1 to 4.");
        }
        return true;
    }

    /**
     * The home menu for the application.
     * @return true if the user wants to continue, false if they want to exit
     */
    private boolean homeMenu() {
        System.out.println();
        System.out.println("Logged in as " + app.getCurrentUser().getUsername());
        System.out.println("1. Submit a relief request");
        System.out.println("2. Find shelters near me");
        System.out.println("3. Mark myself safe");
        System.out.println("4. Hurricane information");
        if (app.isVerifiedVolunteer()) System.out.println("5. View open requests");
        System.out.println("6. Log out");
        System.out.println("7. Exit");
        if (app.canVerifyVolunteers()) {
            System.out.println("8. Verify a volunteer's background check");
        }
        if (app.getCurrentUser().getRoles().contains(AccountRole.VOLUNTEER)) {
            System.out.println("9. View my assignments");
        }
        System.out.println("10. View or cancel my requests");
        if (!app.getManagedShelters().isEmpty()) System.out.println("11. Manage shelter / check in / complete requests");
        String choice = prompt("Choose an option: ");

        if (choice == null || choice.equals("7")) {
            return false;
        } else if (choice.equals("1")) {
            submitRequestMenu();
        } else if (choice.equals("2")) {
            showShelters(app.findNearestShelters(null, ShelterList.DEFAULT_RADIUS_MILES));
        } else if (choice.equals("3")) {
            app.markSafe();
            saveChanges();
        } else if (choice.equals("4")) {
            showHurricane();
        } else if (choice.equals("5") && app.isVerifiedVolunteer()) {
            openRequestsMenu();
        } else if (choice.equals("6")) {
            app.logout();
        } else if (choice.equals("8") && app.canVerifyVolunteers()) {
            if (app.verifyVolunteer(prompt("Volunteer's username: "))) saveChanges();
        } else if (choice.equals("9") && app.getCurrentUser().getRoles().contains(AccountRole.VOLUNTEER)) {
            myAssignmentsMenu();
        } else if (choice.equals("10")) {
            myRequestsMenu();
        } else if (choice.equals("11") && !app.getManagedShelters().isEmpty()) {
            manageShelterMenu();
        } else {
            System.out.println("Please choose one of the displayed options.");
        }
        return true;
    }
    /**
     * The menu for creating a new account.
     * Keeps asking for a password until it meets {@link PasswordRules}.
     * @return true if the account was created successfully, false otherwise
     */
    private void createAccountMenu() {
        Map<String, String> details = new HashMap<>();
        details.put("username", prompt("Choose a username: "));
        String password = prompt("Choose a password: ");
        while (!PasswordRules.isValid(password)) {
            System.out.println(PasswordRules.MESSAGE);
            password = prompt("Choose a password: ");
        }
        details.put("password", password);
        details.put("firstName", prompt("First name: "));
        details.put("lastName", prompt("Last name: "));
        details.put("birthDate", prompt("Date of birth (YYYY-MM-DD): "));
        details.put("phoneNumber", prompt("Phone number: "));
        details.put("email", prompt("Email: "));
        details.put("address", prompt("Address: "));
        String roleChoice = prompt("Are you a 1. Resident or 2. Volunteer? ");

        AccountRole role = "2".equals(roleChoice) ? AccountRole.VOLUNTEER : AccountRole.RESIDENT;
        if (role == AccountRole.VOLUNTEER) {
            details.put("skills", prompt("Skills (comma separated): "));
            details.put("equipment", prompt("Equipment (comma separated): "));
            details.put("transportationAccess", String.valueOf("y".equalsIgnoreCase(prompt("Do you have transportation? (y/n) "))));
        }
        switch (app.registerAccount(role, details)) {
            case CREATED -> app.login(details.get("username"), details.get("password"));
            case INVALID_DETAILS -> System.out.println("Enter a username of at least six characters and complete the account details.");
            case INVALID_EMAIL -> System.out.println("Enter a valid email address.");
            case INVALID_PHONE -> System.out.println("Enter a US phone number with an area code, or leave it blank.");
            case INVALID_ADDRESS -> System.out.println("Enter an address as Street, City, State ZIP.");
            case INVALID_PASSWORD -> System.out.println(PasswordRules.MESSAGE);
            case INVALID_BIRTH_DATE -> System.out.println("Enter a valid date of birth in YYYY-MM-DD format.");
            case USERNAME_TAKEN -> System.out.println("That username is already in use.");
            case EMAIL_TAKEN -> System.out.println("That email is already in use.");
            case SAVE_FAILED -> printSaveFailure();
        }
    }
    /**
     * The menu for submitting a new request.
     * @return true if the request was submitted successfully, false otherwise
     */
    private void submitRequestMenu() {
        RequestType[] types = java.util.Arrays.stream(RequestType.values())
                .filter(type -> type != RequestType.HAZARD).toArray(RequestType[]::new);
        for (int i = 0; i < types.length; i++) {
            System.out.println((i + 1) + ". " + types[i]);
        }
        int typeChoice = number(prompt("What do you need? "));
        if (typeChoice < 1 || typeChoice > types.length) {
            System.out.println("Please choose one of the listed types.");
            return;
        }
        String description = prompt("Describe what you need: ");
        String location = prompt("Location: ");
        int people = number(prompt("How many people need help? "));
        if (people < 1 || people > 100) { System.out.println("Enter between 1 and 100 people."); return; }
        List<Person> family = new ArrayList<>();
        for (int i = 0; i < people; i++) {
            System.out.println("Person " + (i + 1) + " (include the account holder):");
            String first = prompt("First name: "); String last = prompt("Last name: ");
            int age = number(prompt("Age: ")); String needs = prompt("Special needs, or Enter for none: ");
            if (age < 0 || age > 120 || first == null || first.isBlank() || last == null || last.isBlank()) {
                System.out.println("Each person needs a name and valid age."); return;
            }
            family.add(new Person(first, last, age, new ArrayList<>(needs == null || needs.isBlank() ? List.of() : List.of(needs))));
        }
        int petCount = number(prompt("How many accompanying pets? (0 for none): "));
        if (petCount < 0 || petCount > 100) { System.out.println("Enter a valid pet count."); return; }
        List<Pet> pets = new ArrayList<>();
        for (int i = 0; i < petCount; i++) pets.add(new Pet(prompt("Pet name: "), prompt("Species (for example dog): ")));
        String medical = prompt("Medical assistance required, or Enter for none: ");
        User resident = app.getCurrentUser();
        String phone = requestContact("Callback phone", resident.getPhoneNumber());
        String email = prompt("Contact email (Enter to use your account email): ");
        TripContact contact = new TripContact("", phone, email).withDefaultEmail(resident.getEmail());
        if (!contact.hasValidPhone()) {
            System.out.println("Enter a US callback number with an area code, or leave it blank.");
            return;
        }
        if (!contact.hasContactMethod() || !contact.hasValidEmail()) {
            System.out.println("Enter a callback phone or a valid email address.");
            return;
        }
        ReliefRequest created = app.submitHouseholdRequest(types[typeChoice - 1], description, location, family, pets, medical,
                contact.phone(), contact.email());
        if (created != null && !saveChanges()) return;
        System.out.println(created == null ? "Request could not be submitted." : "Request submitted: " + created.getRequestId() + " [" + created.getPriority() + "]");
    }

    private String requestContact(String label, String accountValue) {
        String value = prompt(label + " (Enter to use your account, - to omit): ");
        if ("-".equals(value)) return "";
        return value == null || value.isBlank() ? accountValue : value;
    }

    /** Displays recommended requests with explanations and existing assignments.*/
    private void openRequestsMenu() {
        if (!app.isVerifiedVolunteer()) return;
        List<RequestRecommendation> recommendations = app.getRecommendedRequests();
        List<ReliefRequest> requests = recommendations.stream().map(RequestRecommendation::request).toList();
        if (requests.isEmpty()) { System.out.println("There are no open requests."); return; }
        for (int i = 0; i < requests.size(); i++) {
            ReliefRequest request = requests.get(i);
            System.out.println((i + 1) + ". " + requestSummary(request));
            RequestRecommendation match = recommendations.get(i);
            System.out.println("   " + (match.recommended() ? "RECOMMENDED: " : "") + match.explanation());
        }
        int choice = number(prompt("Open a request number, or Enter to return: "));
        if (choice < 1 || choice > requests.size()) return;
        ReliefRequest request = requests.get(choice - 1);
        showHousehold(request);
        if (request.isClaimable() && "y".equalsIgnoreCase(prompt("Claim this request? (y/n): "))
                && app.claimRequest(request.getRequestId())) saveChanges();
    }

    /** Formats the current status and makes the assigned volunteer visible. */
    private String requestSummary(ReliefRequest request) {
        return "[" + request.getPriority() + "] " + request.getType() + " at " + request.getLocation()
                + " (" + request.getStatus() + ")" + (request.getAssignedVolunteer() == null ? ""
                : "; assigned to " + request.getAssignedVolunteer().getUsername());
    }

    /** Prints names, ages, animals, medical needs and contact information.
     * @param request the request to summarize
     */
    private void showHousehold(ReliefRequest request) {
        System.out.println(requestSummary(request));
        request.getFamilyMembers().forEach(p -> System.out.println("  " + p.getFirstName() + " " + p.getLastName() + ", age " + p.getAge()));
        request.getPets().forEach(p -> System.out.println("  " + p.name() + " (" + p.species() + ")"));
        System.out.println("Medical assistance: " + request.getMedicalNeeds());
        System.out.println("Notes: " + request.getDescription());
        TripContact contact = request.getTripContact();
        if (!contact.phone().isBlank()) System.out.println("Callback phone: " + contact.phone());
        if (!contact.email().isBlank()) System.out.println("Contact email: " + contact.email());
    }
    /**
     * Displays a list of shelters.
     * @param shelters the list of shelters to display
     */
    private void showShelters(List<Shelter> shelters) {
        if (shelters.isEmpty()) {
            System.out.println("No open shelters were found near that location.");
            return;
        }
        for (Shelter shelter : shelters) {
            System.out.println(shelter.getName() + " - " + shelter.getAddress() + " ("
                    + shelter.getStatus() + ", " + shelter.getOccupancy() + "/" + shelter.getCapacity()
                    + ", " + shelter.getAccommodations() + ")");
        }
    }
    /**
     * Displays information about the active hurricane event.
     * @return true if there is an active hurricane event, false otherwise
     */
    private void showHurricane() {
        HurricaneEvent active = app.getActiveHurricane();
        if (active != null) {
            User.getLatestInfo(active);
            return;
        }
        System.out.println("No active hurricane events at the moment.");
        for (HurricaneEvent hurricane : app.getHurricanes()) {
            System.out.println(hurricane.getName() + " (" + hurricane.getStatus() + ") "
                    + hurricane.getAffectedAreas());
        }
    }
    /**
     * Displays the user's requests.
     * @return true if the user has requests, false otherwise
     */
    private void myRequestsMenu() {
        List<ReliefRequest> requests = app.getMyRequests();
        if (requests.isEmpty()) {
            System.out.println("You have not submitted any requests.");
            return;
        }
        for (int i = 0; i < requests.size(); i++) {
            ReliefRequest request = requests.get(i);
            System.out.println((i + 1) + ". " + request.getType() + " at "
                    + request.getLocation() + " (" + request.getStatus() + ")");
        }
        int choice = number(prompt("Choose a request to cancel, or Enter to go back: "));
        if (choice >= 1 && choice <= requests.size()) {
            if (app.cancelRequest(requests.get(choice - 1).getRequestId())) saveChanges();
        }
    }
    /**
     * Displays the user's assignments.
     * @return true if the user has assignments, false otherwise
     */
    private void myAssignmentsMenu() {
        ArrayList<ReliefRequest> myAssignments = app.getMyAssignments();
        if (myAssignments.isEmpty()) {
            System.out.println("You have no current assignments.");
            return;
        }
        for (int i = 0; i < myAssignments.size(); i++) {
            ReliefRequest request = myAssignments.get(i);
            System.out.println((i + 1) + ". [" + request.getPriority() + "] " + request.getType()
                    + " at " + request.getLocation() + " for " + request.getNumberOfPeopleNeeded()
                    + " people (" + request.getStatus() + ")");
        }

        int choice = number(prompt("Choose an assignment, or press Enter to go back: "));
        if (choice >= 1 && choice <= myAssignments.size()) {
            ReliefRequest selected = myAssignments.get(choice - 1);
            showHousehold(selected);
            String action = prompt("1. Start working, 2. Attempt completion, 3. Find/select closest suitable shelter, 4. Export trip sheet, or Enter: ");
            if ("1".equals(action)) {
                if (app.startRequest(selected.getRequestId())) saveChanges();
            } else if ("2".equals(action)) {
                if (app.completeRequest(selected.getRequestId())) saveChanges();
            } else if ("3".equals(action)) {
                try {
                    Shelter shelter = app.findShelter(selected);
                    if (shelter == null) System.out.println("No shelter has all required services and space.");
                    else {
                        showShelters(List.of(shelter));
                        if ("y".equalsIgnoreCase(prompt("Select this shelter? (y/n): "))) {
                            if (!app.selectShelter(selected.getRequestId(), shelter)) {
                                System.out.println("Destination could not be selected.");
                            } else if (saveChanges()) {
                                System.out.println("Destination selected.");
                            }
                        }
                    }
                } catch (java.io.IOException e) { System.out.println("Cannot compare driving routes: " + e.getMessage()); }
            } else if ("4".equals(action)) {
                try { System.out.println("Saved " + app.exportTripSheet(selected.getRequestId(), java.nio.file.Path.of("trip-sheets"))); }
                catch (java.io.IOException e) { System.out.println("Trip export failed: " + e.getMessage()); }
            }
        }
    }



    /** Displays managed shelter occupants and supports authorized check-in and completion. */
    private void manageShelterMenu() {
        List<Shelter> shelters = app.getManagedShelters();
        for (int i = 0; i < shelters.size(); i++) System.out.println((i + 1) + ". " + shelters.get(i).getName());
        int choice = number(prompt("Choose your shelter, or Enter: "));
        if (choice < 1 || choice > shelters.size()) return;
        Shelter shelter = shelters.get(choice - 1);
        showShelters(List.of(shelter));
        System.out.println("Available spaces: " + shelter.getAvailableSpaces() + "; pets: " + shelter.getPetOccupancy() + "/" + shelter.getPetCapacity());
        shelter.getOccupants().forEach(p -> System.out.println("Occupant: " + p.getFirstName() + " " + p.getLastName() + ", age " + p.getAge()));
        shelter.getPets().forEach(p -> System.out.println("Pet: " + p.name() + " (" + p.species() + ")"));
        int unnamed = shelter.getOccupancy() - shelter.getOccupants().size();
        if (unnamed > 0) System.out.println("Legacy occupants without saved names: " + unnamed);
        List<ReliefRequest> requests = app.getOpenRequestsByUrgency().stream()
                .filter(r -> shelter.getShelterId().equals(r.getDestinationShelterId())).toList();
        for (int i = 0; i < requests.size(); i++) System.out.println((i + 1) + ". " + requestSummary(requests.get(i)));
        int selected = number(prompt("Choose an arriving request, or Enter: "));
        if (selected < 1 || selected > requests.size()) return;
        ReliefRequest request = requests.get(selected - 1); showHousehold(request);
        String action = prompt("1. Check in household, 2. Complete request, or Enter: ");
        if ("1".equals(action)) {
            if (!app.checkIn(request.getRequestId(), shelter)) {
                System.out.println(shelter.checkInProblem(request, app.getCurrentUser()));
            } else if (saveChanges()) {
                System.out.println("Household checked in; human occupancy is " + shelter.getOccupancy());
            }
        } else if ("2".equals(action) && app.completeRequest(request.getRequestId())) {
            saveChanges();
        }
    }

    /**
     * Prints a prompt and reads one line.
     * @param message the prompt to display
     * @return the trimmed line, or null if there is no more input
     */
    private String prompt(String message) {
        System.out.print(message);
        if (!scanner.hasNextLine()) {
            System.out.println();
            return null;
        }
        return scanner.nextLine().trim();
    }
    /**
     * Converts a string to an integer.
     * @param text the string to convert
     * @return the integer value, or -1 if the string is null or not a valid integer
     */
    private static int number(String text) {
        try {
            return text == null ? -1 : Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }


    private final HurricaneReliefApp app;

    /**
     * Creates the terminal interface for the supplied application facade.
     * @param app application facade used by the terminal menus
     */
    public UI(HurricaneReliefApp app) {
        this.app = app;
    }

    private boolean saveChanges() {
        if (app.saveData()) return true;
        printSaveFailure();
        return false;
    }

    private void printSaveFailure() {
        System.err.println(app.hasSaveConflict()
                ? "Another session saved newer data. Reopen this program before making further changes."
                : "Changes could not be saved.");
    }

    /**
     * Displays terminal menus until the user exits, saving changes after menu actions.
     */
    public void run() {
        scanner = new Scanner(System.in);
        System.out.println("Welcome to the Gamecock Relief Network");

        boolean running = true;
        while (running) {
            try {
                running = app.getCurrentUser() == null ? startMenu() : homeMenu();
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }

        if (app.getCurrentUser() != null) {
            app.logout();
        }
        System.out.println("Goodbye!");
    }



    /**
     * Loads the saved data and starts the interactive terminal menus.
     * @param args command-line arguments; unused by this entry point
     */
    public static void main(String[] args) {
        HurricaneReliefApp app = new HurricaneReliefApp();
        app.initialize();
        new UI(app).run();
    }
}
