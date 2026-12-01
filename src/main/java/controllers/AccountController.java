package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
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
     * Leaves saving for the teammate who implements account editing.
     */
    @FXML
    private void save() {
        messageLabel.setText("Account editing will be connected here.");
    }
}
