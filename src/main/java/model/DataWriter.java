package model;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Saves project data in JSON files.
 * @author Team Tech-vengers
 */
public class DataWriter extends DataConstants {
    private static final ObjectMapper JSON = new ObjectMapper();

    private static byte[] loadedRevision;
    private static boolean saveConflict;

    private DataWriter() { }

    static synchronized void beginLoad() {
        try {
            loadedRevision = revision();
            saveConflict = false;
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read the saved application data.", failure);
        }
    }

    static synchronized void finishLoad() {
        try {
            if (!Arrays.equals(loadedRevision, revision())) {
                throw new IllegalStateException("Saved data changed while loading. Reopen the app and try again.");
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Could not verify the saved application data.", failure);
        }
    }

    static synchronized boolean hasSaveConflict() { return saveConflict; }

    static synchronized boolean saveState(List<User> users, List<Shelter> shelters, List<ReliefRequest> requests) {
        return writeSession(() -> writeFile(STATE_FILE, Map.of(
                "users", users.stream().map(DataWriter::userToJSON).toList(),
                "shelters", shelters.stream().map(DataWriter::shelterToJSON).toList(),
                "requests", requests.stream().map(DataWriter::requestToJSON).toList())));
    }

    private static synchronized boolean saveSection(String file, String key, List<Object> data) {
        return writeSession(() -> {
            Path state = Path.of(STATE_FILE);
            if (!Files.exists(state)) return writeFile(file, data);
            if (!(JSON.readTree(state.toFile()) instanceof ObjectNode document)) return false;
            document.set(key, JSON.valueToTree(data));
            return writeFile(STATE_FILE, document);
        });
    }

    @FunctionalInterface
    private interface SaveAction {
        boolean write() throws IOException;
    }

    private static boolean writeSession(SaveAction action) {
        Path lockFile = Path.of(STATE_FILE).toAbsolutePath().resolveSibling(".app-state.lock");
        try {
            Files.createDirectories(lockFile.getParent());
            try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 var ignored = channel.lock()) {
                byte[] current = revision();
                saveConflict = loadedRevision != null && !Arrays.equals(loadedRevision, current);
                if (saveConflict) {
                    System.err.println("Saved data changed in another session. This session's changes were not saved.");
                    return false;
                }
                if (!action.write()) return false;
                loadedRevision = revision();
                return true;
            }
        } catch (IOException failure) {
            System.err.println("Could not save application data: " + failure.getMessage());
            return false;
        }
    }

