package model;

import java.util.ArrayList;
import java.util.List;

/** Household details shown consistently in the on-screen, PDF, and text trip sheets. */
public record TripSheetDetails(TripContact contact, String householdSummary, List<String> people,
        List<String> pets, String legacyPetNotes) {

    public static TripSheetDetails from(ReliefRequest request) {
        int peopleExpected = Math.max(request.getNumberOfPeopleNeeded(), request.getFamilyMembers().size());
        int petsExpected = Math.max(request.getNumberOfAnimals(), request.getPets().size());
        List<String> people = new ArrayList<>();
        for (Person person : request.getFamilyMembers()) {
            String details = person.getFirstName() + " " + person.getLastName() + ", age " + person.getAge();
            if (!person.getSpecialNeeds().isEmpty()) details += " · " + String.join(", ", person.getSpecialNeeds());
            people.add(details);
        }
        int missingPeople = peopleExpected - people.size();
        if (missingPeople > 0) {
            people.add(missingPeople == 1 ? "1 person without a saved name" : missingPeople + " people without saved names");
        }
        List<String> pets = new ArrayList<>();
        for (Pet pet : request.getPets()) pets.add(pet.name() + " (" + pet.species() + ")");
        int missingPets = petsExpected - pets.size();
        if (missingPets > 0) {
            pets.add(missingPets == 1 ? "1 pet without saved details" : missingPets + " pets without saved details");
        }
        String summary = "People expected: " + peopleExpected + " · Pets expected: " + petsExpected;
        String notes = missingPets > 0 && request.getAnimalNotes() != null ? request.getAnimalNotes().strip() : "";
        return new TripSheetDetails(request.getTripContact(), summary, List.copyOf(people), List.copyOf(pets), notes);
    }
}
