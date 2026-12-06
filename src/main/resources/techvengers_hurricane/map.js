var map = null;
var markers = [];
var routeLine = null;
var routeCasing = null;
var routeMarkers = [];
var departureMarker = null;
var drawerInset = 0;
var uscLocation = [33.9938, -81.0299];

function pinIcon(kind, symbol) {
    return L.divIcon({
        className: "",
        html: '<div class="pin pin-' + kind + '"><span>' + symbol + '</span></div>',
        iconSize: [30, 30],
        iconAnchor: kind === "shelter" ? [15, 15] : [15, 34],
        popupAnchor: kind === "shelter" ? [0, -16] : [0, -32]
    });
}

var nightShades = [
    [255, 255, 255], [252, 253, 255], [244, 247, 251], [228, 235, 243], [187, 201, 217],
    [123, 142, 163], [77, 94, 117], [61, 77, 97], [46, 61, 79], [108, 131, 157]
];

function recolorMapTile(image) {
    // Render one small tile offscreen and return a regular PNG to WebView.
    var canvas = document.createElement("canvas");
    canvas.width = image.naturalWidth;
    canvas.height = image.naturalHeight;
    var context = canvas.getContext("2d");
    context.drawImage(image, 0, 0);
    var pixels = context.getImageData(0, 0, canvas.width, canvas.height);
    var data = pixels.data;
    var lastShade = nightShades.length - 1;
    for (var index = 0; index < data.length; index += 4) {
        var red = data[index];
        var green = data[index + 1];
        var blue = data[index + 2];
        var level = (red * 0.2126 + green * 0.7152 + blue * 0.0722) * lastShade / 255;
        var stop = Math.min(Math.floor(level), lastShade - 1);
        var mix = level - stop;
        var low = nightShades[stop];
        var high = nightShades[stop + 1];

        // Keep darker label ink near white. Restore color in brighter terrain pixels.
        var greenTint = green - red;
        var blueTint = blue - green;
        var terrain = Math.min(1, Math.max(0, greenTint * 10 / 255))
                * Math.min(1, Math.max(0, level - 4.5));
        // Lift warm, light road fills without restoring their yellow or orange.
        var warmRoad = Math.min(0.55, Math.max(0, -greenTint - 9) / 52)
                * Math.min(1, Math.max(0, level - 5.5));
        var shade = nightShades[lastShade];
        var nightRed = low[0] + (high[0] - low[0]) * mix + (-0.96 * greenTint + 0.30 * blueTint) * terrain;
        var nightGreen = low[1] + (high[1] - low[1]) * mix + (-0.15 * greenTint - 0.40 * blueTint) * terrain;
        var nightBlue = low[2] + (high[2] - low[2]) * mix + (0.60 * (blue - red)) * terrain;
        data[index] = nightRed + (shade[0] - nightRed) * warmRoad;
        data[index + 1] = nightGreen + (shade[1] - nightGreen) * warmRoad;
        data[index + 2] = nightBlue + (shade[2] - nightBlue) * warmRoad;
    }
    context.putImageData(pixels, 0, 0);
    return canvas.toDataURL("image/png");
}

function createBaseTiles() {
    var url = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
    var options = {
        maxZoom: 19,
        detectRetina: true,
        updateWhenZooming: false,
        keepBuffer: 1,
        attribution: "&copy; OpenStreetMap contributors"
    };
    var NightTiles = L.TileLayer.extend({
        createTile: function(coords, done) {
            var tile = document.createElement("img");
            tile.alt = "";
            var tileUrl = this.getTileUrl(coords);

            tile.onload = function() { done(null, tile); };
            tile.onerror = loadOriginal;

            function loadOriginal() {
                tile.onload = function() { done(null, tile); };
                tile.onerror = function(error) { done(error, tile); };
                tile.src = tileUrl;
            }

            var cached = window.javaMap ? window.javaMap.getRenderedMapTile(tileUrl) : null;
            if (cached) {
                tile.src = cached;
                return tile;
            }

            var image = new Image();
            image.crossOrigin = "anonymous";
            image.onload = function() {
                try {
                    var rendered = recolorMapTile(image);
                    tile.src = rendered;
                    if (window.javaMap) window.javaMap.rememberRenderedMapTile(tileUrl, rendered);
                } catch (error) {
                    loadOriginal();
                }
            };
            image.onerror = loadOriginal;
            image.src = tileUrl;
            return tile;
        }
    });
    return new NightTiles(url, options);
}

