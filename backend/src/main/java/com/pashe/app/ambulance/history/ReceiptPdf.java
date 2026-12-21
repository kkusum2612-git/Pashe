package com.pashe.app.ambulance.history;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ReceiptPdf {
    private static final DateTimeFormatter DATE = DateTimeFormatter
            .ofPattern("dd MMM uuuu, HH:mm", Locale.ENGLISH).withZone(ZoneId.of("Asia/Dhaka"));

    static byte[] render(Trip trip) {
        String unit = trip.currency().replaceAll("[^A-Z]", "") + " ";
        String content = "0.02 0.31 0.30 rg 0 695 595 147 re f\n1 g\n"
                + line(787, 14, "PASHE    /    AMBULANCE")
                + line(733, 30, "Trip receipt")
                + "0.1 0.18 0.24 rg\n"
                + line(638, 15, "Completed   " + DATE.format(trip.completed()) + "   (Dhaka)")
                + line(607, 12, "Booking   " + trip.id())
                + line(534, 13, "FARE BREAKDOWN")
                + line(486, 16, "Base fare") + line(320, 486, 16, unit + trip.base())
                + line(444, 16, "Distance") + line(320, 444, 16, trip.distance() + " km")
                + line(402, 16, "Rate per km") + line(320, 402, 16, unit + trip.rate())
                + line(360, 16, "Distance charge") + line(320, 360, 16, unit + trip.charge())
                + "0.02 0.31 0.30 rg 48 330 499 1 re f\n"
                + line(283, 19, "Total fare") + line(320, 283, 19, unit + trip.total())
                + line(83, 11, "This receipt records the booked fare. It does not confirm payment.");

        // All content is ASCII, so character offsets equal byte offsets.
        List<String> objects = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F 4 0 R >> >> /Contents 5 0 R >>",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
                "<< /Length " + content.length() + " >>\nstream\n" + content + "endstream");
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (String object : objects) {
            offsets.add(pdf.length());
            pdf.append(offsets.size()).append(" 0 obj\n").append(object).append("\nendobj\n");
        }
        int start = pdf.length();
        int size = offsets.size() + 1;
        pdf.append("xref\n0 ").append(size).append("\n0000000000 65535 f \n");
        for (int offset : offsets) {
            pdf.append(String.format(Locale.ROOT, "%010d 00000 n \n", offset));
        }
        return pdf.append("trailer\n<< /Size ").append(size)
                .append(" /Root 1 0 R >>\nstartxref\n").append(start)
                .append("\n%%EOF\n").toString().getBytes(StandardCharsets.US_ASCII);
    }

    private static String line(int y, int size, String text) {
        return line(48, y, size, text);
    }

    private static String line(int x, int y, int size, String text) {
        String escaped = text.replace("(", "\\(").replace(")", "\\)");
        return "BT /F " + size + " Tf " + x + " " + y + " Td (" + escaped + ") Tj ET\n";
    }
}
