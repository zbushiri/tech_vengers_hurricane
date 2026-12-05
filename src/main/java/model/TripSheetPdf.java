package model;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import location.RoutePlan;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/** Formats a print-ready volunteer trip sheet. */
final class TripSheetPdf implements AutoCloseable {
    private static final float MARGIN = 44;
    private static final float WIDTH = PDRectangle.LETTER.getWidth() - 2 * MARGIN;
    private static final Color GARNET = Color.decode("#73000A");
    private static final Color TEXT = Color.decode("#1F1F1F");
    private static final Color MUTED = Color.decode("#5F5C5A");
    private static final Color BLUSH = Color.decode("#F4E6E8");

    private final PDDocument document;
    private final PDType0Font regular;
    private final PDType0Font bold;
    private PDPageContentStream page;
    private float y;
    private int pageNumber;

    private TripSheetPdf(PDDocument document) throws IOException {
        this.document = document;
        regular = font("DMSans-Regular.ttf");
        bold = font("DMSans-Bold.ttf");
    }

    static Path save(ReliefRequest request, Shelter shelter, String departureAddress,
            RoutePlan firstLeg, RoutePlan secondLeg,
            Path directory) throws IOException {
        Files.createDirectories(directory);
        try (PDDocument document = new PDDocument()) {
            document.getDocumentInformation().setTitle("Gamecock Relief Network - Trip Sheet");
            try (TripSheetPdf pdf = new TripSheetPdf(document)) {
                pdf.startPage();
                pdf.write(request, shelter, departureAddress, firstLeg, secondLeg);
            }
            Path file = Files.createTempFile(directory, "trip-sheet-" + request.getRequestId() + "-", ".pdf");
            try {
                document.save(file.toFile());
                return file;
            } catch (IOException | RuntimeException error) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException cleanup) {
                    error.addSuppressed(cleanup);
                }
                throw error;
            }
        }
    }

    private void write(ReliefRequest request, Shelter shelter, String departureAddress,
            RoutePlan firstLeg, RoutePlan secondLeg)
            throws IOException {
        boolean transport = shelter != null;
        section(transport ? "Trip stops" : "Service visit");
        value("Start", departureAddress);
        value(transport ? "Pickup address" : "Service address", request.getLocation());
        if (transport) value("Destination shelter", shelter.getName() + "\n" + shelter.getAddress());

        if (request.getMedicalNeeds() != null && !request.getMedicalNeeds().isBlank()) {
            section("Medical needs");
            paragraph(request.getMedicalNeeds(), bold, 12, GARNET);
        }

        TripSheetDetails details = TripSheetDetails.from(request);
        section("Contact");
        value("Resident contact", details.contact().name());
        value("Callback phone", details.contact().phone());
        value("Email", details.contact().email());

        section("Household");
        paragraph(details.householdSummary(), bold, 12, TEXT);
        for (String person : details.people()) paragraph(person, regular, 11, TEXT);
        for (String pet : details.pets()) paragraph(pet, regular, 11, TEXT);
        if (!details.legacyPetNotes().isBlank()) value("Pet notes", details.legacyPetNotes());

        User volunteer = request.getAssignedVolunteer();
        value("Volunteer", (volunteer.getFirstName() + " " + volunteer.getLastName()).strip());
        String notes = request.getAssignmentNotes();
        if (!notes.isBlank()) {
            section("Assignment notes");
            paragraph(notes, regular, 11, TEXT);
        }
        route(transport ? "Volunteer to pickup" : "Volunteer to service address", firstLeg);
        if (transport) route("Pickup to shelter", secondLeg);
    }

    private void route(String title, RoutePlan route) throws IOException {
        ensureRoom(83);
        section(title);
        if (route == null || route.instructions().isEmpty()) {
            paragraph("Directions unavailable. Use the trip addresses to plan this leg.", regular, 11, MUTED);
            return;
        }
        paragraph(String.format(java.util.Locale.US, "%.1f mi", route.distanceMeters() / ShelterList.METERS_PER_MILE),
                bold, 11, GARNET);
        int step = 1;
        for (String instruction : route.instructions()) {
            String entry = step++ + ".  " + instruction;
            int lines = wrap(entry, regular, 11).size();
            if (y - Math.min(lines * 16, 160) < 55) {
                startPage();
                section(title + " (continued)");
            }
            paragraph(entry, regular, 11, TEXT);
            y -= 3;
        }
    }

    private void startPage() throws IOException {
        close();
        PDPage next = new PDPage(PDRectangle.LETTER);
        document.addPage(next);
        page = new PDPageContentStream(document, next);
        pageNumber++;
        if (pageNumber == 1) {
            fill(0, 678, next.getMediaBox().getWidth(), 114, GARNET);
            text("GAMECOCK RELIEF NETWORK", bold, 10, Color.WHITE, MARGIN, 750);
            text("Volunteer trip sheet", bold, 28, Color.WHITE, MARGIN, 709);
        } else {
            fill(0, 736, next.getMediaBox().getWidth(), 56, GARNET);
            text("Gamecock Relief Network  /  Volunteer trip sheet", bold, 14, Color.WHITE, MARGIN, 758);
        }
        fill(MARGIN, 41, WIDTH, 1, BLUSH);
        text("Gamecock Relief Network  /  Page " + pageNumber, regular, 9, MUTED, MARGIN, 27);
        y = pageNumber == 1 ? 658 : 720;
    }

    private void section(String title) throws IOException {
        ensureRoom(64);
        y -= 10;
        fill(MARGIN, y - 25, WIDTH, 25, BLUSH);
        text(title, bold, 14, GARNET, MARGIN + 9, y - 17);
        y -= 39;
    }

    private void value(String label, String value) throws IOException {
        ensureRoom(46);
        paragraph(label, bold, 10, GARNET);
        paragraph(orUnavailable(value), bold, 13, TEXT);
        y -= 5;
    }

    private void paragraph(String value, PDType0Font font, float size, Color color) throws IOException {
        for (String line : wrap(value, font, size)) {
            ensureRoom(size + 5);
            text(line, font, size, color, MARGIN, y);
            y -= size + 5;
        }
    }

    private List<String> wrap(String value, PDType0Font font, float size) throws IOException {
        List<String> lines = new ArrayList<>();
        for (String paragraph : value.split("\\R", -1)) {
            StringBuilder clean = new StringBuilder();
            for (int offset = 0; offset < paragraph.length();) {
                int cp = paragraph.codePointAt(offset);
                offset += Character.charCount(cp);
                if (Character.isWhitespace(cp) || Character.isISOControl(cp)) {
                    clean.append(' ');
                    continue;
                }
                String glyph = new String(Character.toChars(cp));
                try {
                    font.getStringWidth(glyph);
                    clean.append(glyph);
                } catch (IllegalArgumentException unavailable) {
                    clean.append('?');
                }
            }
            String line = "";
            for (String word : clean.toString().strip().split(" +")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (font.getStringWidth(candidate) * size / 1000 <= WIDTH) {
                    line = candidate;
                    continue;
                }
                if (!line.isEmpty()) lines.add(line);
                line = "";
                for (int offset = 0; offset < word.length();) {
                    int cp = word.codePointAt(offset);
                    offset += Character.charCount(cp);
                    String next = line + new String(Character.toChars(cp));
                    if (!line.isEmpty() && font.getStringWidth(next) * size / 1000 > WIDTH) {
                        lines.add(line);
                        line = new String(Character.toChars(cp));
                    } else {
                        line = next;
                    }
                }
            }
            lines.add(line);
        }
        return lines;
    }

    private void ensureRoom(float height) throws IOException {
        if (y - height < 55) startPage();
    }

    private void fill(float x, float bottom, float width, float height, Color color) throws IOException {
        page.setNonStrokingColor(color);
        page.addRect(x, bottom, width, height);
        page.fill();
    }

    private void text(String value, PDType0Font font, float size, Color color, float x, float baseline)
            throws IOException {
        page.setNonStrokingColor(color);
        page.beginText();
        page.setFont(font, size);
        page.newLineAtOffset(x, baseline);
        page.showText(value);
        page.endText();
    }

    private PDType0Font font(String filename) throws IOException {
        try (InputStream stream = TripSheetPdf.class.getResourceAsStream("/techvengers_hurricane/fonts/" + filename)) {
            if (stream == null) throw new IOException("Missing trip sheet font " + filename);
            return PDType0Font.load(document, stream);
        }
    }

    private static String orUnavailable(String value) {
        return value == null || value.isBlank() ? "Unavailable" : value;
    }

    @Override public void close() throws IOException {
        if (page != null) {
            page.close();
            page = null;
        }
    }
}
