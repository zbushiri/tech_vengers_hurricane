package controllers;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.stream.IntStream;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.util.StringConverter;
import model.Person;

final class BirthDatePickerSkin extends DatePickerSkin {
    private static final double DAY_SIZE = 34;
    private static final double MIN_POPUP_WIDTH = 290;
    private static final double POPUP_HEIGHT = 350;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass TODAY = PseudoClass.getPseudoClass("today");

    private final Popup calendar = new Popup();
    private final ComboBox<Month> month = new ComboBox<>();
    private final ComboBox<Integer> year = new ComboBox<>();
    private final GridPane days = new GridPane();
    private final Button previous = navigationButton("‹", "Previous month");
    private final Button next = navigationButton("›", "Next month");
    private final Locale locale = Locale.getDefault(Locale.Category.FORMAT);
    private final DayOfWeek firstWeekday = WeekFields.of(locale).getFirstDayOfWeek();
    private final DateTimeFormatter fullDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale);
    private YearMonth earliest;
    private YearMonth latest;
    private YearMonth displayed;
    private LocalDate selected;
    private boolean syncing;

    BirthDatePickerSkin(BirthDatePicker picker) {
        super(picker);

        Label title = new Label("Choose a date");
        title.getStyleClass().add("birth-calendar-title");
        month.setAccessibleText("Month");
        month.getItems().setAll(Month.values());
        month.setConverter(new StringConverter<>() {
            @Override
            public String toString(Month value) {
                return value == null ? "" : value.getDisplayName(TextStyle.FULL_STANDALONE, locale);
            }

            @Override
            public Month fromString(String value) {
                return null;
            }
        });
        month.setMinWidth(Region.USE_PREF_SIZE);
        year.setAccessibleText("Year");
        year.setMinWidth(Region.USE_PREF_SIZE);
        month.setOnAction(event -> jumpToSelection());
        year.setOnAction(event -> jumpToSelection());
        previous.setOnAction(event -> display(displayed.minusMonths(1), null));
        next.setOnAction(event -> display(displayed.plusMonths(1), null));

        HBox navigation = new HBox(5, previous, month, year, next);
        navigation.setAlignment(Pos.CENTER);
        days.setAlignment(Pos.TOP_CENTER);
        days.setHgap(3);
        days.setVgap(2);
        days.setPrefHeight(246);
        VBox content = new VBox(9, title, navigation, days);
        content.setMinWidth(MIN_POPUP_WIDTH);
        content.getStyleClass().add("birth-calendar");
        content.getStylesheets().add(picker.getClass().getResource("/techvengers_hurricane/theme.css").toExternalForm());
        calendar.getContent().add(content);
        calendar.setAutoHide(true);
        calendar.setConsumeAutoHidingEvents(false);
        calendar.setHideOnEscape(true);
        calendar.setOnHidden(event -> picker.hide());

        if (picker.isShowing()) show();
    }

    @Override
    public void show() {
        // The superclass can call show before this skin has initialized.
        if (calendar == null || calendar.isShowing()) return;
        BirthDatePicker picker = (BirthDatePicker) getSkinnable();
        Bounds anchor = picker.localToScreen(picker.getBoundsInLocal());
        if (anchor == null) {
            picker.hide();
            return;
        }

        LocalDate today = LocalDate.now();
        earliest = YearMonth.from(today.minusYears(121).plusDays(1));
        latest = YearMonth.from(today);
        selected = picker.enteredDate();
        syncing = true;
        year.getItems().setAll(IntStream.iterate(latest.getYear(), value -> value >= earliest.getYear(), value -> value - 1)
                .boxed().toList());
        syncing = false;
        LocalDate focusDate = selected == null ? today : selected;
        Button focusedDay = display(YearMonth.from(focusDate), focusDate);

        var screen = Screen.getScreensForRectangle(anchor.getMinX(), anchor.getMinY(), 1, 1)
                .stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();
        boolean above = screen.getMaxY() - anchor.getMaxY() < POPUP_HEIGHT
                && anchor.getMinY() - screen.getMinY() >= POPUP_HEIGHT;
        calendar.setAnchorLocation(above ? PopupWindow.AnchorLocation.CONTENT_BOTTOM_LEFT
                                         : PopupWindow.AnchorLocation.CONTENT_TOP_LEFT);
        calendar.show(picker, anchor.getMinX(), above ? anchor.getMinY() - 5 : anchor.getMaxY() + 5);
        focusedDay.requestFocus();
    }

    @Override
    public void hide() {
        calendar.hide();
    }

    @Override
    public void dispose() {
        hide();
        super.dispose();
    }

    private void jumpToSelection() {
        if (!syncing && month.getValue() != null && year.getValue() != null) {
            display(YearMonth.of(year.getValue(), month.getValue()), null);
        }
    }

    private Button display(YearMonth target, LocalDate focusDate) {
        displayed = target.isBefore(earliest) ? earliest : target.isAfter(latest) ? latest : target;
        syncing = true;
        month.setValue(displayed.getMonth());
        year.setValue(displayed.getYear());
        syncing = false;
        previous.setDisable(displayed.equals(earliest));
        next.setDisable(displayed.equals(latest));

        days.getChildren().clear();
        for (int column = 0; column < 7; column++) {
            Label weekday = new Label(firstWeekday.plus(column).getDisplayName(TextStyle.SHORT, locale));
            weekday.setAlignment(Pos.CENTER);
            weekday.setPrefSize(DAY_SIZE, 22);
            weekday.getStyleClass().add("birth-calendar-weekday");
            days.add(weekday, column, 0);
        }

        Button focusedDay = null;
        int offset = Math.floorMod(displayed.atDay(1).getDayOfWeek().getValue() - firstWeekday.getValue(), 7);
        for (int day = 1; day <= displayed.lengthOfMonth(); day++) {
            LocalDate date = displayed.atDay(day);
            Button button = dayButton(date);
            int slot = offset + day - 1;
            days.add(button, slot % 7, 1 + slot / 7);
            if (date.equals(focusDate)) focusedDay = button;
        }
        return focusedDay;
    }

    private Button dayButton(LocalDate date) {
        Button button = new Button(Integer.toString(date.getDayOfMonth()));
        button.setAccessibleText(fullDate.format(date));
        button.setPrefSize(DAY_SIZE, DAY_SIZE);
        button.getStyleClass().add("birth-calendar-day");
        button.setDisable(!Person.isValidBirthDate(date));
        button.pseudoClassStateChanged(SELECTED, date.equals(selected));
        button.pseudoClassStateChanged(TODAY, date.equals(LocalDate.now()));
        button.setOnAction(event -> {
            getSkinnable().setValue(date);
            getSkinnable().hide();
        });
        button.setOnKeyPressed(event -> {
            int offset = switch (event.getCode()) {
                case LEFT -> -1;
                case RIGHT -> 1;
                case UP -> -7;
                case DOWN -> 7;
                default -> 0;
            };
            if (offset == 0) return;
            LocalDate target = date.plusDays(offset);
            if (Person.isValidBirthDate(target)) display(YearMonth.from(target), target).requestFocus();
            event.consume();
        });
        return button;
    }

    private static Button navigationButton(String text, String accessibleText) {
        Button button = new Button(text);
        button.setAccessibleText(accessibleText);
        button.setPrefSize(30, 30);
        button.getStyleClass().add("birth-calendar-nav");
        return button;
    }
}
