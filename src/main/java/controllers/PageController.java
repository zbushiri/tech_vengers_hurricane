package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Base class for the pages after login: asks the page to build its body.
 * @author nate sheffield
 */
public abstract class PageController {
    /** Whole page, used to show pop-up dialogs on top. */
    @FXML protected StackPane root;
    /** Small grey text above the title. */
    @FXML protected Label eyebrowLabel;
    /** Page title. */
    @FXML protected Label titleLabel;
    /** Optional button in the header. */
    @FXML protected Button headerButton;
    /** Page contents. */
    @FXML protected VBox body;

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    protected PageController() { }

    /**
     * Builds the page and fits its contents.
     */
    @FXML
    private void initialize() {
        if (showWatermark()) Pages.addWatermark(root);
        build();
        Pages.fit(body);
    }

    /**
     * Shows the header button.
     * @param text button text
     * @param action what the button does
     */
    protected void showHeaderButton(String text, Runnable action) {
        headerButton.setText(text);
        headerButton.setVisible(true);
        headerButton.setManaged(true);
        headerButton.setOnAction(e -> action.run());
    }

    /**
     * Whether the faint gamecock logo is drawn behind the page; pages that are already full turn it off.
     * @return true to show the logo
     */
    protected boolean showWatermark() {
        return true;
    }

    /**
     * Builds the page body.
     */
    protected abstract void build();
}
