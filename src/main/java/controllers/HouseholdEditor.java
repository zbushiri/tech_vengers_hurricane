package controllers;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;
import model.Person;

/** Rows for editing saved family members or the people on a relief request. */
final class HouseholdEditor extends VBox {
    private final VBox rows = new VBox(10);
    private final boolean profile;

    HouseholdEditor(boolean profile) {
        super(10);
        this.profile = profile;
        Button add = new Button("Add a person");
        add.getStyleClass().addAll("rh-btn-secondary", "form-add-action", "form-add-person");
        add.setOnAction(e -> {
            PersonRow row = addPerson(null);
            row.expand();
            row.firstName.requestFocus();
            Platform.runLater(() -> {
                if (row.getScene() != null) FormFeedback.reveal(row.firstName, row.firstName);
            });
        });
        getChildren().addAll(rows, add);
    }

    void addPeople(List<Person> people) {
        for (Person person : people) {
            addPerson(person, profile || !rows.getChildren().isEmpty());
        }
    }

    void addAccountHolder(String firstName, String lastName, LocalDate birthDate) {
        PersonRow row = addPerson(null, false);
        row.firstName.setText(firstName);
        row.lastName.setText(lastName);
        row.birthDate.setValue(birthDate);
    }

    void offerSavedPeople(List<Person> people) {
        if (people.isEmpty()) return;
        var include = new javafx.scene.control.CheckBox("Add family members from my profile (" + people.size() + ")");
        include.getStyleClass().add("form-family-import");
        include.setWrapText(true);
        include.setMaxWidth(Double.MAX_VALUE);
        var imported = new ArrayList<PersonRow>();
        include.selectedProperty().addListener((observable, before, selected) -> {
            if (selected) {
                people.forEach(person -> imported.add(addPerson(person)));
            } else {
                rows.getChildren().removeAll(imported);
                imported.clear();
            }
        });
        getChildren().add(0, include);
    }

    private PersonRow addPerson(Person person) {
        return addPerson(person, true);
    }

    private PersonRow addPerson(Person person, boolean removable) {
        PersonRow row = new PersonRow(person, removable);
        rows.getChildren().add(row);
        return row;
    }

    List<Person> readPeople() {
        var people = new ArrayList<Person>();
        for (var child : rows.getChildren()) people.add(((PersonRow) child).read());
        return List.copyOf(people);
    }

    private final class PersonRow extends FormEntryCard {
        private final TextField firstName = new TextField();
        private final TextField lastName = new TextField();
        private final BirthDatePicker birthDate = new BirthDatePicker();
        private final TextArea notes = new TextArea();
        private final Person original;

        private PersonRow(Person person, boolean removable) {
            original = person;
            getStyleClass().add("form-person-card");
            if (!profile) {
                firstName.setPrefColumnCount(10);
                lastName.setPrefColumnCount(10);
            }
            notes.setPrefRowCount(2);
            notes.setWrapText(true);
            String emptyTitle = profile ? "Family member" : removable ? "Additional person" : "You";
            var title = removable ? Bindings.createStringBinding(() -> {
                String name = (firstName.getText().strip() + " " + lastName.getText().strip()).strip();
                return name.isEmpty() ? emptyTitle : name;
            }, firstName.textProperty(), lastName.textProperty()) : new ReadOnlyStringWrapper(emptyTitle);
            var initials = Bindings.createStringBinding(() -> {
                String letters = ProfileCardController.initial(firstName.getText().strip())
                        + ProfileCardController.initial(lastName.getText().strip());
                return letters.isEmpty() ? "+" : letters;
            }, firstName.textProperty(), lastName.textProperty());

            Button remove = null;
            if (removable) {
                remove = new Button("Remove");
                remove.setAccessibleText("Remove person");
                remove.getStyleClass().addAll("rh-btn-secondary", "form-remove-action");
                remove.setOnAction(e -> rows.getChildren().remove(this));
            }
            addHeader(title, initials, remove);

            VBox notesField = field("Notes", notes);
            notesField.setVisible(person != null && !person.getSpecialNeeds().isEmpty());
            notesField.managedProperty().bind(notesField.visibleProperty());
            Button toggleNotes = new Button();
            toggleNotes.setMinWidth(Button.USE_PREF_SIZE);
            toggleNotes.textProperty().bind(Bindings.when(notesField.visibleProperty()).then("Hide notes")
                    .otherwise(Bindings.when(notes.textProperty().isEmpty()).then("Add notes").otherwise("Show notes")));
            toggleNotes.getStyleClass().add("form-person-notes");
            toggleNotes.setOnAction(e -> {
                notesField.setVisible(!notesField.isVisible());
                if (notesField.isVisible()) notes.requestFocus();
            });

            VBox date = labeled("Date of birth *", birthDate);
            date.setMinWidth(0);
            HBox.setHgrow(date, Priority.ALWAYS);
            var dateAndNotes = new HBox(8, date, toggleNotes);
            dateAndNotes.setAlignment(Pos.BOTTOM_LEFT);
            fields.getChildren().setAll(Pages.twoColumns(field("First name *", firstName),
                    field("Last name *", lastName), 10), dateAndNotes, notesField);
            if (person == null) return;
            firstName.setText(person.getFirstName());
            lastName.setText(person.getLastName());
            if (person.getBirthDate() != null) birthDate.setValue(person.getBirthDate());
            else birthDate.setPromptText("YYYY-MM-DD · saved age " + person.getAge());
            notes.setText(String.join("\n", person.getSpecialNeeds()));
        }

        private InvalidField invalid(Control field, String message) {
            expand();
            return new InvalidField(field, message);
        }

        private Person read() {
            String first = firstName.getText().strip();
            String last = lastName.getText().strip();
            if (first.isEmpty()) throw invalid(firstName, "Enter a first name for each person.");
            if (last.isEmpty()) throw invalid(lastName, "Enter a last name for each person.");
            var needs = new ArrayList<>(notes.getText().lines().map(String::strip)
                    .filter(line -> !line.isEmpty()).toList());

            LocalDate date = birthDate.enteredDate();
            if (date == null) {
                if (profile && original != null && original.getBirthDate() == null
                        && birthDate.getEditor().getText().isBlank()
                        && first.equals(original.getFirstName()) && last.equals(original.getLastName())
                        && needs.equals(original.getSpecialNeeds())) return original;
                throw invalid(birthDate, "Enter a valid date of birth (YYYY-MM-DD) for each person.");
            }
            Person person = new Person(first, last, 0, needs);
            person.setBirthDate(date);
            return person;
        }
    }

    private static VBox field(String name, TextInputControl input) {
        input.getStyleClass().add("pg-input");
        return labeled(name, input);
    }

    private static VBox labeled(String name, Control input) {
        Label label = Pages.label(name, "pg-field-label");
        label.setLabelFor(input);
        return new VBox(4, label, input);
    }

    static final class InvalidField extends IllegalArgumentException {
        private final Control field;

        InvalidField(Control field, String message) {
            super(message);
            this.field = field;
        }

        Control field() { return field; }
    }
}
