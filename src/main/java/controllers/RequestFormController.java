package controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import model.Person;
import model.Pet;
import model.ReliefRequest;
import model.RequestType;
import model.TripContact;
import model.User;
/**
 * Resident form for a new relief request, also used to edit an open request.
 * When something is wrong, the field that needs to change is outlined in red.
 * @author nate sheffield
 */
public class RequestFormController extends PageController {
    /** CSS class that outlines a field in red when it needs to change. */
    private static final String ERROR_STYLE = "pg-input-error";
    private ComboBox<RequestType> typeBox;
    private TextField pickupField, petsField, medicalField, phoneField, emailField;
    private TextArea happenedArea, householdArea;
    private VBox errorBanner;
    private Label errorBody, pickupError;
    private ReliefRequest editing;
    private ReliefRequest pendingSave;

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public RequestFormController() { }

    /**
     * Builds the request form, filled in when editing.
     */
    @Override
    protected void build() {
        editing = Pages.editing ? Pages.selectedRequest : null;
        titleLabel.setText(editing == null ? "New request" : "Edit request");
        User user = Pages.user();

        typeBox = new ComboBox<>(FXCollections.observableArrayList(Pages.formTypes()));
        typeBox.setConverter(new StringConverter<>() {
            @Override public String toString(RequestType type) { return Pages.typeName(type); }
            @Override public RequestType fromString(String text) { return null; }
        });
        typeBox.setValue(RequestType.TRANSPORTATION);
        typeBox.setMaxWidth(Double.MAX_VALUE);
        pickupField = input("Enter a street address");
        happenedArea = new TextArea();
        happenedArea.setPrefRowCount(3);
        happenedArea.setWrapText(true);
        happenedArea.getStyleClass().add("pg-input");
        householdArea = new TextArea();
        householdArea.setPromptText("First name, Last name, age — one person per line");
        householdArea.setPrefRowCount(4);
        householdArea.setWrapText(true);
        householdArea.getStyleClass().add("pg-input");
        petsField = input("Buddy (dog), Luna (cat), or None");
        medicalField = input("None");
        phoneField = input("(803) 555-0100");
        emailField = input("you@example.com");

        if (editing != null) {
            if (!Pages.formTypes().contains(editing.getType())) typeBox.getItems().add(editing.getType());
            typeBox.setValue(editing.getType());
            pickupField.setText(editing.getLocation());
            happenedArea.setText(Pages.story(editing));
            householdArea.setText(formatPeople(editing.getFamilyMembers()));
            petsField.setText(editing.getPets().isEmpty()
                    ? (editing.getAnimalNotes() == null || editing.getAnimalNotes().isBlank()
                            ? "None" : editing.getAnimalNotes())
                    : formatPets(editing.getPets()));
            medicalField.setText(editing.getMedicalNeeds());
            phoneField.setText(editing.getTripContact().phone());
            emailField.setText(editing.getTripContact().email());
        } else if (user != null) {
            pickupField.setText(user.getAddress());
            phoneField.setText(user.getPhoneNumber());
            emailField.setText(user.getEmail());
        }

        errorBody = Pages.label("", "pg-error-body");
        errorBanner = new VBox(3, Pages.label("Check the highlighted field", "pg-error-title"), errorBody);
        errorBanner.getStyleClass().add("pg-error-banner");
        show(errorBanner, false);
        pickupError = Pages.label("Enter your pickup location.", "pg-error-text");
        show(pickupError, false);
        for (TextInputControl input : List.of(pickupField, happenedArea, householdArea, petsField, phoneField, emailField)) {
            input.textProperty().addListener((o, a, b) -> input.getStyleClass().remove(ERROR_STYLE));
        }

        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("rh-btn-secondary");
        cancel.setOnAction(e -> {
            Pages.editing = false;
            Pages.go(editing == null ? "myrequests" : "requestdetails");
        });
        Button submit = new Button(editing == null ? "Submit request" : "Save changes");
        submit.getStyleClass().add("rh-btn-primary");
        submit.setDefaultButton(true);
        submit.setOnAction(e -> submit());
        HBox actions = new HBox(12, cancel, submit);
        actions.setAlignment(Pos.CENTER_RIGHT);

        VBox card = Pages.card(errorBanner,
                field("Request type *", typeBox),
                field("Pickup location *", pickupField, pickupError),
                field("What happened? *", happenedArea),
                field("People traveling * (include yourself; one per line: first name, last name, age)",
                        householdArea),
                field("Pets traveling", petsField),
                field("Medical needs", medicalField),
                Pages.label("How should the volunteer contact you? A blank email uses your account email. The callback phone is optional.", "pg-small"),
                row(field("Callback phone", phoneField), field("Contact email", emailField)),
                actions);
        card.setSpacing(14);
        card.setMaxWidth(620);
        body.getChildren().add(card);
    }