function createMap() {
    if (map !== null) return;
    map = L.map("map", {
        zoomControl: true,
        zoomAnimation: false,
        fadeAnimation: false
    }).setView(uscLocation, 15);
    createBaseTiles().addTo(map);
}

function fitMapBounds(bounds, padding, maxZoom) {
    var rightInset = Math.min(drawerInset, map.getSize().x * 0.64);
    map.fitBounds(bounds, {
        paddingTopLeft: [padding, padding],
        paddingBottomRight: [padding + rightInset, padding],
        maxZoom: maxZoom || map.getMaxZoom()
    });
}

window.setDrawerInset = function(inset) {
    if (drawerInset === inset || !map) return;
    drawerInset = inset;
    var bounds = routeLine ? routeLine.getBounds() : L.latLngBounds();
    if (departureMarker) bounds.extend(departureMarker.getLatLng());
    markers.forEach(function(marker) { bounds.extend(marker.getLatLng()); });
    if (bounds.isValid()) fitMapBounds(bounds, 36, 15);
};

window.showDeparture = function(position, label) {
    createMap();
    if (departureMarker) departureMarker.remove();
    departureMarker = null;
    if (!position) return;
    departureMarker = L.marker(position, {
        icon: L.divIcon({ className: "map-departure-dot", iconSize: [16, 16], iconAnchor: [8, 8] }),
        keyboard: false,
        zIndexOffset: -1000
    }).bindTooltip(label || "Starting point").addTo(map);
    if (routeLine === null) {
        var bounds = L.latLngBounds([position]);
        markers.forEach(function(marker) { bounds.extend(marker.getLatLng()); });
        if (markers.length) fitMapBounds(bounds, 36, 15);
        else map.setView(position, 14);
    }
};

window.showLocations = function(locations, selectInSidebar) {
    createMap();

    markers.forEach(function(marker) {
        marker.remove();
    });

    markers = [];

    var bounds = L.latLngBounds();
    if (departureMarker) bounds.extend(departureMarker.getLatLng());

    locations.forEach(function(location) {
        var position = [location.latitude, location.longitude];

        var popup = document.createElement("div");
        var address = document.createElement("div");
        address.className = "popup-title";
        address.textContent = location.address;
        popup.appendChild(address);

        if (!selectInSidebar) {
        var instructions = document.createElement("div");
        instructions.className = "popup-sub";
        instructions.textContent = "Choose how to get there:";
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

        }
        var marker = L.marker(position, { icon: pinIcon("shelter", "+") })
            .addTo(map);
        if (!selectInSidebar) marker.bindPopup(popup);

        marker.on("click", function() {
            if (window.javaMap) window.javaMap.inspectShelter(location.address);
        });
        markers.push(marker);
        bounds.extend(position);
    });

    if (locations.length === 1 && !departureMarker && !drawerInset) {
        map.setView([locations[0].latitude, locations[0].longitude], 14);
    } else if (bounds.isValid()) {
        fitMapBounds(bounds, 40, 15);
    }
};

window.clearRoute = function() {
    if (routeLine !== null) routeLine.remove();
    if (routeCasing !== null) routeCasing.remove();
    routeMarkers.forEach(function(marker) { marker.remove(); });
    routeMarkers = [];
    routeLine = null;
    routeCasing = null;
};

window.showRoute = function(routePoints, preservePins) {
    createMap();

    window.clearRoute();

    // A route has its own start pin, so the USC pin is removed and the
    // first and last pins become "start" and "shelter".
    if (!preservePins) {
        markers.forEach(function(marker) { marker.remove(); });
        markers = [];
    }
    if (!preservePins && routePoints.length > 0) {
        var end = routePoints[routePoints.length - 1];
        routeMarkers.push(L.marker(end, { icon: pinIcon("shelter", "+") })
            .addTo(map).bindPopup('<div class="popup-title">Destination</div>'));
    }

    routeCasing = L.polyline(routePoints, { color: "white", weight: 9, opacity: 0.9 }).addTo(map);
    routeLine = L.polyline(routePoints, { color: "#73000a", weight: 5, opacity: 0.95 }).addTo(map);

    var bounds = routeLine.getBounds();
    if (preservePins) markers.forEach(function(marker) { bounds.extend(marker.getLatLng()); });
    fitMapBounds(bounds, 50);
};