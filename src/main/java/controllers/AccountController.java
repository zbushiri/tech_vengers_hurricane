package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.scene.control.TextField;
import java.util.List;
import model.User;

/**
 * Supplies existing account information to the editable account scene shell.
 */
public class AccountController {
    private static final String FIELD_ERROR = "pg-input-error";
    private static final String MESSAGE_ERROR = "pg-error-text";
    @FXML private ProfileCardController profileCardController;
    @FXML private VBox volunteerReview;
    @FXML private Label nameLabel;
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField addressField;
    @FXML private Label messageLabel;

    /** Loads the signed-in user's information into the Scene Builder fields. */
    @FXML
    private void initialize() {
        User user = Pages.user();
        if (user == null) return;
        nameLabel.setText(user.getFirstName() + " " + user.getLastName());
        emailField.setText(user.getEmail());
        phoneField.setText(user.getPhoneNumber());
        addressField.setText(user.getAddress());
        for (TextField field : List.of(emailField, phoneField, addressField)) {
            field.textProperty().addListener((observable, before, after) -> {
                if (field.getStyleClass().remove(FIELD_ERROR)) showMessage("", false);
            });
        }
        loadVolunteerReviews();
    }

    private void loadVolunteerReviews() {
        volunteerReview.getChildren().clear();
        boolean allowed = Pages.app().canVerifyVolunteers();
        volunteerReview.setVisible(allowed);
        volunteerReview.setManaged(allowed);
        if (!allowed) return;
        volunteerReview.getChildren().add(new Label("Volunteer verification"));
        volunteerReview.getChildren().add(new Label("Confirm a completed background check before marking a volunteer verified."));
        for (User candidate : Pages.app().getPendingVolunteers()) {
            Button verify = new Button("Confirm background check: " + candidate.getUsername());
            verify.setOnAction(event -> {
                javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.CONFIRMATION,
                        "Confirm that the background check for " + candidate.getUsername() + " has been completed and approved.",
                        javafx.scene.control.ButtonType.OK, javafx.scene.control.ButtonType.CANCEL);
                if (confirm.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL)
                        != javafx.scene.control.ButtonType.OK) return;
                if (!Pages.app().verifyVolunteer(candidate.getUsername())) {
                    showMessage("Could not verify this volunteer.", true);
                } else if (!Pages.save()) {
                    showMessage("Verification could not be saved. Retry saving before closing the app.", true);
                } else {
                    showMessage("Volunteer verification saved.", false);
                    loadVolunteerReviews();
                }
            });
            volunteerReview.getChildren().add(verify);
        }
        if (Pages.app().getPendingVolunteers().isEmpty()) volunteerReview.getChildren().add(new Label("No pending volunteers."));
    }

    /**
     * Checks the fields, updates the signed-in user and saves users.json.
     */
    @FXML
    private void save() {
        User user = Pages.user();
        if (user == null) return;
        for (TextField field : List.of(emailField, phoneField, addressField)) {
            field.getStyleClass().remove(FIELD_ERROR);
        }
        String previousAddress = user.getAddress();
        switch (Pages.app().updateProfile(emailField.getText(), phoneField.getText(), addressField.getText())) {
            case INVALID_EMAIL -> showFieldError(emailField, "Enter a valid email address.");
            case INVALID_PHONE -> showFieldError(phoneField, "Enter a US phone number with an area code, or leave it blank.");
            case INVALID_ADDRESS -> showFieldError(addressField, "Enter your address as Street, City, State ZIP, or leave it blank.");
            case EMAIL_TAKEN -> showFieldError(emailField, "That email is already in use for sign-in.");
            case SAVE_FAILED -> showMessage(Pages.app().hasSaveConflict()
                    ? "Another app session saved newer data. Reopen the app and try again."
                    : "Your changes could not be saved. Please try again.", true);
            case SAVED -> {
                if (!java.util.Objects.equals(previousAddress, user.getAddress())) Pages.resetDistances();
                profileCardController.refreshProfile();
                showMessage("Your changes were saved.", false);
            }
        }
    }

    private void showFieldError(TextField field, String message) {
        field.getStyleClass().add(FIELD_ERROR);
        field.requestFocus();
        showMessage(message, true);
    }

    private void showMessage(String message, boolean error) {
        messageLabel.getStyleClass().remove(MESSAGE_ERROR);
        if (error) messageLabel.getStyleClass().add(MESSAGE_ERROR);
        messageLabel.setText(message);
    }
}
