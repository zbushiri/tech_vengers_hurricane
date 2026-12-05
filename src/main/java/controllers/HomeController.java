package controllers;

import java.io.IOException;
import javafx.fxml.FXML;
import techvengers_hurricane.App;

/**
 * Handles navigation from the home screen to the login screen.
 * @author Team Tech-vengers
 */
public class HomeController {
    @FXML private javafx.scene.layout.HBox stormAlert;
    @FXML private javafx.scene.control.Label stormName;

    @FXML
    private void initialize() {
        Pages.showStormAlert(stormAlert, stormName);
    }

    /**
     * Creates the controller for the home screen.
     */
    public HomeController() { }


    /**
     * Returns to the login screen.
     * @throws IOException if the login FXML resource cannot be loaded
     */
    @FXML
    private void goToLogin() throws IOException {
        App.setRoot("login");
    }
}
