/** Declares JavaFX, JSON and HTTP dependencies for the relief application. */

@SuppressWarnings("module")
module techvengers_hurricane {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.web;
    requires java.net.http;
    requires jdk.httpserver;
    requires jdk.jsobject;
    requires com.fasterxml.jackson.databind;
    requires org.apache.pdfbox;
    requires java.desktop;
    
    opens techvengers_hurricane to javafx.fxml;
    exports techvengers_hurricane;

    opens controllers to javafx.fxml;
    exports controllers;

    opens model to javafx.fxml;
    exports model;
    exports location;
}
