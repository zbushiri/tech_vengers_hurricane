package controllers;

import java.time.LocalDate;

import javafx.scene.control.DatePicker;
import javafx.scene.control.Skin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.StringConverter;
import model.Person;

/** A calendar that also accepts a typed date so any birth year is easy to enter. */
public class BirthDatePicker extends DatePicker {
    public BirthDatePicker() {
        setPromptText("YYYY-MM-DD");
        setMaxWidth(Double.MAX_VALUE);
        getStyleClass().add("birth-date-picker");
        setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : date.toString();
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) return null;
                LocalDate date = Person.parseBirthDate(text);
                // Keep invalid input visible for the form's validation.
                return date == null ? getValue() : date;
            }
        });
        sceneProperty().addListener((observable, previous, scene) -> {
            if (scene == null) hide();
        });
        addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (event.getCode() == KeyCode.ENTER && !isShowing()
                    && !getEditor().getText().isBlank() && enteredDate() == null) {
                event.consume();
            }
        });
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new BirthDatePickerSkin(this);
    }

    LocalDate enteredDate() {
        return Person.parseBirthDate(getEditor().getText());
    }
}