    private static byte[] revision() throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String name : Files.exists(Path.of(STATE_FILE))
                    ? List.of(STATE_FILE) : List.of(USER_FILE, SHELTER_FILE, REQUEST_FILE)) {
                Path file = Path.of(name);
                byte[] contents = Files.exists(file) ? Files.readAllBytes(file) : new byte[0];
                digest.update((byte) (Files.exists(file) ? 1 : 0));
                digest.update(java.nio.ByteBuffer.allocate(Integer.BYTES).putInt(contents.length).array());
                digest.update(contents);
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("Cannot check the saved data version.", failure);
        }
    }

    /**
     * Serializes the users to JSON and replaces the saved file after writing a temporary copy.
     * @param users user accounts to serialize to the users JSON file
     * @return true if the users JSON file was written successfully
     */
    public static boolean saveUsers(List<User> users) {
        List<Object> data = new ArrayList<>();
        for (User user : users) data.add(userToJSON(user));
        return saveSection(USER_FILE, "users", data);
    }

    /**
     * Serializes the users to JSON and replaces the saved file after writing a temporary copy.
     * @return true if the users JSON file was written successfully
     */
    public static boolean saveUsers() {
        return saveUsers(UserList.getInstance().getUsers());
    }

    /**
     * Serializes the shelters to JSON and replaces the saved file after writing a temporary copy.
     * @param shelters shelters to serialize to the shelters JSON file
     * @return true if the shelters JSON file was written successfully
     */
    public static boolean saveShelters(List<Shelter> shelters) {
        List<Object> data = new ArrayList<>();
        for (Shelter shelter : shelters) data.add(shelterToJSON(shelter));
        return saveSection(SHELTER_FILE, "shelters", data);
    }

    /**
     * Serializes the requests to JSON and replaces the saved file after writing a temporary copy.
     * @param requests relief requests to serialize to the requests JSON file
     * @return true if the requests JSON file was written successfully
     */
    public static boolean saveRequests(List<ReliefRequest> requests) {
        List<Object> data = new ArrayList<>();
        for (ReliefRequest request : requests) data.add(requestToJSON(request));
        return saveSection(REQUEST_FILE, "requests", data);
    }

    /**
     * Serializes the requests to JSON and replaces the saved file after writing a temporary copy.
     * @return true if the requests JSON file was written successfully
     */
    public static boolean saveRequests() {
        return saveRequests(ReliefRequestCatalog.getInstance().getRequests());
    }

    /** Writes through a temporary sibling so a failed write does not truncate saved data.
     * @param fileName the target file name
     * @param data the JSON array to write
     * @return true if the file was written successfully, false if an error occurred
     */
    private static boolean writeFile(String fileName, Object data) {
        Path target = Path.of(fileName).toAbsolutePath();
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(), ".relief-", ".tmp");
            JSON.writeValue(temporary.toFile(), data);
            try {
                Files.move(temporary, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            System.err.println("Could not save " + fileName + ": " + e.getMessage());
            return false;
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) { /* Best-effort cleanup. */ }
            }
        }
    }

    /**
     * Serializes the named people in a request or shelter admission.
     * @param people the list of people
     * @return the JSON array
     */
    private static List<Object> peopleJSON(List<Person> people) {
        List<Object> data = new ArrayList<>();
        for (Person person : people) data.add(personToJSON(person));
        return data;
    }

    /** Serializes accompanying animals independently from human occupants.
     * @param pets the list of pets
     * @return the JSON array
     */
    private static List<Object> petsJSON(List<Pet> pets) {
        List<Object> data = new ArrayList<>();
        for (Pet pet : pets) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(PET_NAME, pet.name());
            item.put(PET_SPECIES, pet.species());
            data.add(item);
        }
        return data;
    }

    /**
     * Exports a new UTF-8 trip sheet containing the assignment and its route legs.
     * Existing trip sheets are never overwritten.
     * @param request assigned request with named household members
     * @param shelter selected destination shelter, or null for a service visit
     * @param departureAddress departure address displayed on the sheet
     * @param toPickup directions from the volunteer to the family
     * @param toShelter directions from the family to the shelter
     * @param directory output folder
     * @return path to the newly created text file
     * @throws IOException if the directory or file cannot be written
     */
    public static Path saveTripSheet(ReliefRequest request, Shelter shelter, String departureAddress,
            location.RoutePlan toPickup, location.RoutePlan toShelter, Path directory) throws IOException {
        if (request == null || request.getAssignedVolunteer() == null) {
            throw new IllegalArgumentException("Select a volunteer assignment first.");
        }
        boolean shelterTrip = request.requiresShelterCheckIn();
        if (shelterTrip && (shelter == null || !shelter.getShelterId().equals(request.getDestinationShelterId()))) {
            throw new IllegalArgumentException("Select a destination shelter first.");
        }
        StringBuilder text = new StringBuilder("Gamecock Relief Network - Trip Sheet\n\n");
        User volunteer = request.getAssignedVolunteer();
        TripSheetDetails details = TripSheetDetails.from(request);
        TripContact contact = details.contact();
        text.append("Request: ").append(request.getRequestId()).append("\nVolunteer: ")
                .append(volunteer.getFirstName()).append(' ').append(volunteer.getLastName());
        text.append("\nVolunteer departure: ").append(departureAddress);
        text.append("\n\n").append(details.householdSummary()).append("\nFamily members:\n");
        details.people().forEach(person -> text.append("  ").append(person).append('\n'));
        text.append("Pets:\n");
        if (details.pets().isEmpty()) text.append("  None\n");
        details.pets().forEach(pet -> text.append("  ").append(pet).append('\n'));
        if (!details.legacyPetNotes().isBlank()) text.append("Pet notes: ").append(details.legacyPetNotes()).append('\n');
        text.append("Contact: ").append(contact.name().isBlank() ? "unavailable" : contact.name());
        if (!contact.phone().isBlank()) text.append("; phone ").append(contact.phone());
        if (!contact.email().isBlank()) text.append("; email ").append(contact.email());
        text.append(shelterTrip ? "\nPickup: " : "\nService address: ").append(request.getLocation())
                .append("\nMedical assistance: ").append(request.getMedicalNeeds())
                .append("\nNotes: ").append(request.getAssignmentNotes());
        if (shelterTrip) {
            text.append("\n\nShelter: ").append(shelter.getName()).append("\nAddress: ").append(shelter.getAddress());
            appendTripLeg(text, "Volunteer to pickup", toPickup);
            appendTripLeg(text, "Pickup to shelter", toShelter);
        } else {
            appendTripLeg(text, "Volunteer to service address", toPickup);
        }
        Files.createDirectories(directory);
        Path file = Files.createTempFile(directory, "trip-sheet-" + request.getRequestId() + "-", ".txt");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }
    private static void appendTripLeg(StringBuilder text, String label, location.RoutePlan route) {
        text.append("\n\n").append(label).append(":\n");
        if (route == null) {
            text.append("  Directions unavailable. Use the addresses above to plan this leg.\n");
            return;
        }
        text.append("  Distance: ").append(route.distanceMeters()).append(" meters\n");
        route.instructions().forEach(step -> text.append("  ").append(step).append("\n"));
    }

    /**
     * Writes a JSON array to a file.
     * @param fileName the target file name
     * @param data the JSON array to write
     * @return true if the file was written successfully, false if an error occurred
     */
    private static Map<String, Object> userToJSON(User user) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put(USER_ID, user.getUserId().toString());
        json.put(USER_FIRST_NAME, user.getFirstName());
        json.put(USER_LAST_NAME, user.getLastName());
        if (user.getBirthDate() != null) json.put(BIRTH_DATE, user.getBirthDate().toString());
        json.put(USER_PHONE_NUMBER, user.getPhoneNumber());
        json.put(USER_EMAIL, user.getEmail());
        json.put(USER_ADDRESS, user.getAddress());
        json.put(USER_USERNAME, user.getUsername());
        json.put(USER_PASSWORD, user.passwordForStorage());
        json.put(USER_ROLES, enumArray(user.getRoles()));
        List<Object> people = new ArrayList<>();
        for (Person person : user.getAssociatedPeople()) people.add(personToJSON(person));
        json.put(ASSOCIATED_PEOPLE, people);
        json.put(VERIFICATION_STATUS, enumText(user.getVerificationStatus()));
        json.put(USER_LAST_KNOWN_LOCATION, user.getLastKnownLocation());
        json.put(SAFETY_STATUS, enumText(user.getSafetyStatus()));
        json.put(SAFETY_STATUS_UPDATED_AT, String.valueOf(user.getSafetyStatusUpdatedAt()));

        VolunteerProfile volunteer = user.getVolunteerProfile();
        if (volunteer != null) {
            json.put(VOLUNTEER_SKILLS, textArray(volunteer.getSkills()));
            json.put(VOLUNTEER_EQUIPMENT, textArray(volunteer.getEquipment()));
            json.put(VOLUNTEER_BACKGROUND_CHECK, enumText(volunteer.getBackgroundCheckStatus()));
            json.put(VOLUNTEER_TRANSPORTATION, volunteer.hasTransportationAccess());
            json.put(VOLUNTEER_AVAILABILITY, enumText(volunteer.getAvailabilityStatus()));
        }
        return json;
    }
    /**
     * Converts a Person object to a JSON object.
     * @param person the Person object
     * @return the JSON object
     */
    private static Map<String, Object> personToJSON(Person person) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put(PERSON_FIRST_NAME, person.getFirstName());
        json.put(PERSON_LAST_NAME, person.getLastName());
        json.put(PERSON_AGE, person.getAge());
        if (person.getBirthDate() != null) json.put(BIRTH_DATE, person.getBirthDate().toString());
        List<Object> needs = new ArrayList<>();
        needs.addAll(person.getSpecialNeeds());
        json.put(PERSON_SPECIAL_NEEDS, needs);
        return json;
    }
    /**
     * Converts a Shelter object to a JSON object.
     * @param shelter the Shelter object
     * @return the JSON object
     */
    private static Map<String, Object> shelterToJSON(Shelter shelter) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put(SHELTER_ID, shelter.getShelterId().toString());
        json.put(SHELTER_NAME, shelter.getName());
        json.put(SHELTER_ADDRESS, shelter.getAddress());
        json.put(SHELTER_CAPACITY, shelter.getCapacity());
        json.put(SHELTER_OCCUPANCY, shelter.getOccupancy());
        json.put(SHELTER_STATUS, enumText(shelter.getStatus()));
        json.put(SHELTER_ACCOMMODATIONS, enumArray(shelter.getAccommodations()));
        json.put(SHELTER_LAST_UPDATED, String.valueOf(shelter.getLastUpdated()));
        json.put("petCapacity", shelter.getPetCapacity());
        if (shelter.bringItemsOverride() != null) {
            json.put(SHELTER_BRING_ITEMS, shelter.bringItemsOverride());
        }
        List<Object> admissions = new ArrayList<>();
        for (ShelterAdmission admission : shelter.getAdmissions()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("requestId", admission.requestId().toString());
            item.put("people", peopleJSON(admission.people()));
            item.put("pets", petsJSON(admission.pets()));
            admissions.add(item);
        }
        json.put("admissions", admissions);
        List<Object> operators = new ArrayList<>();
        for (User user : shelter.getShelterOperators()) operators.add(user.getUsername());
        json.put(SHELTER_OPERATORS, operators);
        return json;
    }
    /**
     * Converts a ReliefRequest object to a JSON object.
     * @param request the ReliefRequest object
     * @return the JSON object
     */
    private static Map<String, Object> requestToJSON(ReliefRequest request) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put(REQUEST_ID, request.getRequestId().toString());
        json.put("familyMembers", peopleJSON(request.getFamilyMembers()));
        json.put(REQUEST_PETS, petsJSON(request.getPets()));
        json.put("medicalNeeds", request.getMedicalNeeds());
        TripContact contact = request.savedTripContact();
        if (contact != null) json.put("tripContact", Map.of(
                "name", contact.name(), "phone", contact.phone(), "email", contact.email()));
        json.put("destinationShelterId", request.getDestinationShelterId() == null ? null : request.getDestinationShelterId().toString());
        json.put(REQUEST_TYPE, enumText(request.getType()));
        json.put(REQUEST_STATUS, enumText(request.getStatus()));
        json.put(REQUEST_LOCATION, request.getLocation());
        json.put(REQUEST_DESCRIPTION, request.getDescription());
        json.put(REQUEST_PRIORITY, enumText(request.getPriority()));
        json.put(REQUEST_DATE_SUBMITTED, dateText(request.getDateSubmitted()));
        json.put(REQUEST_PEOPLE, request.getNumberOfPeopleNeeded());
        json.put(REQUEST_ANIMALS, request.getNumberOfAnimals());
        json.put(REQUEST_ANIMAL_NOTES, request.getAnimalNotes());
        json.put(REQUEST_PHOTO_URL, request.getPhotoUrl());
        json.put(REQUEST_IS_SUSPICIOUS, request.isSuspicious());
        ReliefRequest original = request.getIsDuplicateOf();
        json.put(REQUEST_DUPLICATE_OF, original == null ? null : original.getRequestId().toString());
        HurricaneEvent hurricane = request.getForHurricane();
        json.put(REQUEST_HURRICANE, hurricane == null ? null : hurricaneToJSON(hurricane));
        VolunteerProfile assignedVolunteer = request.getAssignedVolunteer();
        json.put(REQUEST_ASSIGNED_VOLUNTEER, assignedVolunteer == null ? null : assignedVolunteer.getUsername());
        User submitter = request.getSubmittedBy();
        json.put(REQUEST_SUBMITTED_BY, submitter == null ? null : submitter.getUsername());
        return json;
    }
    /**
     * Converts a HurricaneEvent object to a JSON object.
     * @param hurricane the HurricaneEvent object
     * @return the JSON object
     */
    private static Map<String, Object> hurricaneToJSON(HurricaneEvent hurricane) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put(HURRICANE_NAME, hurricane.getName());
        json.put(HURRICANE_START, dateText(hurricane.getStartDate()));
        json.put(HURRICANE_END, dateText(hurricane.getEndDate()));
        json.put(HURRICANE_STATUS, enumText(hurricane.getStatus()));
        json.put(HURRICANE_AREAS, textArray(hurricane.getAffectedAreas()));
        return json;
    }

    /** Writes a date like "2024-06-01T12:00:00Z", which DataLoader can read back.
     * @param date the date
     * @return the date string, or null if the date is null
    */
    private static String dateText(Date date) {
        return date == null ? null : date.toInstant().toString();
    }

    /** A missing value is saved as null so DataLoader falls back to its default.
     * @param value the enum value
     * @return the lowercase name, or null if the value is null
    */
    private static String enumText(Enum<?> value) {
        return value == null ? null : value.name().toLowerCase(java.util.Locale.ROOT);
    }
    /** Converts a list of strings to a JSON array.
     * @param values the list of strings
     * @return the JSON array
     */
    private static List<Object> textArray(List<String> values) {
        List<Object> data = new ArrayList<>();
        if (values != null) data.addAll(values);
        return data;
    }
    /**
     * Converts a list of enum values to a JSON array.
     * @param values the list of enum values
     * @return the JSON array
     */
    private static List<Object> enumArray(List<? extends Enum<?>> values) {
        List<Object> data = new ArrayList<>();
        if (values != null) for (Enum<?> value : values) data.add(enumText(value));
        return data;
    }
}
