package controllers;

import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

final class ItemListEditor extends VBox {
    private final List<TextField> items = new ArrayList<>();
    private final Button add;
    private final String itemPrompt;
    private final boolean requireFilledItem;

    ItemListEditor(String addLabel, String itemPrompt, List<String> initialItems) {
        this(addLabel, itemPrompt, initialItems, false);
    }

    ItemListEditor(String addLabel, String itemPrompt, List<String> initialItems, boolean requireFilledItem) {
        super(8);
        this.requireFilledItem = requireFilledItem;
        this.itemPrompt = itemPrompt;
        add = new Button(addLabel);
        add.getStyleClass().add("item-list-add");
        add.setOnAction(event -> addItem("", true).requestFocus());
        getChildren().add(add);

        initialItems.forEach(value -> addItem(value, true));
    }

    static ItemListEditor withRequiredFirstItem(String addLabel, String itemPrompt) {
        var editor = new ItemListEditor(addLabel, itemPrompt, List.of(), true);
        editor.addItem("", false);
        return editor;
    }

    TextField firstItem() {
        return items.getFirst();
    }

    List<String> values() {
        return items.stream().map(TextField::getText).toList();
    }

    private TextField addItem(String value, boolean removable) {
        TextField item = new TextField(value);
        item.setPromptText(itemPrompt);
        item.setAccessibleText(removable ? itemPrompt : itemPrompt + ", required");
        item.setMinWidth(0);
        item.getStyleClass().add("pg-input");
        HBox.setHgrow(item, Priority.ALWAYS);

        Node row = removable ? removableRow(item) : new VBox(4, item);
        getChildren().add(items.size(), row);
        items.add(item);
        updateAddState();
        return item;
    }

    private HBox removableRow(TextField item) {
        SVGPath trash = new SVGPath();
        trash.setContent("M 1 3 H 13 M 5 3 V 1 H 9 V 3 M 3 3 L 4 13 H 10 L 11 3 M 6 6 V 10 M 8 6 V 10");
        trash.getStyleClass().add("item-list-trash");

        Button remove = new Button("", trash);
        remove.setTooltip(new Tooltip("Remove item"));
        remove.accessibleTextProperty().bind(item.textProperty()
                .map(text -> text.isBlank() ? "Remove blank item" : "Remove " + text));
        remove.getStyleClass().add("item-list-remove");

        HBox row = new HBox(8, item, remove);
        row.setAlignment(Pos.CENTER_LEFT);
        remove.setOnAction(event -> {
            items.remove(item);
            getChildren().remove(row);
            updateAddState();
            if (add.isDisabled()) {
                items.getLast().requestFocus();
            } else {
                add.requestFocus();
            }
        });
        return row;
    }

    private void updateAddState() {
        if (!requireFilledItem) return;

        add.disableProperty().unbind();
        if (items.isEmpty()) {
            add.setDisable(false);
        } else {
            add.disableProperty().bind(items.getLast().textProperty().map(String::isBlank));
        }
    }
}
