package controllers;

import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;
import model.User;

/** Displays the signed-in user's profile and opens Account settings. */
public class ProfileCardController {
    @FXML private MenuButton profileButton;
    @FXML private MenuItem verifyVolunteersItem;
    @FXML private Label initialsLabel, nameLabel, emailLabel;
    private final PauseTransition closeDelay = new PauseTransition(Duration.millis(250));
    private boolean openedByHover;
    private Node popupContent;
    private Consumer<Boolean> onProfileSaved = addressChanged -> { };

    @FXML
    private void initialize() {
        emailLabel.visibleProperty().bind(emailLabel.textProperty().isNotEmpty());
        emailLabel.managedProperty().bind(emailLabel.visibleProperty());
        verifyVolunteersItem.setVisible(Pages.app().canVerifyVolunteers());
        refreshProfile();
        closeDelay.setOnFinished(event -> profileButton.hide());
        profileButton.setOnMouseEntered(event -> {
            closeDelay.stop();
            if (!profileButton.isShowing()) {
                openedByHover = true;
                profileButton.show();
            }
        });
        profileButton.setOnMouseExited(event -> closeAfterHover());
        profileButton.setOnShown(event -> watchPopup());
        profileButton.setOnHidden(event -> {
            closeDelay.stop();
            openedByHover = false;
        });
        profileButton.addEventFilter(MouseEvent.MOUSE_PRESSED, ProfileCardController::consumePrimaryButtonEvent);
        profileButton.addEventFilter(MouseEvent.MOUSE_RELEASED, ProfileCardController::consumePrimaryButtonEvent);
        profileButton.addEventFilter(MouseEvent.MOUSE_CLICKED, this::handleProfileClick);
    }

    private void watchPopup() {
        var popup = profileButton.getItems().getFirst().getParentPopup();
        if (popup == null || popup.getSkin() == null) return;
        Node content = popup.getSkin().getNode();
        if (content == popupContent) return;
        popupContent = content;
        content.addEventHandler(MouseEvent.MOUSE_ENTERED, event -> closeDelay.stop());
        content.addEventHandler(MouseEvent.MOUSE_EXITED, event -> closeAfterHover());
    }

    private void closeAfterHover() {
        if (openedByHover && profileButton.isShowing()) closeDelay.playFromStart();
    }

    private void handleProfileClick(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || !event.isStillSincePress()) return;
        event.consume();
        closeDelay.stop();
        if (profileButton.isShowing() && !openedByHover) {
            profileButton.hide();
        } else {
            openedByHover = false;
            profileButton.show();
        }
    }

    private static void consumePrimaryButtonEvent(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY) event.consume();
    }

    @FXML
    private void openAccount() {
        profileButton.hide();
        openAccount(profileButton);
    }

    void openAccount(Node anchor) {
        AccountController.show(anchor, addressChanged -> {
            refreshProfile();
            onProfileSaved.accept(addressChanged);
        });
    }

    void setOnProfileSaved(Consumer<Boolean> onProfileSaved) {
        this.onProfileSaved = onProfileSaved;
    }

    @FXML
    private void openVolunteerVerification() {
        profileButton.hide();
        VolunteerVerificationController.show(profileButton);
    }

    @FXML
    private void logout() throws java.io.IOException {
        Pages.logout();
    }

    private void refreshProfile() {
        User user = Pages.user();
        if (user != null) {
            initialsLabel.setText(initials(user));
            nameLabel.setText(user.getFirstName() + " " + user.getLastName());
            emailLabel.setText(user.getEmail() == null ? "" : user.getEmail().strip());
        }
    }

    static String initials(User user) {
        return initial(user.getFirstName()) + initial(user.getLastName());
    }

    /**
     * Returns the first letter of a name in upper case.
     * @param name the name
     * @return the initial, or an empty string
     */
    static String initial(String name) {
        return name == null || name.isEmpty() ? "" : name.substring(0, 1).toUpperCase();
    }
}
