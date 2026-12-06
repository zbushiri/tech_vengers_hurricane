package controllers;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

/** Places the current validation message beside its field or section. */
final class FormFeedback {
    private static final String ERROR_STYLE = "pg-input-error";
    private Control field;
    private Label message;
    private VBox container;
    private TextInputControl editor;
    private String previousHelp;
    private final ChangeListener<String> clearOnEdit = (observable, before, after) -> clear();

    void show(Control input, String text) {
        clear();
        field = input;
        field.getStyleClass().add(ERROR_STYLE);
        previousHelp = input.getAccessibleHelp();
        input.setAccessibleHelp(text);
        if (input instanceof TextInputControl textInput) editor = textInput;
        else if (input instanceof BirthDatePicker date) editor = date.getEditor();
        if (editor != null) editor.textProperty().addListener(clearOnEdit);
        VBox group = (VBox) input.getParent();
        place(group, group.getChildren().indexOf(input) + 1, text);
        input.requestFocus();
    }

    void showIn(VBox section, String text) {
        clear();
        place(section, section.getChildren().size(), text);
    }

    private void place(VBox group, int index, String text) {
        container = group;
        Label error = Pages.label(text, "form-field-error");
        message = error;
        error.setMaxWidth(Double.MAX_VALUE);
        group.getChildren().add(index, error);
        Platform.runLater(() -> {
            if (error == message && error.getScene() != null) reveal(field == null ? error : field, error);
        });
    }

    void clear() {
        if (editor != null) editor.textProperty().removeListener(clearOnEdit);
        if (field != null) {
            field.getStyleClass().remove(ERROR_STYLE);
            field.setAccessibleHelp(previousHelp);
        }
        if (container != null) container.getChildren().remove(message);
        editor = null;
        field = null;
        previousHelp = null;
        container = null;
        message = null;
    }

    static void reveal(Node first, Node last) {
        for (Parent parent = last.getParent(); parent != null; parent = parent.getParent()) {
            if (!(parent instanceof ScrollPane scroll)) continue;
            scroll.applyCss();
            scroll.layout();
            var viewport = scroll.lookup(".viewport");
            if (viewport == null) return;
            Bounds visible = viewport.localToScene(viewport.getBoundsInLocal());
            Bounds firstBounds = first.localToScene(first.getBoundsInLocal());
            Bounds lastBounds = last.localToScene(last.getBoundsInLocal());
            Bounds target = new javafx.geometry.BoundingBox(lastBounds.getMinX(), firstBounds.getMinY(),
                    lastBounds.getWidth(), lastBounds.getMaxY() - firstBounds.getMinY());
            if (target.getMinY() >= visible.getMinY() && target.getMaxY() <= visible.getMaxY()) return;
            Node content = scroll.getContent();
            Bounds bounds = content.localToScene(content.getBoundsInLocal());
            double range = bounds.getHeight() - visible.getHeight();
            if (range > 0) {
                double fraction = Math.clamp((target.getCenterY() - bounds.getMinY()
                        - visible.getHeight() / 2) / range, 0, 1);
                scroll.setVvalue(scroll.getVmin() + fraction * (scroll.getVmax() - scroll.getVmin()));
            }
            return;
        }
    }
}
