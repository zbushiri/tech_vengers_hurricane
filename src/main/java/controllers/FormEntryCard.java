package controllers;

import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableStringValue;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

/** Shared collapsible editor for a person or a pet. */
class FormEntryCard extends VBox {
    final VBox fields = new VBox(9);

    FormEntryCard() {
        getStyleClass().add("form-entry-card");
        fields.setVisible(false);
        fields.managedProperty().bind(fields.visibleProperty());
        fields.getStyleClass().add("form-entry-fields");
    }

    void addHeader(ObservableStringValue name, ObservableStringValue markerText, Button remove) {
        var title = Pages.label("", "form-entry-title");
        title.textProperty().bind(name);
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);

        var initials = Pages.label("", "form-entry-initials");
        initials.textProperty().bind(markerText);
        SVGPath plusIcon = new SVGPath();
        plusIcon.setContent("M 0 5 H 10 M 5 0 V 10");
        plusIcon.getStyleClass().add("form-entry-plus");
        StackPane avatar = new StackPane(initials, plusIcon);
        avatar.getStyleClass().add("form-entry-avatar");
        var plus = PseudoClass.getPseudoClass("plus");
        avatar.pseudoClassStateChanged(plus, "+".equals(markerText.get()));
        markerText.addListener((observable, before, after) ->
                avatar.pseudoClassStateChanged(plus, "+".equals(after)));

        SVGPath chevron = new SVGPath();
        chevron.setContent("M 0 0 L 4 4 L 8 0");
        chevron.getStyleClass().add("form-entry-chevron");
        chevron.rotateProperty().bind(Bindings.when(fields.visibleProperty()).then(180.0).otherwise(0.0));
        HBox identity = new HBox(8, avatar, title, chevron);
        identity.setAlignment(Pos.CENTER_LEFT);

        Button disclosure = new Button("", identity);
        disclosure.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        disclosure.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(disclosure, Priority.ALWAYS);
        disclosure.getStyleClass().add("form-entry-disclosure");
        disclosure.accessibleTextProperty().bind(Bindings.concat(
                Bindings.when(fields.visibleProperty()).then("Collapse ").otherwise("Edit "), name));
        disclosure.setOnAction(event -> {
            if (fields.isVisible()) fields.setVisible(false);
            else expand();
        });

        HBox header = new HBox(5, disclosure);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("form-entry-header");
        if (remove != null) header.getChildren().add(remove);
        var expanded = PseudoClass.getPseudoClass("expanded");
        fields.visibleProperty().addListener((observable, before, visible) ->
                header.pseudoClassStateChanged(expanded, visible));
        getChildren().addAll(header, fields);
    }

    void expand() {
        if (getParent() instanceof VBox list) {
            for (var child : list.getChildren()) {
                if (child instanceof FormEntryCard card) card.fields.setVisible(card == this);
            }
        }
    }
}
