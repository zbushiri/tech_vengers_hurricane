package controllers;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import model.Accommodation;
import model.HurricaneReliefApp.ShelterSaveResult;
import model.Shelter;
import model.ShelterStatus;
import techvengers_hurricane.App;

/** Displays a shelter's availability and services and lets verified volunteers edit them. */
public class ShelterDetailsController extends PageController {
    private static final DateTimeFormatter VERIFIED_AT = DateTimeFormatter.ofPattern("MMM d 'at' h:mm a");

    @Override
    protected boolean showWatermark() {
        return false;
    }

    @Override
    protected void build() {
        Shelter shelter = Pages.selectedShelter;
        Button back = new Button("← Back to shelters");
        back.getStyleClass().add("pg-text-button");
        back.setOnAction(e -> Pages.go("shelters"));
        body.getChildren().add(back);
        if (shelter != null) buildDetails(body, shelter, true);
    }

    static void showManagementPopup(Button anchor, Shelter shelter) {
        if (!Pages.app().getManagedShelters().contains(shelter)) return;

        SVGPath cross = new SVGPath();
        cross.setContent("M 1 1 L 9 9 M 9 1 L 1 9");
        cross.getStyleClass().add("volunteer-verification-cross");
        Button close = new Button("", cross);
        close.setAccessibleText("Close Manage shelter");
        close.getStyleClass().add("account-modal-close");
        HBox header = heading(Pages.label("Manage shelter", "rh-title"), close);
        header.getStyleClass().add("account-modal-header");

        VBox fields = new VBox(14);
        fields.getStyleClass().add("account-modal-body");
        buildDetails(fields, shelter, false);
        ScrollPane scroll = new ScrollPane(fields);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("account-modal-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox card = new VBox(header, scroll);
        card.getStyleClass().add("account-modal");
        StackPane popup = new StackPane(card);
        popup.getStyleClass().addAll("account-modal-shell", "shelter-management-popup");
        for (String stylesheet : List.of("shelterdetails.css", "account.css")) {
            popup.getStylesheets().add(ShelterDetailsController.class
                    .getResource("/techvengers_hurricane/" + stylesheet).toExternalForm());
        }
        close.setOnAction(event -> ((Stage) popup.getScene().getWindow()).close());
        Pages.showProfileDialog(anchor, popup, "Manage shelter", 780, 680);
    }

    private static void buildDetails(VBox body, Shelter shelter, boolean showDirections) {
        Label lastVerified = Pages.label("", "pg-small");
        VBox warning = new VBox(4, Pages.label("Availability can change quickly", "rh-value"), lastVerified);
        warning.getStyleClass().add("pg-warn");
        Runnable updateNotice = () -> {
            var timestamp = shelter.getLastUpdated();
            lastVerified.setText(timestamp == null ? "Call the shelter before traveling when possible."
                    : "Last verified " + timestamp.format(VERIFIED_AT) + ". Call before traveling when possible.");
        };
        updateNotice.run();

        boolean canEdit = Pages.app().getManagedShelters().contains(shelter);
        Label status = Pages.shelterStatusPill(shelter);
        VBox name = new VBox(5, Pages.label(shelter.getName(), "pg-h2"),
                Pages.label(Pages.addressWithDistance(shelter), "rh-muted"));
        VBox overview = Pages.card(heading(name, status));
        if (showDirections) {
            Label routeFeedback = Pages.label("", "pg-error-text");
            routeFeedback.managedProperty().bind(routeFeedback.textProperty().isNotEmpty());
            Button directions = new Button("Get directions");
            directions.getStyleClass().add("rh-btn-primary");
            directions.setOnAction(e -> {
                try {
                    App.showRouteMap(shelter);
                } catch (IOException ex) {
                    routeFeedback.setText("Could not open the route map.");
                }
            });
            overview.getChildren().addAll(directions, routeFeedback);
        }
        VBox availability = Pages.card();
        VBox services = Pages.card();
        VBox bring = Pages.card();

        showAvailability(availability, shelter, canEdit, () -> {
            Label updated = Pages.shelterStatusPill(shelter);
            status.setText(updated.getText());
            status.getStyleClass().setAll(updated.getStyleClass());
            updateNotice.run();
        });
        showWhatToBring(bring, shelter, canEdit, updateNotice);
        showServices(services, shelter, canEdit, () -> {
            if (!bring.getStyleClass().contains("shelter-editing")) {
                showWhatToBring(bring, shelter, canEdit, updateNotice);
            }
            updateNotice.run();
        });

        body.getChildren().addAll(warning, overview, availability, Pages.twoColumns(services, bring, 14));
    }

    private static void showAvailability(VBox card, Shelter shelter, boolean canEdit, Runnable onSaved) {
        Button edit = editButton("Edit availability and capacity");
        edit.setOnAction(e -> editAvailability(card, shelter, onSaved));
        ProgressBar occupancy = new ProgressBar(shelter.getOccupancy() / (double) Math.max(1, shelter.getCapacity()));
        occupancy.setMaxWidth(Double.MAX_VALUE);
        occupancy.setAccessibleText("Occupancy");
        card.getChildren().setAll(heading("Availability", canEdit ? edit : null),
                heading(Pages.label(shelter.getOccupancy() + " of " + shelter.getCapacity() + " spaces occupied", "rh-muted"),
                        Pages.label(shelter.getStatus() == ShelterStatus.OPEN ? shelter.getAvailableSpaces() + " beds left"
                                : "Not accepting residents", "rh-value")),
                occupancy);
        card.getStyleClass().remove("shelter-editing");
    }

    private static void editAvailability(VBox card, Shelter shelter, Runnable onSaved) {
        ComboBox<ShelterStatus> status = new ComboBox<>();
        status.getItems().setAll(ShelterStatus.values());
        status.setValue(shelter.getStatus());
        status.setMaxWidth(Double.MAX_VALUE);
        status.setConverter(new StringConverter<>() {
            @Override public String toString(ShelterStatus value) {
                if (value == null) return "";
                return switch (value) {
                    case OPEN -> "Open";
                    case FULL -> "Full";
                    case CLOSED -> "Closed";
                };
            }
            @Override public ShelterStatus fromString(String value) { return null; }
        });

        TextField occupancy = numberField(shelter.getOccupancy());
        TextField capacity = numberField(shelter.getCapacity());
        var counts = Pages.twoColumns(field("Occupied spaces", occupancy), field("Capacity", capacity), 12);
        Label feedback = Pages.label("", "pg-error-text");
        occupancy.textProperty().addListener((observable, before, after) -> feedback.setText(""));
        capacity.textProperty().addListener((observable, before, after) -> feedback.setText(""));
        status.valueProperty().addListener((observable, before, after) -> feedback.setText(""));
        Button save = saveButton();
        save.setOnAction(e -> {
            int beds;
            int occupied;
            try {
                occupied = Integer.parseInt(occupancy.getText());
                beds = Integer.parseInt(capacity.getText());
            } catch (NumberFormatException ex) {
                feedback.setText("Enter whole numbers for occupied spaces and capacity.");
                return;
            }

            int checkedIn = shelter.getOccupants().size();
            if (beds < 0 || occupied < 0 || occupied > beds) {
                feedback.setText("Occupied spaces must be between zero and capacity.");
                return;
            }
            if (occupied < checkedIn) {
                feedback.setText("At least " + checkedIn + " spaces are occupied by checked-in residents.");
                return;
            }
            if (status.getValue() == ShelterStatus.FULL && occupied != beds) {
                feedback.setText("Choose Full when all spaces are occupied.");
                return;
            }
            if (saved(Pages.app().saveShelterAvailability(shelter, status.getValue(), beds, occupied), feedback)) {
                showAvailability(card, shelter, true, onSaved);
                onSaved.run();
            }
        });
        showEditor(card, "Edit availability", new VBox(12, field("Shelter status", status), counts), feedback, save,
                () -> showAvailability(card, shelter, true, onSaved));
    }

    private static void showServices(VBox card, Shelter shelter, boolean canEdit, Runnable onSaved) {
        Button edit = editButton("Edit shelter services");
        edit.setOnAction(e -> editServices(card, shelter, onSaved));
        card.getChildren().setAll(heading("Shelter services", canEdit ? edit : null));
        for (Accommodation service : Accommodation.values()) {
            boolean available = shelter.getAccommodations().contains(service);
            card.getChildren().add(heading(Pages.label(Pages.accommodationName(service), "rh-value"),
                    Pages.pill(available ? "Available" : "Not listed", available ? "green" : "grey")));
        }
        card.getStyleClass().remove("shelter-editing");
    }

    private static void editServices(VBox card, Shelter shelter, Runnable onSaved) {
        EnumMap<Accommodation, CheckBox> options = new EnumMap<>(Accommodation.class);
        VBox fields = new VBox(6);
        for (Accommodation service : Accommodation.values()) {
            CheckBox option = new CheckBox(Pages.accommodationName(service));
            option.setWrapText(true);
            option.setSelected(shelter.getAccommodations().contains(service));
            option.setMaxWidth(Double.MAX_VALUE);
            option.getStyleClass().add("shelter-service-option");
            options.put(service, option);
            fields.getChildren().add(option);
        }
        Label feedback = Pages.label("", "pg-error-text");
        Button save = saveButton();
        save.setOnAction(e -> {
            var selected = options.entrySet().stream().filter(entry -> entry.getValue().isSelected())
                    .map(java.util.Map.Entry::getKey).toList();
            if (saved(Pages.app().saveShelterServices(shelter, selected), feedback)) {
                showServices(card, shelter, true, onSaved);
                onSaved.run();
            }
        });
        showEditor(card, "Edit shelter services", fields, feedback, save,
                () -> showServices(card, shelter, true, onSaved));
    }

    private static void showWhatToBring(VBox card, Shelter shelter, boolean canEdit, Runnable onSaved) {
        Button edit = editButton("Edit what to bring");
        edit.setOnAction(e -> editWhatToBring(card, shelter, onSaved));
        card.getChildren().setAll(heading("What to bring", canEdit ? edit : null));
        var items = shelter.getBringItems();
        for (String item : items) {
            var bullet = Pages.label("•", "shelter-bring-bullet");
            var text = Pages.label(item, "rh-muted");
            HBox.setHgrow(text, Priority.ALWAYS);
            card.getChildren().add(new HBox(8, bullet, text));
        }
        if (items.isEmpty()) card.getChildren().add(Pages.label("No items listed.", "rh-muted"));
        card.getStyleClass().remove("shelter-editing");
    }

    private static void editWhatToBring(VBox card, Shelter shelter, Runnable onSaved) {
        var items = new ItemListEditor("Add item", "Item to bring", shelter.getBringItems());

        Label feedback = Pages.label("", "pg-error-text");
        Button save = saveButton();
        save.setOnAction(e -> {
            if (saved(Pages.app().saveShelterBringItems(shelter, items.values()), feedback)) {
                showWhatToBring(card, shelter, true, onSaved);
                onSaved.run();
            }
        });
        showEditor(card, "Edit what to bring", items, feedback, save,
                () -> showWhatToBring(card, shelter, true, onSaved));
    }

    private static void showEditor(VBox card, String title, VBox fields, Label feedback, Button save, Runnable cancelEdit) {
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("rh-btn-secondary");
        cancel.setOnAction(e -> cancelEdit.run());
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        feedback.visibleProperty().bind(feedback.managedProperty());
        HBox actions = new HBox(8, cancel, save);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().add("shelter-editor-actions");
        fields.getStyleClass().add("shelter-editor-fields");
        card.getStyleClass().add("shelter-editing");
        card.getChildren().setAll(heading(title, null), fields, feedback, actions);
    }

    private static boolean saved(ShelterSaveResult result, Label feedback) {
        switch (result) {
            case SAVED -> { return true; }
            case REJECTED -> feedback.setText("This shelter update could not be applied.");
            case SAVE_FAILED -> feedback.setText(Pages.app().hasSaveConflict()
                    ? "Another app session saved newer data. Reopen the app before editing again."
                    : "Could not save your changes. Please try again.");
        }
        return false;
    }

    private static Button editButton(String label) {
        var pencil = new SVGPath();
        pencil.setContent("M 2 10 L 10 2 L 13 5 L 5 13 H 2 Z M 8.5 3.5 L 11.5 6.5");
        pencil.getStyleClass().add("shelter-edit-pencil");
        Button edit = new Button("", pencil);
        edit.setAccessibleText(label);
        edit.setTooltip(new javafx.scene.control.Tooltip(label));
        edit.getStyleClass().add("shelter-edit-button");
        return edit;
    }

    private static Button saveButton() {
        Button save = new Button("Save");
        save.getStyleClass().add("rh-btn-primary");
        return save;
    }

    private static TextField numberField(int value) {
        TextField field = new TextField(Integer.toString(value));
        field.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("[0-9]*") ? change : null));
        field.getStyleClass().add("pg-input");
        return field;
    }

    private static VBox field(String name, Node control) {
        Label label = Pages.label(name, "pg-field-label");
        label.setLabelFor(control);
        VBox box = new VBox(4, label, control);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static HBox heading(String label, Node right) {
        return heading(Pages.label(label, "pg-h3"), right);
    }

    private static HBox heading(Node label, Node right) {
        HBox row = new HBox(8, label);
        row.setAlignment(Pos.CENTER_LEFT);
        if (right != null) {
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            row.getChildren().addAll(gap, right);
        }
        return row;
    }
}
