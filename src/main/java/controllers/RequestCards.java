package controllers;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import model.PriorityLevel;
import model.ReliefRequest;

/**
 * Builds the request cards that volunteers see on Requests and My Assignments.
 * @author nate sheffield
 */
final class RequestCards {
    private RequestCards() { }

    static Label priority(ReliefRequest request) {
        PriorityLevel level = request.getPriority() == null ? PriorityLevel.MEDIUM : request.getPriority();
        String name = level.name().charAt(0) + level.name().substring(1).toLowerCase(java.util.Locale.ROOT);
        String tone = switch (level) {
            case HIGH, CRITICAL -> "alert";
            case MEDIUM -> "gold";
            default -> "grey";
        };
        return Pages.pill(name + " priority", tone);
    }

    /**
     * A small grey heading with a bold value under it.
     * @param name heading
     * @param value value
     * @return the fact
     */
    static VBox fact(String name, String value) {
        return new VBox(2, Pages.label(name, "rh-kicker"), Pages.label(value, "rh-value"));
    }

    /**
     * Grey "nothing here" card.
     * @param title big text
     * @param text supporting text label
     * @param button optional button, or null
     * @return the card
     */
    static VBox empty(String title, String text, Button button) {
        VBox card = Pages.card(Pages.label("☰", "pg-empty-icon"), Pages.label(title, "pg-h3"), Pages.label(text, "rh-muted"));
        if (button != null) card.getChildren().add(button);
        card.setAlignment(Pos.CENTER);
        return card;
    }

    /**
     * Summary bar shown at the top of the volunteer pages.
     * @param title bold text
     * @param text supporting text label
     * @param right node on the right
     * @return the bar
     */
    static BorderPane summary(String title, Label text, Node status) {
        VBox copy = new VBox(2, Pages.label(title, "pg-h3"), text);
        copy.setMinWidth(0);
        BorderPane bar = new BorderPane(copy);
        bar.getStyleClass().add("pg-summary");
        BorderPane.setAlignment(status, Pos.CENTER_RIGHT);
        Runnable positionStatus = () -> {
            if (bar.getWidth() >= 560) {
                bar.setBottom(null);
                bar.setRight(status);
                BorderPane.setMargin(status, new javafx.geometry.Insets(0, 0, 0, 12));
            } else {
                bar.setRight(null);
                bar.setBottom(status);
                BorderPane.setMargin(status, new javafx.geometry.Insets(8, 0, 0, 0));
            }
        };
        bar.widthProperty().addListener((observable, before, after) -> positionStatus.run());
        positionStatus.run();
        return bar;
    }

    /**
     * Message label used after an action.
     * @return the label
     */
    static Label message() {
        Label label = Pages.label("", "rh-value");
        label.setVisible(false);
        label.setManaged(false);
        return label;
    }

    /**
     * Shows a message.
     * @param label the message label
     * @param text the text
     */
    static void say(Label label, String text) {
        label.setText(text);
        label.setVisible(true);
        label.setManaged(true);
    }
}
