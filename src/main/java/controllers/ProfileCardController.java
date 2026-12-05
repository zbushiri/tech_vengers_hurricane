package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import model.User;

/** Displays the signed-in user's profile and opens Account settings. */
public class ProfileCardController {
    @FXML private Button profileButton;
    @FXML private Label initialsLabel, nameLabel, emailLabel;

    @FXML
    private void initialize() {
        if ("account".equals(Pages.current)) profileButton.getStyleClass().add("rh-profile-active");
        refreshProfile();
    }

    @FXML
    private void openAccount() {
        if (!"account".equals(Pages.current)) Pages.go("account");
    }

    void refreshProfile() {
        User user = Pages.user();
        if (user != null) {
            initialsLabel.setText(initial(user.getFirstName()) + initial(user.getLastName()));
            nameLabel.setText(user.getFirstName() + " " + user.getLastName());
            emailLabel.setText(user.getEmail());
        }
    }

    /**
     * Returns the first letter of a name in upper case.
     * @param name the name
     * @return the initial, or an empty string
     */
    private static String initial(String name) {
        return name == null || name.isEmpty() ? "" : name.substring(0, 1).toUpperCase();
    }
}
