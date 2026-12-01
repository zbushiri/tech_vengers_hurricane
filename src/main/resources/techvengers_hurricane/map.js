var map = null;
var markers = [];
var routeLine = null;
var uscLocation = [33.9938, -81.0299];

function createMap() {
    if (map !== null) {
        return;
    }

    map = L.map("map").setView(uscLocation, 15);

    L.tileLayer(
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        {
            maxZoom: 19,
            attribution: "&copy; OpenStreetMap contributors"
        }
    ).addTo(map);

    var uscMarker = L.marker(uscLocation)
        .addTo(map)
        .bindPopup("University of South Carolina")
        .openPopup();

    markers.push(uscMarker);
}

window.showLocations = function(locations) {
    createMap();

    markers.forEach(function(marker) {
        marker.remove();
    });

    markers = [
        L.marker(uscLocation)
            .addTo(map)
            .bindPopup("University of South Carolina")
    ];

    var bounds = L.latLngBounds();

    bounds.extend(uscLocation);

    locations.forEach(function(location) {
        var position = [location.latitude, location.longitude];

        var popup = document.createElement("div");
        var address = document.createElement("strong");
        address.textContent = location.address;
        popup.appendChild(address);

        var instructions = document.createElement("div");
        instructions.textContent = "Choose a route:";
        popup.appendChild(instructions);

        ["Drive", "Walk", "Bike"].forEach(function(mode) {
            var button = document.createElement("button");
            button.textContent = mode;
            button.className = "route-option";
            button.onclick = function() {
                if (window.javaMap) {
                    window.javaMap.routeToAddress(location.address, mode);
                }
            };
            popup.appendChild(button);
        });

        var marker = L.marker(position)
            .addTo(map)
            .bindPopup(popup);

        markers.push(marker);
        bounds.extend(position);
    });

    if (locations.length === 1) {
        map.setView(
            [locations[0].latitude, locations[0].longitude],
            14
        );
    } else {
        map.fitBounds(bounds, { padding: [40, 40] });
    }
};

window.showRoute = function(routePoints) {
    if (routeLine !== null) {
        routeLine.remove();
    }

    routeLine = L.polyline(
        routePoints,
        {
            color: "blue",
            weight: 5
        }
    ).addTo(map);

    map.fitBounds(
        routeLine.getBounds(),
        { padding: [40, 40] }
    );
};
