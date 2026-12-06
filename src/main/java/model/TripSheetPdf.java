package model;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
    private static final float BOTTOM = 58;
    private static final float BODY_LINE = 15;
    private static final Color RULE = Color.decode("#DEDBD8");
    private static final Color PAPER = Color.decode("#FAF7F7");
    private static final Color BLUSH = Color.decode("#F4E6E8");

    private final PDDocument document;
    private final PDType0Font regular;
    private final PDType0Font bold;
    private PDPageContentStream page;
    private float y;
    private String requestType;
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
        requestType = transport ? "Shelter transport" : "Service assignment";
        startPage();
        section(transport ? "Trip stops" : "Service visit");
        stop("01", "Start", departureAddress);
        stop("02", transport ? "Pickup address" : "Service address", request.getLocation());
        if (transport) stop("03", "Destination shelter", shelter.getName() + "\n" + shelter.getAddress());

        if (request.getMedicalNeeds() != null && !request.getMedicalNeeds().isBlank()) {
            medicalNeeds(request.getMedicalNeeds());
        }

        TripSheetDetails details = TripSheetDetails.from(request);
        section("Contacts");
        User volunteer = request.getAssignedVolunteer();
        pair("Resident contact", details.contact().name(), "Volunteer",
                (volunteer.getFirstName() + " " + volunteer.getLastName()).strip());
        pair("Callback phone", details.contact().phone(), "Email", details.contact().email());

        householdAndNotes(details, request.getAssignmentNotes());

        route(transport ? "Volunteer to pickup" : "Volunteer to service address", firstLeg);
        if (transport) route("Pickup to shelter", secondLeg);
    }

    private record DetailLine(String text, PDType0Font font) { }

    private void householdAndNotes(TripSheetDetails details, String notes) throws IOException {
        float gap = 24;
        float columnWidth = (WIDTH - gap) / 2;
        float notesX = MARGIN + columnWidth + gap;
        List<DetailLine> household = new ArrayList<>();
        household.add(new DetailLine(details.peopleLabel(), bold));
        for (String person : details.people()) {
            for (String line : wrap(person, regular, 11, columnWidth)) household.add(new DetailLine(line, regular));
        }
        household.add(new DetailLine(details.petsLabel(), bold));
        for (String pet : details.pets()) {
            for (String line : wrap(pet, regular, 11, columnWidth)) household.add(new DetailLine(line, regular));
        }
        if (!details.legacyPetNotes().isBlank()) {
            household.add(new DetailLine("Pet notes", bold));
            for (String line : wrap(details.legacyPetNotes(), regular, 11, columnWidth)) {
                household.add(new DetailLine(line, regular));
            }
        }
        List<String> notesLines = wrap(notes.isBlank() ? "No assignment notes." : notes, regular, 11, columnWidth);
        section("Household");
        text("Assignment notes", bold, 14, TEXT, notesX, y + 10);
        for (int row = 0; row < Math.max(household.size(), notesLines.size()); row++) {
            if (y - BODY_LINE < BOTTOM) {
                startPage();
                if (row < household.size()) {
                    section("Household (continued)");
                } else {
                    y -= 30;
                }
                if (row < notesLines.size()) text("Assignment notes (continued)", bold, 14, TEXT, notesX, y + 10);
            }
            if (row < household.size()) {
                DetailLine line = household.get(row);
                text(line.text(), line.font(), 11, TEXT, MARGIN, y - 11);
            }
            if (row < notesLines.size()) {
                text(notesLines.get(row), regular, 11, notes.isBlank() ? MUTED : TEXT, notesX, y - 11);
            }
            y -= BODY_LINE;
        }
    }

    private void route(String title, RoutePlan route) throws IOException {
        ensureRoom(72);
        section(title);
        if (route == null) {
            paragraph("Directions unavailable. Use the addresses above to plan this leg.", regular, 11, MUTED);
            return;
        }

        paragraph(String.format(Locale.US, "%.1f mi", route.distanceMeters() / ShelterList.METERS_PER_MILE),
                bold, 11, GARNET);
        int number = 1;
        for (String instruction : route.instructions()) {
            List<String> lines = wrap(instruction, regular, 11, WIDTH - 38);
            float height = lines.size() * BODY_LINE + 4;
            // Keep normal instructions intact and only split unusually long ones.
            if (y - Math.min(height, 92) < BOTTOM) {
                startPage();
                section(title + " (continued)");
            }
            String step = Integer.toString(number++);
            fill(MARGIN, y - 15, 25, 16, PAPER);
            float numberWidth = bold.getStringWidth(step) * 10 / 1000;
            text(step, bold, 10, GARNET, MARGIN + (25 - numberWidth) / 2, y - 11);
            for (String line : lines) {
                if (y - BODY_LINE - 4 < BOTTOM) {
                    startPage();
                    section(title + " (continued)");
                }
                text(line, regular, 11, TEXT, MARGIN + 36, y - 10);
                y -= BODY_LINE;
            }
            y -= 4;
            fill(MARGIN, y + 1, WIDTH, 0.5f, RULE);
        }
    }

    private void startPage() throws IOException {
        close();
        PDPage next = new PDPage(PDRectangle.LETTER);
        document.addPage(next);
        page = new PDPageContentStream(document, next);
        pageNumber++;
        float pageHeight = next.getMediaBox().getHeight();
        fill(0, pageHeight - 5, next.getMediaBox().getWidth(), 5, GARNET);
        text("GAMECOCK RELIEF NETWORK", bold, 10, GARNET, MARGIN, pageHeight - 34);
        if (pageNumber == 1) {
            text("Volunteer trip sheet", bold, 28, TEXT, MARGIN, pageHeight - 68);
            text(requestType, regular, 12, MUTED, MARGIN, pageHeight - 88);
            y = pageHeight - 106;
        } else {
            text("Volunteer trip sheet", bold, 18, TEXT, MARGIN, pageHeight - 57);
            y = pageHeight - 72;
        }
        fill(MARGIN, y, WIDTH, 0.75f, RULE);
        y -= 8;
        fill(MARGIN, 42, WIDTH, 0.75f, RULE);
        text("Gamecock Relief Network", regular, 9, MUTED, MARGIN, 27);
        String pageLabel = "Page " + pageNumber;
        text(pageLabel, regular, 9, MUTED, MARGIN + WIDTH - regular.getStringWidth(pageLabel) * 9 / 1000, 27);
    }

    private void section(String title) throws IOException {
        ensureRoom(60);
        y -= 8;
        text(title, bold, 14, TEXT, MARGIN, y - 12);
        y -= 22;
    }

    private void medicalNeeds(String value) throws IOException {
        List<String> lines = wrap(value, regular, 11, WIDTH - 24);
        float height = 39 + lines.size() * BODY_LINE;
        if (height > 150) {
            section("Medical needs");
            paragraph(value, regular, 11, TEXT);
            return;
        }
        ensureRoom(height);
        y -= 5;
        fill(MARGIN, y - height + 10, WIDTH, height - 10, PAPER);
        fill(MARGIN, y - height + 10, 2, height - 10, GARNET);
        text("Medical needs", bold, 13, GARNET, MARGIN + 12, y - 16);
        float baseline = y - 32;
        for (String line : lines) {
            text(line, regular, 11, TEXT, MARGIN + 12, baseline);
            baseline -= BODY_LINE;
        }
        y -= height - 5;
    }

    private void stop(String number, String label, String value) throws IOException {
        float indent = 40;
        List<String> lines = wrap(orUnavailable(value), bold, 11, WIDTH - indent - 12);
        float height = 30 + lines.size() * BODY_LINE;
        // Very long legacy addresses still use the standard flowing layout.
        if (height > 150) {
            value(label, value);
            return;
        }
        ensureRoom(height);
        fill(MARGIN, y - height + 4, WIDTH, height - 4, PAPER);
        fill(MARGIN, y - height + 4, 2, height - 4, BLUSH);
        text(number, bold, 11, GARNET, MARGIN + 12, y - 23);
        text(label, bold, 9, GARNET, MARGIN + indent, y - 13);
        float baseline = y - 28;
        for (String line : lines) {
            text(line, bold, 11, TEXT, MARGIN + indent, baseline);
            baseline -= BODY_LINE;
        }
        y -= height;
    }

    private void pair(String leftLabel, String leftValue, String rightLabel, String rightValue) throws IOException {
        float gap = 24;
        float columnWidth = (WIDTH - gap) / 2;
        List<String> left = wrap(orUnavailable(leftValue), regular, 11, columnWidth);
        List<String> right = wrap(orUnavailable(rightValue), regular, 11, columnWidth);
        float height = 18 + Math.max(left.size(), right.size()) * BODY_LINE;
        if (height > 150) {
            value(leftLabel, leftValue);
            value(rightLabel, rightValue);
            return;
        }
        ensureRoom(height);
        drawField(leftLabel, left, MARGIN);
        drawField(rightLabel, right, MARGIN + columnWidth + gap);
        y -= height;
    }

    private void drawField(String label, List<String> lines, float x) throws IOException {
        text(label, bold, 9, GARNET, x, y - 8);
        float baseline = y - 22;
        for (String line : lines) {
            text(line, regular, 11, TEXT, x, baseline);
            baseline -= BODY_LINE;
        }
    }

    private void value(String label, String value) throws IOException {
        ensureRoom(30);
        paragraph(label, bold, 9, GARNET);
        paragraph(orUnavailable(value), regular, 11, TEXT);
        y -= 4;
    }

    private void paragraph(String value, PDType0Font font, float size, Color color) throws IOException {
        float leading = size + 4;
        for (String line : wrap(value, font, size, WIDTH)) {
            ensureRoom(leading);
            text(line, font, size, color, MARGIN, y - size);
            y -= leading;
        }
    }

    private List<String> wrap(String value, PDType0Font font, float size, float width) throws IOException {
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
                if (font.getStringWidth(candidate) * size / 1000 <= width) {
                    line = candidate;
                    continue;
                }
                if (!line.isEmpty()) lines.add(line);
                line = "";
                for (int offset = 0; offset < word.length();) {
                    int cp = word.codePointAt(offset);
                    offset += Character.charCount(cp);
                    String next = line + new String(Character.toChars(cp));
                    if (!line.isEmpty() && font.getStringWidth(next) * size / 1000 > width) {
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
        if (y - height < BOTTOM) startPage();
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
