package controllers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import model.HurricaneReliefApp.VolunteerDetails;
import model.Person;
import model.User;
import techvengers_hurricane.App;

/** Loads, validates and saves the signed-in user's profile in a modal editor. */
public class AccountController {
    private final FormFeedback validation = new FormFeedback();
    private static final String MESSAGE_ERROR = "pg-error-text";
    @FXML private Button closeButton;
    private Consumer<Boolean> onSaved;
    @FXML private Label nameLabel;
    @FXML private Label initialsLabel;
    @FXML private TextField emailField;
    @FXML private BirthDatePicker birthDateField;
    @FXML private Label birthDateLabel;
    @FXML private VBox familySection;
    @FXML private VBox volunteerSection;
    @FXML private VBox skillsList;
    @FXML private VBox equipmentList;
    @FXML private CheckBox transportationBox;
    private ItemListEditor skills;
    private ItemListEditor equipment;
    private HouseholdEditor family;
    @FXML private TextField phoneField;
    @FXML private TextField addressField;
    @FXML private Label messageLabel;

    static void show(Node anchor, Consumer<Boolean> onSaved) {
        var loader = new FXMLLoader(App.class.getResource("account.fxml"));
        Parent content;
        try {
            content = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        AccountController controller = loader.getController();
        controller.onSaved = onSaved;

        Pages.showProfileDialog(anchor, content, "Edit profile", 612, 640);
    }

    @FXML
    private void close() {
        ((Stage) closeButton.getScene().getWindow()).close();
    }

    /** Loads the signed-in user's information into the Scene Builder fields. */
    @FXML
    private void initialize() {
        User user = Pages.user();
        if (user == null) return;
        nameLabel.setText((user.getFirstName() + " " + user.getLastName()).strip());
        initialsLabel.setText(ProfileCardController.initials(user));
        emailField.setText(user.getEmail());
        phoneField.setText(user.getPhoneNumber());
        addressField.setText(user.getAddress());
        birthDateField.setValue(user.getBirthDate());
        updateBirthDateLabel(user);

        var volunteer = user.getVolunteerProfile();
        if (volunteer != null) {
            skills = new ItemListEditor("Add a skill", "Skill", volunteer.getSkills(), true);
            equipment = new ItemListEditor("Add equipment", "Equipment item", volunteer.getEquipment(), true);
            skillsList.getChildren().add(skills);
            equipmentList.getChildren().add(equipment);
            transportationBox.setSelected(volunteer.hasTransportationAccess());
            volunteerSection.setVisible(true);
            volunteerSection.setManaged(true);
        } else {
            family = new HouseholdEditor(true);
            family.addPeople(user.getAssociatedPeople());
            familySection.getChildren().add(family);
            familySection.setVisible(true);
            familySection.setManaged(true);
        }
    }

    /**
     * Checks the fields, updates the signed-in user and saves users.json.
     */
    @FXML
    private void save() {
        User user = Pages.user();
        if (user == null) return;
        validation.clear();
        showMessage("", false);
        String previousAddress = user.getAddress();
        var birthDate = birthDateField.enteredDate();
        if (!birthDateField.getEditor().getText().isBlank() && birthDate == null) {
            validation.show(birthDateField, "Enter a valid date of birth (YYYY-MM-DD).");
            return;
        }
        List<Person> people = user.getAssociatedPeople();
        if (family != null) {
            try {
                people = family.readPeople();
            } catch (HouseholdEditor.InvalidField error) {
                validation.show(error.field(), error.getMessage());
                return;
            }
        }
        VolunteerDetails volunteerDetails = skills == null ? null
                : new VolunteerDetails(skills.values(), equipment.values(), transportationBox.isSelected());
        switch (Pages.app().updateProfile(emailField.getText(), phoneField.getText(), addressField.getText(),
                birthDate, people, volunteerDetails)) {
            case INVALID_BIRTH_DATE -> validation.show(birthDateField, "Enter a valid date of birth (YYYY-MM-DD).");
            case INVALID_FAMILY -> validation.showIn(family,
                    "Enter a name and a valid date of birth for each family member.");
            case INVALID_EMAIL -> validation.show(emailField, "Enter a valid email address.");
            case INVALID_PHONE -> validation.show(phoneField, "Enter a US phone number with an area code, or leave it blank.");
            case INVALID_ADDRESS -> validation.show(addressField, "Enter your address as Street, City, State ZIP, or leave it blank.");
            case EMAIL_TAKEN -> validation.show(emailField, "That email is already in use for sign-in.");
            case SAVE_FAILED -> showMessage(Pages.app().hasSaveConflict()
                    ? "Another app session saved newer data. Reopen the app and try again."
                    : "Your changes could not be saved. Please try again.", true);
            case SAVED -> {
                boolean addressChanged = !Objects.equals(previousAddress, user.getAddress());
                if (addressChanged) Pages.resetDistances();
                onSaved.accept(addressChanged);
                updateBirthDateLabel(user);
                showMessage("Your changes were saved.", false);
            }
        }
    }

    private void updateBirthDateLabel(User user) {
        boolean required = user.getBirthDate() != null;
        birthDateLabel.setText(required ? "Date of birth *" : "Date of birth");
        birthDateField.setAccessibleText(required ? "Date of birth, required" : "Date of birth");
    }

    private void showMessage(String message, boolean error) {
        messageLabel.getStyleClass().remove(MESSAGE_ERROR);
        if (error) messageLabel.getStyleClass().add(MESSAGE_ERROR);
        messageLabel.setText(message);
    }
}
