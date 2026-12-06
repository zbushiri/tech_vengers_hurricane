package controllers;

import java.util.Map;

import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.layout.VBox;
import model.AccountRole;
import model.HurricaneReliefApp.RegistrationResult;
import model.PasswordRules;
import techvengers_hurricane.App;

/**
 * Handles the create account screen. New passwords must meet {@link PasswordRules}.
 * @author Team Tech-vengers
 * @author nate sheffield
 */
public class SignupController {
    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public SignupController() { }

    @FXML private TextField firstNameField;
    @FXML private TextField lastNameField;
    @FXML private BirthDatePicker birthDateField;
    @FXML private TextField usernameField;
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField addressField;
    @FXML private VBox volunteerFields;
    @FXML private Label skillsLabel;
    @FXML private VBox skillsList;
    @FXML private Label equipmentLabel;
    @FXML private VBox equipmentList;
    @FXML private CheckBox transportationBox;
    @FXML private ComboBox<String> roleBox;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private Label errorLabel;

    private final ItemListEditor skills = ItemListEditor.withRequiredFirstItem("Add a skill", "Skill");
    private final ItemListEditor equipment = ItemListEditor.withRequiredFirstItem("Add equipment", "Equipment item");
    private final FormFeedback volunteerFeedback = new FormFeedback();
    private Runnable backAction;

    void setBackAction(Runnable backAction) {
        this.backAction = backAction;
    }

    @FXML
    private void initialize() {
        roleBox.getItems().setAll("Resident", "Volunteer");
        skillsList.getChildren().add(skills);
        equipmentList.getChildren().add(equipment);
        skillsLabel.setLabelFor(skills.firstItem());
        equipmentLabel.setLabelFor(equipment.firstItem());
        roleBox.valueProperty().addListener((observable, previous, current) -> volunteerFeedback.clear());
        roleBox.skinProperty().addListener((observable, previous, current) -> {
            if (current instanceof ComboBoxListViewSkin<?> skin) {
                skin.getPopupContent().getStyleClass().add("form-select-options");
            }
        });
        volunteerFields.visibleProperty().bind(roleBox.valueProperty().isEqualTo("Volunteer"));
        volunteerFields.managedProperty().bind(volunteerFields.visibleProperty());
        errorLabel.visibleProperty().bind(errorLabel.textProperty().isNotEmpty());
        errorLabel.managedProperty().bind(errorLabel.visibleProperty());
    }

    /**
     * Checks the form and creates the account. A password that does not meet the
     * password rules is refused with a red message until the user fixes it.
     */
    @FXML
    private void createAccount() {
        volunteerFeedback.clear();
        errorLabel.setText("");
        String firstName = firstNameField.getText().trim();
        String lastName = lastNameField.getText().trim();
        String username = usernameField.getText().trim();
        String email = emailField.getText().trim();
        String password = passwordField.getText();
        String selectedRole = roleBox.getValue();

        if (firstName.isEmpty() || lastName.isEmpty() || username.isEmpty()
                || email.isEmpty() || password.isBlank() || selectedRole == null) {
            errorLabel.setText("Enter your name, username, email, and password, and choose an account type.");
            return;
        }

        if (!PasswordRules.isValid(password)) {
            errorLabel.setText(PasswordRules.MESSAGE);
            passwordField.requestFocus();
            return;
        }

        if (!password.equals(confirmPasswordField.getText())) {
            errorLabel.setText("Passwords do not match.");
            return;
        }

        if (!password.equals(password.trim())) {
            errorLabel.setText("Remove any spaces at the beginning or end of your password.");
            return;
        }

        AccountRole role = "Volunteer".equals(selectedRole)
                ? AccountRole.VOLUNTEER : AccountRole.RESIDENT;

        if (role == AccountRole.VOLUNTEER && !validateVolunteerDetails()) return;

        RegistrationResult result = App.getReliefApp().registerAccount(role, Map.ofEntries(
                Map.entry("firstName", firstName),
                Map.entry("lastName", lastName),
                Map.entry("username", username),
                Map.entry("password", password),
                Map.entry("email", email),
                Map.entry("phoneNumber", phoneField.getText().trim()),
                Map.entry("address", addressField.getText().trim()),
                Map.entry("skills", skills.values()),
                Map.entry("equipment", equipment.values()),
                Map.entry("transportationAccess", transportationBox.isSelected()),
                Map.entry("birthDate", birthDateField.getEditor().getText())
        ));

        switch (result) {
            case CREATED -> backToLogin();
            case USERNAME_TAKEN -> errorLabel.setText("That username is taken. Choose a different one.");
            case EMAIL_TAKEN -> errorLabel.setText("That email is already in use for sign-in.");
            case INVALID_BIRTH_DATE -> {
                errorLabel.setText("Enter a valid date of birth (YYYY-MM-DD).");
                birthDateField.requestFocus();
            }
            case INVALID_PASSWORD -> errorLabel.setText(PasswordRules.MESSAGE);
            case INVALID_ADDRESS -> errorLabel.setText("Enter an address as Street, City, State ZIP.");
            case INVALID_PHONE -> {
                errorLabel.setText("Enter a US phone number with an area code, or leave it blank.");
                phoneField.requestFocus();
            }
            case INVALID_EMAIL -> errorLabel.setText("Enter a valid email address.");
            case INVALID_DETAILS -> errorLabel.setText("Choose a username with at least six characters.");
            case SAVE_FAILED -> errorLabel.setText("Could not save your account. Please try again.");
        }
    }

    private boolean validateVolunteerDetails() {
        if (skills.firstItem().getText().isBlank()) {
            volunteerFeedback.show(skills.firstItem(), "Enter at least one skill.");
            return false;
        }
        if (equipment.firstItem().getText().isBlank()) {
            volunteerFeedback.show(equipment.firstItem(), "Enter at least one equipment item.");
            return false;
        }
        return true;
    }

    @FXML
    private void backToLogin() {
        backAction.run();
    }
}
