package controllers;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import java.util.ArrayList;
import java.util.List;
import model.ShelterStatus;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import model.Accommodation;
import model.Shelter;
import model.User;
import techvengers_hurricane.App;

/**
 * Full details for one shelter: availability, a live route map with travel options, services and what to bring.
 * @author nate sheffield
 */
public class ShelterDetailsController extends PageController {

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public ShelterDetailsController() { }

    /**
     * Builds the shelter detail cards.
     */
    @Override
    protected void build() {
        Button back = new Button("← Back to shelters");
        back.getStyleClass().add("pg-text-button");
        back.setOnAction(e -> Pages.go("shelters"));
        body.getChildren().add(back);
        Shelter shelter = Pages.selectedShelter;
        if (shelter == null) return;
        boolean open = Pages.isOpen(shelter);
        boolean pets = shelter.getAccommodations().contains(Accommodation.PET_FRIENDLY);
        boolean medical = shelter.getAccommodations().contains(Accommodation.MEDICAL_SUPPORT);

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox heading = new HBox(new VBox(2, Pages.label(Pages.distance(shelter) + " away", "rh-kicker"),
                Pages.label(shelter.getName(), "pg-h2")), gap, SheltersController.statusPill(shelter));
        int capacity = Math.max(1, shelter.getCapacity());
        int occupied = shelter.getOccupancy();
        ProgressBar bar = new ProgressBar(Math.min(1.0, occupied / (double) capacity));
        bar.setMaxWidth(Double.MAX_VALUE);
        Region availabilityGap = new Region();
        HBox.setHgrow(availabilityGap, Priority.ALWAYS);
        VBox availability = new VBox(8,
                new HBox(Pages.label("Current availability", "rh-muted"), availabilityGap,
                        Pages.label(open ? shelter.getAvailableSpaces() + " beds left" : "Not accepting residents", "rh-value")),
                bar, Pages.label(occupied + " of " + shelter.getCapacity() + " spaces currently occupied", "pg-small"));
        availability.getStyleClass().add("pg-review");
        Label copied = Pages.label("", "pg-small");
        Button directions = new Button(open ? "Get directions" : "Directions unavailable");
        directions.getStyleClass().add("rh-btn-primary");
        directions.setDisable(!open);
        directions.setOnAction(e -> {
            Pages.copyDirections(shelter);
            copied.setText("Google Maps directions link copied. Paste it into your browser.");
        });
        VBox overview = Pages.card(heading, Pages.label(shelter.getAddress(), "rh-muted"), availability, directions, copied);

        Button fullMap = new Button("Open full map");
        fullMap.getStyleClass().add("rh-btn-secondary");
        fullMap.setOnAction(e -> {
            try {
                App.showRouteMap(shelter);
            } catch (IOException ex) {
                copied.setText("Could not open the map.");
            }
        });
        User user = Pages.user();
        Region routeGap = new Region();
        HBox.setHgrow(routeGap, Priority.ALWAYS);
        HBox routeHeader = new HBox(24,
                new VBox(2, Pages.label("Your location", "pg-small"),
                        Pages.label(user == null ? "" : user.getDepartureAddress(), "rh-value")),
                new VBox(2, Pages.label("Destination", "pg-small"), Pages.label(shelter.getName(), "rh-value")),
                routeGap, fullMap);
        routeHeader.setAlignment(Pos.CENTER_LEFT);
        routeHeader.setStyle("-fx-padding: 14 18 14 18;");

        Node mapView;
        try {
            Parent embedded = App.createShelterRouteMap(shelter);
            if (embedded instanceof Region region) {
                region.setPrefSize(Region.USE_COMPUTED_SIZE, 380);
                region.setMinHeight(380);
            }
            mapView = embedded;
        } catch (IOException ex) {
            mapView = Pages.label("The map could not load. Use Open full map instead.", "rh-muted");
        }
        VBox route = new VBox(routeHeader, mapView);
        route.getStyleClass().add("rh-card");
        route.setStyle("-fx-padding: 0;");

        GridPane services = new GridPane();
        services.setHgap(10);
        services.setVgap(10);
        services.add(service("Pets allowed", pets), 0, 0);
        services.add(service("Medical care", medical), 1, 0);
        services.add(service("Wheelchair accessible",
                shelter.getAccommodations().contains(Accommodation.WHEELCHAIR_ACCESSIBLE)), 0, 1);
        VBox servicesCard = Pages.card(Pages.label("Services and accessibility", "pg-h3"),
                Pages.label("Confirm services with the shelter before traveling.", "rh-muted"), services);

        VBox bring = new VBox(4, Pages.label("• Photo ID if available", "rh-muted"),
                Pages.label("• Essential medication", "rh-muted"));
        if (pets) bring.getChildren().add(Pages.label("• Pet carrier or leash", "rh-muted"));
        VBox requirements = Pages.card(Pages.label("What to bring", "pg-h3"), bring);
        String verified = shelter.getLastUpdated() == null ? "recently"
                : shelter.getLastUpdated().format(DateTimeFormatter.ofPattern("MMM d 'at' h:mm a"));
        VBox warning = new VBox(3, Pages.label("⚠ Availability can change quickly", "rh-value"),
                Pages.label("Last verified " + verified + ". Call before traveling when possible.", "pg-small"));
        warning.getStyleClass().add("pg-warn");

        GridPane grid = new GridPane();
        grid.setHgap(24);
        grid.setVgap(20);
        javafx.scene.layout.ColumnConstraints wide = new javafx.scene.layout.ColumnConstraints();
        wide.setPercentWidth(58);
        javafx.scene.layout.ColumnConstraints narrow = new javafx.scene.layout.ColumnConstraints();
        narrow.setPercentWidth(42);
        grid.getColumnConstraints().addAll(wide, narrow);
        grid.add(overview, 0, 0);
        grid.add(new VBox(12, requirements, warning), 1, 0);
        grid.add(route, 0, 1, 2, 1);
        grid.add(servicesCard, 0, 2, 2, 1);
        body.getChildren().add(grid);
        if (Pages.isVolunteer()) {
            ComboBox<ShelterStatus> status = new ComboBox<>();
            status.getItems().setAll(ShelterStatus.values());
            status.setValue(shelter.getStatus());
            List<CheckBox> choices = new ArrayList<>();
            VBox controls = new VBox(10, Pages.label("Volunteer shelter updates", "pg-h3"),
                    Pages.label("Shelter status", "rh-value"), status);
            for (Accommodation accommodation : Accommodation.values()) {
                CheckBox option = new CheckBox(accommodation.name().replace('_', ' '));
                option.setSelected(shelter.getAccommodations().contains(accommodation));
                choices.add(option);
                controls.getChildren().add(option);
            }
            Label result = Pages.label("", "pg-small");
            Button save = new Button("Save shelter updates");
            save.getStyleClass().add("rh-btn-primary");
            save.setOnAction(event -> {
                List<Accommodation> selected = new ArrayList<>();
                for (int i = 0; i < choices.size(); i++) {
                    if (choices.get(i).isSelected()) selected.add(Accommodation.values()[i]);
                }
                if (!Pages.app().updateShelter(shelter, status.getValue(), selected)) {
                    result.setText("Shelter updates were rejected.");
                } else if (!Pages.app().saveData()) {
                    result.setText("Updates could not be saved. Retry before closing the app.");
                } else {
                    Pages.go("shelterdetails");
                }
            });
            controls.getChildren().addAll(save, result);
            body.getChildren().add(Pages.card(controls));
        }
    }

    /**
     * One service tile.
     * @param name service name
     * @param available whether the shelter offers it
     * @return the tile
     */
    private static HBox service(String name, boolean available) {
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Label mark = Pages.label(available ? "✓" : "○", available ? "pg-ok" : "pg-small");
        HBox tile = new HBox(8, new VBox(2, Pages.label(name, "rh-value"),
                Pages.label(available ? "Available" : "Not listed", "pg-small")), gap, mark);
        tile.setAlignment(Pos.CENTER_LEFT);
        tile.getStyleClass().add("pg-service");
        if (!available) tile.getStyleClass().add("pg-service-off");
        tile.setMinWidth(140);
        return tile;
    }
}