package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.scene.control.TextField;
import location.Address;
import model.User;

/**
 * Supplies existing account information to the editable account scene shell.
 */
public class AccountController {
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
                    messageLabel.setText("Could not verify this volunteer.");
                } else if (!Pages.save()) {
                    messageLabel.setText("Verification could not be saved. Retry saving before closing the app.");
                } else {
                    messageLabel.setText("Volunteer verification saved.");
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
        String email = emailField.getText().trim();
        String phone = phoneField.getText().trim();
        String address = addressField.getText().trim();

        if (phone.isEmpty()) {
            messageLabel.setText("Enter a phone number.");
            return;
        }
        if (!address.isEmpty() && Address.fromString(address) == null) {
            messageLabel.setText("Enter your address as Street, City, State ZIP.");
            return;
        }

        String previousAddress = user.getAddress();
        switch (Pages.app().updateProfile(email, phone, address)) {
            case INVALID_EMAIL -> messageLabel.setText("Enter a valid email address.");
            case EMAIL_TAKEN -> messageLabel.setText("That email is already in use for sign-in.");
            case SAVE_FAILED -> messageLabel.setText("Your changes could not be saved. Please try again.");
            case SAVED -> {
                if (!java.util.Objects.equals(previousAddress, user.getAddress())) {
                    Pages.resetDistances();
                }
                messageLabel.setText("Your changes were saved.");
            }
        }
    }
}