    /**
     * Checks the form, then submits or saves the request.
     * The field with a problem is outlined in red so the resident can see what to change.
     */
    private void submit() {
        pickupField.getStyleClass().remove("pg-input-error");
        clearFieldErrors();
        show(pickupError, false);
        String problem = null;
        User resident = Pages.user();
        TripContact enteredContact = new TripContact("", phoneField.getText(), emailField.getText())
                .withDefaultEmail(resident == null ? null : resident.getEmail());
        if (pickupField.getText().isBlank()) {
            problem = "Enter your pickup location before submitting.";
            pickupField.getStyleClass().add("pg-input-error");
            show(pickupError, true);
        } else if (happenedArea.getText().isBlank()) {
            problem = "Tell us what happened before submitting.";
            markError(happenedArea);
        } else if (!enteredContact.hasContactMethod()) {
            problem = "Enter a callback phone number or an email address.";
            markError(phoneField);
        } else if (!enteredContact.hasValidPhone()) {
            problem = "Enter a US callback number with an area code, or leave it blank.";
            markError(phoneField);
        } else if (!enteredContact.hasValidEmail()) {
            problem = "Enter a valid contact email or leave it blank.";
            markError(emailField);
        }
        if (problem != null) {
            showError(problem);
            return;
        }

        List<Person> people;
        try {
            people = parsePeople(householdArea.getText(), editing == null ? List.of() : editing.getFamilyMembers());
        } catch (IllegalArgumentException e) {
            markError(householdArea);
            householdArea.requestFocus();
            showError("List each traveler as first name, last name, age on a separate line.");
            return;
        }
        if (people.isEmpty()) {
            markError(householdArea);
            householdArea.requestFocus();
            showError("Enter each person traveling, including yourself, so the trip sheet has the household details.");
            return;
        }

        List<Pet> pets;
        try {
            pets = parsePets(petsField.getText());
        } catch (IllegalArgumentException e) {
            markError(petsField);
            petsField.requestFocus();
            showError("Enter each pet as Name (species), separated by commas, or enter None.");
            return;
        }

        String description = happenedArea.getText().trim();
        String medical = medicalField.getText().trim();
        medical = medical.equalsIgnoreCase("none") ? "" : medical;
        ReliefRequest request = pendingSave == null ? editing : pendingSave;
        if (request == null) {
            request = Pages.app().submitHouseholdRequest(typeBox.getValue(), description,
                    pickupField.getText().trim(), people, pets, medical, enteredContact.phone(), enteredContact.email());
            if (request == null) {
                showError("Your request could not be submitted. Check the details and try again.");
                return;
            }
        } else {
            if (!Pages.app().canEditRequest(request)) {
                showError("This request can no longer be edited.");
                return;
            }
            request.setType(typeBox.getValue());
            request.setLocation(pickupField.getText().trim());
            request.setDescription(description);
            request.setFamilyMembers(people);
            request.setNumberOfPeopleNeeded(people.size());
            request.setPets(pets);
            request.setMedicalNeeds(medical);
            request.setTripContact(new TripContact(request.getTripContact().name(),
                    enteredContact.phone(), enteredContact.email()));
        }
        pendingSave = request;
        if (!Pages.save()) {
            showError("Your request could not be saved. Submit again to retry.");
            return;
        }

        Pages.selectedRequest = request;
        boolean wasEditing = editing != null;
        Pages.editing = false;
        Pages.go(wasEditing ? "requestdetails" : "requestsubmitted");
    }

    /**
     * Outlines one field in red and moves the cursor to it.
     * @param field the field that needs to change
     */
    private void markError(TextInputControl field) {
        if (!field.getStyleClass().contains(ERROR_STYLE)) field.getStyleClass().add(ERROR_STYLE);
        field.requestFocus();
    }

