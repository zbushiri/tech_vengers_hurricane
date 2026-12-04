package techvengers_hurricane;

import java.io.IOException;
import java.util.ArrayList;

import controllers.MapController;
import location.Address;
import model.Shelter;
import model.ReliefRequest;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import model.HurricaneReliefApp;
import model.User;

/**
 * Launches the original two-screen JavaFX template application.
 * @author Team Tech-vengers
 */
public class App extends Application {
    /** Default starting point used by the Figma map demo. */
    private static final String USC_ADDRESS =
            "1400 Greene Street, Columbia, SC 29208";
    /**
     * Creates the JavaFX template application.
     */
    public App() { }


    private static Scene scene;
    private static HurricaneReliefApp reliefApp;

    /**
     * Returns the shared application facade, loading the JSON data the first time it is needed.
     * @return the facade used by every screen
     */
    public static HurricaneReliefApp getReliefApp() {
        if (reliefApp == null) {
            reliefApp = new HurricaneReliefApp();
            reliefApp.initialize();
        }
        return reliefApp;
    }

    /**
     * Loads the welcome screen and displays the application window.
     * @param stage JavaFX window to display
     * @throws IOException if the home FXML resource cannot be loaded
     */
    @Override
    @SuppressWarnings("exports")
    public void start(Stage stage) throws IOException {
        scene = new Scene(loadFXML("home"), 1200, 760);
        stage.setTitle("Gamecock Relief Network");
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
    }

    /**
     * Switches to the map screen and pins every shelter.
     * @throws IOException if map_view.fxml cannot be loaded
     */
    public static void showShelterMap() throws IOException {
        showShelterMap(null);
    }

    private static void showShelterMap(String backScene) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        controller.setBackScene(backScene);
        controller.setRouteStart(getRouteStart());
        scene.setRoot(root);

        ArrayList<Address> addresses = new ArrayList<>();
        for (Shelter shelter : getReliefApp().getShelters()) {
            Address address = Address.fromString(shelter.getAddress());
            if (address != null) addresses.add(address);
        }
        if (!addresses.isEmpty()) {
            controller.showAddressesOnMap(addresses.toArray(new Address[0]));
        }
    }
    
    /**
     * Switches to the map screen and draws the driving route to one shelter.
     * @param shelter the destination shelter
     * @throws IOException if map_view.fxml cannot be loaded
     */
    public static void showRouteMap(Shelter shelter) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        scene.setRoot(root);

        Address start = getRouteStart();
        Address end = Address.fromString(shelter.getAddress());
        controller.showRouteOnMap(start, end);
    }

    /**
     * Builds a small route map to one shelter that can sit inside another page.
     * @param shelter the destination shelter
     * @return the map with its travel options, without a Back button
     * @throws IOException if map_view.fxml cannot be loaded
     */
    public static Parent createShelterRouteMap(Shelter shelter) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        controller.hideBackButton();
        controller.showRouteOnMap(getRouteStart(), Address.fromString(shelter.getAddress()));
        return root;
    }

    /**
     * Opens a route from the volunteer's location to a resident request.
     * @param request request the volunteer is reviewing
     * @throws IOException if the map screen cannot be loaded
     */
    public static void showRequestMap(ReliefRequest request) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        controller.setBackScene("openrequests");
        scene.setRoot(root);

        controller.showRouteOnMap(getRouteStart(), Address.fromString(request.getLocation()));
    }

    private static Address getRouteStart() {
        User user = getReliefApp().getCurrentUser();
        Address start = user == null ? null : Address.fromString(user.getDepartureAddress());
        return start == null ? Address.fromString(USC_ADDRESS) : start;
    }

    /**
     * Replaces the current scene contents with another FXML screen.
     * @param fxml resource name without the .fxml extension
     * @throws IOException if the requested FXML resource cannot be loaded
     */
    public static void setRoot(String fxml) throws IOException {
        scene.setRoot(loadFXML(fxml));
    }
    /**
     * Loads an FXML resource.
     * @param fxml the name of the FXML resource to load
     * @return the loaded parent node
     * @throws IOException if the FXML resource cannot be loaded
     */
    private static Parent loadFXML(String fxml) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource(fxml + ".fxml"));
        return fxmlLoader.load();
    }

    /**
     * Launches the original JavaFX template application.
     * @param args command-line arguments; unused by this entry point
     */
    public static void main(String[] args) {
        launch();
    }

}