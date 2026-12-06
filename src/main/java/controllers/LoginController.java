package controllers;

import java.io.IOException;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.InputEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import techvengers_hurricane.App;

/**
 * Handles the login form and sends the user to their account screen.
 * @author Team Tech-vengers
 */
public class LoginController {
    @FXML private HBox stormAlert;
    @FXML private Label stormName;
    @FXML private ScrollPane authScroll;
    @FXML private HBox authLayout;
    @FXML private VBox signInCard;

    private boolean switchingCard;

    @FXML
    private void initialize() {
        Pages.showStormAlert(stormAlert, stormName);
        errorLabel.visibleProperty().bind(errorLabel.textProperty().isNotEmpty());
        errorLabel.managedProperty().bind(errorLabel.visibleProperty());
        authScroll.addEventFilter(InputEvent.ANY, event -> {
            if (switchingCard) {
                event.consume();
            }
        });
    }

    /**
     * Creates the controller for the login screen.
     */
    public LoginController() { }

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label errorLabel;

    /**
     * Checks the entered credentials and opens the user home screen when they match an account.
     * @throws IOException if the user home FXML resource cannot be loaded
     */
    @FXML
    private void login() throws IOException {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();

        if (username.isEmpty()) {
            errorLabel.setText("Please enter your username or email.");
            usernameField.requestFocus();
            return;
        }

        if (password.isBlank()) {
            errorLabel.setText("Please enter your password.");
            passwordField.requestFocus();
            return;
        }

        if (App.getReliefApp().login(username, password)) {
            Pages.resetDistances();
            App.setRoot("rolehome");
        } else {
            errorLabel.setText("Incorrect username, email, or password.");
            passwordField.clear();
        }
    }

    /**
     * Replaces the sign-in card with the registration form.
     * @throws IOException if the signup FXML resource cannot be loaded
     */
    @FXML
    private void openSignUp() throws IOException {
        if (switchingCard) return;

        var loader = new FXMLLoader(App.class.getResource("signup.fxml"));
        Parent signupCard = loader.load();
        SignupController signup = loader.getController();
        signup.setBackAction(() -> transitionToCard(signupCard, signInCard, false));

        passwordField.clear();
        errorLabel.setText("");
        transitionToCard(signInCard, signupCard, true);
    }

    private void transitionToCard(Parent current, Parent replacement, boolean showSignup) {
        if (switchingCard) return;

        switchingCard = true;

        // Hide the layout change while keeping the skyline and header visible.
        var transition = new Timeline(
                new KeyFrame(Duration.millis(240), event -> {
                    if (showSignup) {
                        authLayout.getStyleClass().add("signup-open");
                    } else {
                        authLayout.getStyleClass().remove("signup-open");
                    }
                    authScroll.setFitToHeight(!showSignup);
                    authLayout.getChildren().set(authLayout.getChildren().indexOf(current), replacement);
                    authScroll.setVvalue(authScroll.getVmin());
                }, new KeyValue(authScroll.vvalueProperty(), authScroll.getVmin(), Interpolator.EASE_BOTH),
                   new KeyValue(authLayout.opacityProperty(), 0, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(460),
                        new KeyValue(authLayout.opacityProperty(), 1, Interpolator.EASE_BOTH))
        );
        transition.setOnFinished(event -> {
            switchingCard = false;
            if (showSignup) {
                replacement.requestFocus();
            } else {
                usernameField.requestFocus();
            }
        });
        transition.play();
    }
}
