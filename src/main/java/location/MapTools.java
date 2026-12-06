package location;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Uses the mapping API to geocode addresses and retrieve driving distances, directions and route geometry.
 * @author Team Tech-vengers
 */
public class MapTools implements RoutingService {
    private static final String GEOCODING_URL =
        "https://api.heigit.org/pelias/v1/search";

    private static final String ROUTE_GEOJSON_URL =
        "https://api.heigit.org/openrouteservice/v2/directions/";
    private static final class Shared {
        private static final MapTools INSTANCE = new MapTools();
    }

    private final String apiKey;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final MapLookupCache<String, Coordinates> savedCoordinates =
            new MapLookupCache<>(256, Duration.ofHours(1));
    private final MapLookupCache<RouteKey, DrivingRoute> savedRoutes =
            new MapLookupCache<>(96, Duration.ofMinutes(5));

    private MapTools() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), getApiKey());
    }

    MapTools(HttpClient httpClient, String apiKey) {
        this.httpClient = httpClient;
        this.apiKey = apiKey;
    }

    private record RouteKey(String origin, String destination, String profile) { }

    /**
     * Reads the project API key while still accepting the older variable name.
     * @return the configured API key, or null when neither variable is set
     */
    private static String getApiKey() {
        for (String name : java.util.List.of("HURRICANE_API", "MAP_API_KEY")) {
            String value = System.getenv(name);
            if (value != null && !value.isBlank()) return value.strip();
        }
        // VS Code loads .env for us. A direct Maven launch does not.
        try {
            String legacyKey = null;
            Path envFile = Path.of(".env");
            if (!Files.exists(envFile)) {
                envFile = Path.of(System.getProperty("user.home"), ".gamecock-relief", ".env");
            }
            for (String line : Files.readAllLines(envFile)) {
                String[] assignment = line.strip().split("=", 2);
                if (assignment.length != 2) continue;
                String name = assignment[0].strip();
                if (!name.equals("HURRICANE_API") && !name.equals("MAP_API_KEY")) continue;
                String value = assignment[1].strip();
                if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1).strip();
                }
                if (value.isBlank()) continue;
                if (name.equals("HURRICANE_API")) return value;
                legacyKey = value;
            }
            return legacyKey;
        } catch (IOException unavailable) {
            return null;
        }
    }

    /**
     * Returns the shared mapping-service client.
     * @return the shared instance, created on first access
     */
    public static MapTools getInstance() {
        return Shared.INSTANCE;
    }

    /**
     * Converts a street address into latitude and longitude.
     * @param address Street address
     * @return Coordinates in latitude and longitude
     * @throws IOException if the mapping service or route response is unavailable
     * @throws InterruptedException if the network operation is interrupted
     */
    public Coordinates getCoordinates(Address address)
            throws IOException, InterruptedException {

        requirePostalAddress(address);
        checkForApiKey();

        return savedCoordinates.lookup(address.toString(), () -> fetchCoordinates(address));
    }

    private Coordinates fetchCoordinates(Address address) throws IOException, InterruptedException {
        String encodedAddress = URLEncoder.encode(
                address.toString(),
                StandardCharsets.UTF_8
        );

        URI uri = URI.create(
                GEOCODING_URL
                        + "?api_key=" + apiKey
                        + "&text=" + encodedAddress
                        + "&boundary.country=USA"
                        + "&size=10"
        );

        HttpRequest request = HttpRequest.newBuilder(uri)
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        if (response.statusCode() != 200) {
            throw new IOException(
                    "Could not convert: " + address
                            + " (HTTP " + response.statusCode() + ")"
                            + "\n" + response.body()
            );
        }

        JsonNode features = objectMapper
                .readTree(response.body())
                .path("features");

        return readCoordinates(findBestResult(features));
    }

    /**
     * Finds the shelter closest to the starting address.
     * @param startingAddress The address we are driving from
     * @param shelters The list of shelters we are choosing from
     * @return The address of the closest shelter
     * @throws IOException if the mapping service or route response is unavailable
     * @throws InterruptedException if the network operation is interrupted
     */
    public Address findClosestAddress(Address startingAddress, Address[] shelters)
            throws IOException, InterruptedException {

        Address closestShelter = null;
        double shortestDistance = Double.POSITIVE_INFINITY;
        for (Address shelter : shelters) {
            double distance = route(startingAddress, shelter).distanceMeters();
            if (distance < shortestDistance) {
                shortestDistance = distance;
                closestShelter = shelter;
            }
        }

        return closestShelter;
    }

    /**
     * Collects the driving directions to the shelter
     * @param startingAddress The address the route starts at
     * @param endingAddress The address the route ends at
     * @return A string array where each item represents a direction on the route
     * @throws IOException if the mapping service or route response is unavailable
     * @throws InterruptedException if the network operation is interrupted
     */
    public String[] getDrivingDirections(
            Address startingAddress,
            Address endingAddress
    ) throws IOException, InterruptedException {

        return route(startingAddress, endingAddress).instructions().toArray(new String[0]);
    }

    /**
     * Gets a cached driving distance and directions from the route service.
     * @param from departure address
     * @param to destination address
     * @return road distance and instructions
     * @throws IOException if routing fails or returns incomplete data
     */
    @Override
    public RoutePlan route(Address from, Address to) throws IOException {
        try {
            return printableRoute(getDrivingRoute(from, to));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Routing interrupted.", interrupted);
        } catch (IllegalStateException failure) {
            throw new IOException(failure.getMessage(), failure);
        }
    }

    public RoutePlan routeFromDevice(Coordinates from, Address to) throws IOException {
        try {
            return printableRoute(getDeviceRoute(from, to, "driving-car"));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Routing interrupted.", interrupted);
        } catch (IllegalStateException failure) {
            throw new IOException(failure.getMessage(), failure);
        }
    }

    private static RoutePlan printableRoute(DrivingRoute route) throws IOException {
        if (!Double.isFinite(route.getDistanceMeters()) || route.getDistanceMeters() < 0
                || route.getInstructions().isEmpty()) {
            throw new IOException("Route response is missing distance or directions.");
        }
        return new RoutePlan(route.getDistanceMeters(), route.getInstructions());
    }

    /**
     * Validates that the provided address is a valid postal address.
     * @param address The address to validate
     * @throws IOException if the address is invalid
     */
    private static void requirePostalAddress(Address address) throws IOException {
        if (address == null || !address.hasPostalFormat()) {
            throw new IOException("A valid street, city, state and ZIP are required.");
        }
    }

    /**
     * Finds the best version of a coordinate. Based on the address we might not 
     * be able to find the exact house, but maybe the city
     * @param features The information about the street address
     * @return The node representation of the closest address
     * @throws IOException if the mapping service or route response is unavailable
     */
    private JsonNode findBestResult(JsonNode features) throws IOException {
        if (!features.isArray() || features.isEmpty()) {
            throw new IOException("No location was found.");
        }

        for (JsonNode result : features) {
            String layer = result.path("properties").path("layer").asText();

            if (layer.equals("address")) {
                return result;
            }
        }

        return features.get(0);
    }

    /**
     * Covert a node into a coordinate object
     * @param result The node representing the location
     * @return The coordinates of the node in latitude and longitude
     * @throws IOException if the mapping service or route response is unavailable
     */
    private Coordinates readCoordinates(JsonNode result) throws IOException {
        JsonNode coordinates = result.path("geometry").path("coordinates");

        if (!coordinates.isArray() || coordinates.size() < 2) {
            throw new IOException("Coordinates were missing.");
        }

        double longitude = coordinates.get(0).asDouble();
        double latitude = coordinates.get(1).asDouble();

        return new Coordinates(latitude, longitude);
    }

    /**
     * Determines the route from one address to another and returns it to show on a map.
     * @param startingAddress   The address the route begins at
     * @param endingAddress The address the route ends on
     * @return The Driving route to be plotted on a map
     * @throws IOException if the mapping service or route response is unavailable
     * @throws InterruptedException if the network operation is interrupted
     * @throws IllegalStateException if the API key is not set
     */
    public DrivingRoute getDrivingRoute(Address startingAddress, Address endingAddress) 
        throws IOException, InterruptedException {

        return getRouteForMode(startingAddress, endingAddress, "driving-car");
    }

    /**
     * Builds a drawable route for driving, walking, or biking.
     * @param startingAddress address where the user starts
     * @param endingAddress selected shelter address
     * @param profile OpenRouteService travel profile
     * @return route points and endpoint locations
     * @throws IOException if the route cannot be loaded
     * @throws InterruptedException if the request is interrupted
     */
    public DrivingRoute getRouteForMode(Address startingAddress, Address endingAddress,
            String profile) throws IOException, InterruptedException {

        validateRoute(endingAddress, profile);
        requirePostalAddress(startingAddress);
        var key = new RouteKey(startingAddress.toString(), endingAddress.toString(), profile);
        return savedRoutes.lookup(key, () -> fetchRoute(
                new MapLocation(startingAddress, getCoordinates(startingAddress)), endingAddress, profile));
    }

    public DrivingRoute getDeviceRoute(Coordinates start, Address end, String profile)
            throws IOException, InterruptedException {
        validateRoute(end, profile);
        var key = new RouteKey("device:" + start, end.toString(), profile);
        return savedRoutes.lookup(key, () -> fetchRoute(new MapLocation(null, start), end, profile));
    }

    private void validateRoute(Address destination, String profile) throws IOException {
        requirePostalAddress(destination);
        if (!"driving-car".equals(profile) && !"foot-walking".equals(profile) && !"cycling-regular".equals(profile)) {
            throw new IllegalArgumentException("Unknown travel mode.");
        }
        checkForApiKey();
    }

    private DrivingRoute fetchRoute(MapLocation startingLocation, Address endingAddress, String profile)
            throws IOException, InterruptedException {
        Coordinates startCoordinates = startingLocation.getCoordinates();
        Coordinates endCoordinates = getCoordinates(endingAddress);

        JsonNode feature = getRouteFeature(startCoordinates, endCoordinates, profile);
        ArrayList<Coordinates> routePoints = new ArrayList<>();
        for (JsonNode point : feature.path("geometry").path("coordinates")) {
            routePoints.add(new Coordinates(point.get(1).asDouble(), point.get(0).asDouble()));
        }
        if (routePoints.isEmpty()) throw new IOException("Route response contains no map coordinates.");

        ArrayList<String> instructions = new ArrayList<>();
        for (JsonNode segment : feature.path("properties").path("segments")) {
            for (JsonNode step : segment.path("steps")) {
                String instruction = step.path("instruction").asText("");
                if (!instruction.isBlank()) instructions.add(instruction);
            }
        }

        MapLocation endingLocation = new MapLocation(
                endingAddress,
                endCoordinates
        );

        JsonNode summary = feature.path("properties").path("summary");
        return new DrivingRoute(startingLocation, endingLocation, routePoints, instructions,
                summary.path("duration").asDouble(Double.NaN), summary.path("distance").asDouble(Double.NaN));
    }

    /**
     * Determines all the points to show on the route to be plotted on a map
     * @param start The address to begin on as a coordinate
     * @param end The address to end at as a coordinate
     * @return A list of all points to be put on the route
     * @throws IOException if the mapping service or route response is unavailable
     * @throws InterruptedException if the network operation is interrupted
     * @throws IllegalStateException if the API key is not set
     */
    private JsonNode getRouteFeature(Coordinates start, Coordinates end,
            String profile
    ) throws IOException, InterruptedException {

        String requestBody =
                "{ \"coordinates\": [[" +
                        start.getLongitude() + "," + start.getLatitude() +
                        "],[" +
                        end.getLongitude() + "," + end.getLatitude() +
                        "]]}";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ROUTE_GEOJSON_URL + profile + "/geojson"))
                .header("Authorization", apiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        if (response.statusCode() != 200) {
            throw new IOException("Could not get the driving route.");
        }

        return objectMapper.readTree(response.body()).path("features").path(0);
    }

    /**
     * Determine if we have a valid API key in our environment variable.
     * @throws IllegalStateException if the API key is not set
     */
    private void checkForApiKey() {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "HURRICANE_API environment variable has not been set."
            );
        }
    }
}