    /**
     * Removes the red outline from every field before the form is checked again.
     */
    private void clearFieldErrors() {
        for (TextInputControl input : List.of(pickupField, happenedArea, householdArea, petsField, phoneField, emailField)) {
            input.getStyleClass().remove(ERROR_STYLE);
        }
    }

    /**
     * Shows the error banner.
     * @param message what to fix
     */
    private void showError(String message) {
        errorBody.setText(message);
        show(errorBanner, true);
    }

    /**
     * Makes a text field.
     * @param prompt placeholder text
     * @return the field
     */
    private static TextField input(String prompt) {
        TextField field = new TextField();
        field.setPromptText(prompt);
        field.getStyleClass().add("pg-input");
        return field;
    }

    /**
     * Puts a bold label above a control.
     * @param text label text
     * @param nodes the control and any error text
     * @return the field box
     */
    private static VBox field(String text, Node... nodes) {
        Label label = Pages.label(text, "pg-field-label");
        if (nodes.length > 0) label.setLabelFor(nodes[0]);
        VBox box = new VBox(6, label);
        box.getChildren().addAll(nodes);
        for (Node node : nodes) {
            if (node instanceof Control control) control.setMaxWidth(Double.MAX_VALUE);
        }
        return box;
    }

    /**
     * Puts two fields side by side.
     * @param left left field
     * @param right right field
     * @return the row
     */
    private static HBox row(VBox left, VBox right) {
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        left.setMaxWidth(Double.MAX_VALUE);
        right.setMaxWidth(Double.MAX_VALUE);
        return new HBox(18, left, right);
    }

    /**
     * Shows or hides a node and its space.
     * @param node the node
     * @param visible true to show
     */
    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static List<Person> parsePeople(String text, List<Person> existingPeople) {
        if (text == null || text.isBlank()) return List.of();
        Map<PersonKey, List<String>> specialNeedsByPerson = new HashMap<>();
        for (Person person : existingPeople) {
            specialNeedsByPerson.putIfAbsent(
                    new PersonKey(person.getFirstName(), person.getLastName()),
                    List.copyOf(person.getSpecialNeeds()));
        }

        List<Person> people = new ArrayList<>();
        for (String line : text.split("\\R")) {
            if (line.isBlank()) continue;
            String[] fields = line.split(",", -1);
            if (fields.length != 3 || fields[0].isBlank() || fields[1].isBlank()) {
                throw new IllegalArgumentException("Each family member needs a first name, last name, and age.");
            }
            int age;
            try {
                age = Integer.parseInt(fields[2].trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Each family member needs a valid age.", e);
            }
            if (age < 0 || age > 120) {
                throw new IllegalArgumentException("Family member age must be between 0 and 120.");
            }
            String firstName = fields[0].trim();
            String lastName = fields[1].trim();
            List<String> specialNeeds = specialNeedsByPerson.getOrDefault(
                    new PersonKey(firstName, lastName), List.of());
            people.add(new Person(firstName, lastName, age, new ArrayList<>(specialNeeds)));
        }
        return List.copyOf(people);
    }

    private record PersonKey(String firstName, String lastName) {
        private PersonKey {
            firstName = firstName.trim().toLowerCase(Locale.ROOT);
            lastName = lastName.trim().toLowerCase(Locale.ROOT);
        }
    }

    private static String formatPeople(List<Person> people) {
        return people.stream()
                .map(person -> person.getFirstName() + ", " + person.getLastName() + ", " + person.getAge())
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private static List<Pet> parsePets(String text) {
        String value = text == null ? "" : text.trim();
        if (value.isBlank() || value.equalsIgnoreCase("none") || value.equals("0")) {
            return List.of();
        }
        List<Pet> pets = new ArrayList<>();
        for (String entry : value.split(",", -1)) {
            String item = entry.trim();
            int open = item.lastIndexOf('(');
            int close = item.lastIndexOf(')');
            if (open <= 0 || close != item.length() - 1 || close <= open + 1) {
                throw new IllegalArgumentException("Pet entries must include a name and species.");
            }
            pets.add(new Pet(item.substring(0, open).trim(), item.substring(open + 1, close).trim()));
        }
        return List.copyOf(pets);
    }

    private static String formatPets(List<Pet> pets) {
        return pets.stream().map(pet -> pet.name() + " (" + pet.species() + ")")
                .collect(java.util.stream.Collectors.joining(", "));
    }
}
