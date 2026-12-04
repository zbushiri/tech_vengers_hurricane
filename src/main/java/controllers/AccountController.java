package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import location.Address;
import model.User;

/**
 * Supplies existing account information to the editable account scene shell.
 */
public class AccountController {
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

        if (!email.contains("@") || !email.contains(".")) {
            messageLabel.setText("Enter a valid email address.");
            return;
        }
        if (phone.isEmpty()) {
            messageLabel.setText("Enter a phone number.");
            return;
        }
        if (!address.isEmpty() && Address.fromString(address) == null) {
            messageLabel.setText("Enter your address as Street, City, State ZIP.");
            return;
        }

        user.setEmail(email);
        user.setPhoneNumber(phone);
        user.setAddress(address);
        if (Pages.app().saveData()) {
            messageLabel.setText("Your changes were saved.");
        } else {
            messageLabel.setText("Your changes could not be saved. Please try again.");
        }
    }
}