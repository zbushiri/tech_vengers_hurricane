package controllers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.layout.HBox;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import location.Address;
import model.Person;
import model.Pet;
import model.ReliefRequest;
import model.RequestType;
import model.TripContact;
import model.User;
import techvengers_hurricane.App;
/**
 * Resident form for a new relief request, also used to edit an open request.
 * When something is wrong, the field that needs to change is outlined in red.
 * @author nate sheffield
 */
public class RequestFormController extends PageController {
    private final FormFeedback validation = new FormFeedback();
    private ComboBox<RequestType> typeBox;
    private TextField locationField, medicalField, phoneField, emailField;
    private TextField descriptionField;
    private HouseholdEditor household;
    private final VBox petRows = new VBox(8);
    private boolean keepLegacyPets;
    private VBox errorBanner;
    private Label errorBody;
    private ReliefRequest editing;
    @FXML private HBox modalActions;

    static void showNewRequest(Node anchor) {
        var owner = anchor.getScene().getWindow();
        var loader = new FXMLLoader(App.class.getResource("newrequest.fxml"));
        Scene scene;
        try {
            scene = new Scene(loader.load(), Color.TRANSPARENT);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Stage dialog = new Stage(StageStyle.TRANSPARENT);
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle("New request");
        dialog.setScene(scene);
        var app = owner.getScene().getRoot();
        Node sidebar = app.lookup(".rh-sidebar");
        Node main = sidebar != null && sidebar.getParent() instanceof BorderPane frame && frame.getCenter() != null
                ? frame.getCenter() : app;
        var appBounds = main.localToScreen(main.getLayoutBounds());
        Node header = main.lookup(".rh-header");
        double top = header == null ? appBounds.getMinY() : header.localToScreen(header.getLayoutBounds()).getMaxY();
        double contentHeight = appBounds.getMaxY() - top;
        double centerX = appBounds.getCenterX();
        double centerY = top + contentHeight / 2;
        var screen = Screen.getScreensForRectangle(centerX, centerY, 1, 1)
                .stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();
        double width = Math.min(810, Math.min(appBounds.getWidth() * 0.94, screen.getWidth() - 32));
        double height = Math.min(690, Math.min(contentHeight * 0.94, screen.getHeight() - 32));
        dialog.setWidth(width);
        dialog.setHeight(height);
        dialog.setX(Math.clamp(centerX - width / 2, screen.getMinX() + 16, screen.getMaxX() - width - 16));
        dialog.setY(Math.clamp(centerY - height / 2, screen.getMinY() + 16, screen.getMaxY() - height - 16));
        scene.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                dialog.close();
            }
        });
        dialog.setOnHidden(event -> anchor.requestFocus());
        dialog.show();
    }

    @FXML
    private void close() {
        ((Stage) root.getScene().getWindow()).close();
    }

    @Override
    protected boolean showWatermark() {
        return modalActions == null;
    }

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public RequestFormController() { }

    /**
     * Builds the request form, filled in when editing.
     */
    @Override
    protected void build() {
        editing = modalActions == null && Pages.editing ? Pages.selectedRequest : null;
        titleLabel.setText(editing == null ? "New request" : "Edit request");
        User user = Pages.user();

        typeBox = new ComboBox<>(FXCollections.observableArrayList(Pages.formTypes()));
        typeBox.setConverter(new StringConverter<>() {
            @Override public String toString(RequestType type) { return Pages.typeName(type); }
            @Override public RequestType fromString(String text) { return null; }
        });
        typeBox.setValue(RequestType.TRANSPORTATION);
        typeBox.setMaxWidth(Double.MAX_VALUE);
        typeBox.getStyleClass().add("form-select");
        typeBox.skinProperty().addListener((observable, previous, current) -> {
            if (current instanceof ComboBoxListViewSkin<?> skin) {
                skin.getPopupContent().getStyleClass().add("form-select-options");
            }
        });
        locationField = input("Street, City, State ZIP");
        descriptionField = input("Describe the help you need");
        household = new HouseholdEditor(false);
        medicalField = input("None");
        phoneField = input("(803) 555-0100");
        emailField = input("you@example.com");

        if (editing != null) {
            if (!Pages.formTypes().contains(editing.getType())) typeBox.getItems().add(editing.getType());
            typeBox.setValue(editing.getType());
            locationField.setText(editing.getLocation());
            descriptionField.setText(singleLine(Pages.story(editing)));
            household.addPeople(editing.getFamilyMembers());
            if (editing.getFamilyMembers().isEmpty() && user != null) {
                household.addAccountHolder(user.getFirstName(), user.getLastName(), user.getBirthDate());
            }
            loadPets(editing);
            medicalField.setText(editing.getMedicalNeeds());
            phoneField.setText(editing.getTripContact().phone());
            emailField.setText(editing.getTripContact().email());
        } else if (user != null) {
            household.addAccountHolder(user.getFirstName(), user.getLastName(), user.getBirthDate());
            List<Person> otherPeople = user.getAssociatedPeople().stream()
                    .filter(person -> !isAccountHolder(person, user))
                    .toList();
            household.offerSavedPeople(otherPeople);
            locationField.setText(user.getAddress());
            phoneField.setText(user.getPhoneNumber());
            emailField.setText(user.getEmail());
        }

        errorBody = Pages.label("", "pg-error-body");
        errorBanner = new VBox(3, Pages.label("Check your request", "pg-error-title"), errorBody);
        errorBanner.getStyleClass().add("pg-error-banner");
        show(errorBanner, false);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("rh-btn-secondary");
        cancel.setOnAction(e -> {
            if (modalActions != null) close();
            else {
                Pages.editing = false;
                Pages.go(editing == null ? "myrequests" : "requestdetails");
            }
        });
        Button submit = new Button(editing == null ? "Submit request" : "Save changes");
        submit.getStyleClass().add("rh-btn-primary");
        submit.setDefaultButton(true);
        submit.setOnAction(e -> submit());
        HBox actions = new HBox(12, cancel, submit);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button addPet = new Button("Add a pet");
        addPet.getStyleClass().addAll("rh-btn-secondary", "form-add-action");
        addPet.setOnAction(e -> {
            PetRow pet = addPetRow(null);
            pet.expand();
            pet.name.requestFocus();
            Platform.runLater(() -> {
                if (pet.getScene() != null) FormFeedback.reveal(pet.name, pet.name);
            });
        });
        VBox pets = new VBox(8, petRows, addPet);
        petRows.managedProperty().bind(petRows.visibleProperty());
        petRows.visibleProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(petRows.getChildren()));

        var context = row(field("Request type *", typeBox), field("Location *", locationField));
        context.getStyleClass().add("request-context-row");
        var description = row(field("What happened? *", descriptionField), field("Medical needs", medicalField));
        VBox details = section("Request details",
                "M 3 2 H 13 V 15 H 3 Z M 6 6 H 10 M 6 9 H 10 M 6 12 H 9", context, description);

        VBox peopleCard = section("People",
                "M 8 7 a 2.5 2.5 0 1 0 0 -5 a 2.5 2.5 0 1 0 0 5 M 3 14 v -1 a 5 4 0 0 1 10 0 v 1", household);
        VBox petsCard = section("Pets",
                "M 5 11 Q 8 6 11 11 Q 13 15 8 14 Q 3 15 5 11 Z M 3 8 v -1 M 6 5 v -1 M 10 5 v -1 M 13 8 v -1", pets);
        VBox contact = section("Contact information",
                "M 2 3 H 14 V 11 H 7 L 3 14 V 11 H 2 Z M 5 7 H 11",
                field("Contact email *", emailField), field("Phone number", phoneField));
        VBox household = new VBox(12, peopleCard, petsCard);
        GridPane householdColumns = row(household, contact);
        VBox form = new VBox(12, details, householdColumns);
        if (modalActions == null) {
            form.getChildren().addFirst(errorBanner);
            form.getChildren().add(actions);
        } else {
            errorBanner.setMaxWidth(Double.MAX_VALUE);
            VBox footer = (VBox) modalActions.getParent();
            footer.getChildren().add(footer.getChildren().indexOf(modalActions), errorBanner);
            errorBanner.getStyleClass().add("request-modal-error");
            modalActions.getChildren().addAll(cancel, submit);
        }
        form.getStyleClass().add("request-form");
        form.setMaxWidth(760);
        body.setAlignment(Pos.TOP_CENTER);
        body.getChildren().add(form);
    }

    /**
     * Checks the form, then submits or saves the request.
     * The field with a problem is outlined in red so the resident can see what to change.
     */
    private void submit() {
        validation.clear();
        show(errorBanner, false);
        TripContact enteredContact = new TripContact("", phoneField.getText(), emailField.getText());
        if (locationField.getText().isBlank()) {
            validation.show(locationField, "Enter the location where you need help.");
            return;
        }
        Address address = Address.fromString(locationField.getText());
        if (address == null || !address.hasPostalFormat()) {
            validation.show(locationField, "Use Street, City, State ZIP.");
            return;
        }
        if (descriptionField.getText().isBlank()) {
            validation.show(descriptionField, "Describe what happened before submitting.");
            return;
        }
        if (enteredContact.email().isBlank() || !enteredContact.hasValidEmail()) {
            validation.show(emailField, "Enter a valid contact email.");
            return;
        }
        if (!enteredContact.hasValidPhone()) {
            validation.show(phoneField, "Enter a US phone number with an area code, or leave it blank.");
            return;
        }

        List<Person> people;
        try {
            people = household.readPeople();
        } catch (HouseholdEditor.InvalidField error) {
            validation.show(error.field(), error.getMessage());
            return;
        }
        if (people.isEmpty()) {
            validation.showIn(household, "Add at least one person to the request.");
            return;
        }

        List<Pet> pets = new ArrayList<>();
        for (Node row : petRows.getChildren()) {
            if (row instanceof PetRow petRow) {
                if (petRow.name.getText().isBlank()) {
                    petRow.expand();
                    validation.show(petRow.name, "Enter a name for this pet.");
                    return;
                }
                if (petRow.species.getText().isBlank()) {
                    petRow.expand();
                    validation.show(petRow.species, "Enter a type for this pet.");
                    return;
                }
                pets.add(new Pet(petRow.name.getText().strip(), petRow.species.getText().strip()));
            }
        }

        String description = descriptionField.getText().trim();
        if (editing != null && description.equals(singleLine(Pages.story(editing)))) {
            description = Pages.story(editing);
        }
        String medical = medicalField.getText().trim();
        medical = medical.equalsIgnoreCase("none") ? "" : medical;
        try {
            String location = locationField.getText().strip();
            if (editing == null) {
                ReliefRequest request = Pages.app().submitAndSaveHouseholdRequest(typeBox.getValue(), description,
                        location, people, pets, medical, enteredContact.phone(), enteredContact.email());
                if (request == null) {
                    showError("Your request could not be submitted. Check the details and try again.");
                    return;
                }
                Pages.selectedRequest = request;
                if (modalActions != null) close();
                Pages.go("requestsubmitted");
            } else {
                TripContact contact = new TripContact(editing.getTripContact().name(),
                        enteredContact.phone(), enteredContact.email());
                if (!Pages.app().editAndSaveRequest(editing, typeBox.getValue(), description, location, people,
                        keepLegacyPets && pets.isEmpty() ? null : pets, medical, contact)) {
                    showError("This request can no longer be edited.");
                    return;
                }
                Pages.selectedRequest = editing;
                Pages.editing = false;
                Pages.go("requestdetails");
            }
        } catch (IOException e) {
            showError(e.getMessage());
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

    private static VBox section(String title, String iconPath, Node... contents) {
        SVGPath icon = new SVGPath();
        icon.setContent(iconPath);
        icon.getStyleClass().add("request-feature-icon");
        StackPane badge = new StackPane(icon);
        badge.getStyleClass().add("request-feature-badge");
        HBox header = new HBox(9, badge, Pages.label(title, "request-feature-title"));
        header.setAlignment(Pos.CENTER_LEFT);

        VBox fields = new VBox(9, contents);
        fields.getStyleClass().add("request-section-fields");
        VBox card = Pages.card(header, fields);
        card.getStyleClass().add("request-section");
        return card;
    }

    private static String singleLine(String description) {
        return description.replaceAll("\\R", " ").trim();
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
    private static GridPane row(VBox left, VBox right) {
        return Pages.twoColumns(left, right, 14);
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

    private static boolean isAccountHolder(Person person, User user) {
        if (person.getFirstName() == null || !person.getFirstName().equalsIgnoreCase(user.getFirstName())
                || person.getLastName() == null || !person.getLastName().equalsIgnoreCase(user.getLastName())) return false;
        if (user.getBirthDate() == null) return person.getBirthDate() == null;
        if (person.getBirthDate() != null) return user.getBirthDate().equals(person.getBirthDate());
        return person.getAge() == java.time.Period.between(user.getBirthDate(), java.time.LocalDate.now()).getYears();
    }

    private void loadPets(ReliefRequest request) {
        if (!request.getPets().isEmpty()) {
            request.getPets().forEach(this::addPetRow);
            return;
        }
        try {
            parsePets(request.getAnimalNotes()).forEach(this::addPetRow);
        } catch (IllegalArgumentException e) {
            keepLegacyPets = true;
        }
        if (petRows.getChildren().isEmpty() && request.getNumberOfAnimals() > 0) keepLegacyPets = true;
        if (keepLegacyPets) {
            String notes = request.getAnimalNotes();
            Label saved = Pages.label(notes == null || notes.isBlank()
                    ? request.getNumberOfAnimals() + " pets on the original request" : notes, "rh-muted");
            Button remove = new Button("Remove saved pet information");
            remove.getStyleClass().add("rh-btn-secondary");
            VBox legacy = new VBox(6, saved, remove);
            remove.setOnAction(event -> {
                keepLegacyPets = false;
                petRows.getChildren().remove(legacy);
            });
            petRows.getChildren().add(legacy);
        }
    }

    private PetRow addPetRow(Pet pet) {
        PetRow row = new PetRow(pet);
        petRows.getChildren().add(row);
        return row;
    }

    private final class PetRow extends FormEntryCard {
        private final TextField name = input("Pet name");
        private final TextField species = input("Dog, cat, etc.");

        private PetRow(Pet pet) {
            getStyleClass().add("pg-pet-row");
            Button remove = new Button("Remove pet");
            remove.getStyleClass().addAll("rh-btn-secondary", "form-remove-action");
            remove.setOnAction(event -> petRows.getChildren().remove(this));
            var title = Bindings.createStringBinding(() -> name.getText().isBlank() ? "Pet" : name.getText().strip(),
                    name.textProperty());
            var initials = Bindings.createStringBinding(() -> name.getText().isBlank() ? "+"
                    : ProfileCardController.initial(name.getText().strip()), name.textProperty());
            addHeader(title, initials, remove);
            fields.getChildren().add(row(field("Pet name *", name), field("Pet type *", species)));
            if (pet != null) {
                name.setText(pet.name());
                species.setText(pet.species());
            }
        }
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

}
