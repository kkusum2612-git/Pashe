package com.pashe.app.blood.donation;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;

/** One-page, dependency-free PDF. Java logical fonts use installed system fonts. */
@Service
public class DonationCertificateService {
    public byte[] create(DonationRecord record) {
        if (!record.confirmed()) throw new IllegalArgumentException("Donation is not confirmed");
        BufferedImage image = new BufferedImage(1400, 990, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE); g.fillRect(0, 0, 1400, 990);
            g.setColor(new Color(29, 78, 216)); g.fillRect(0, 0, 1400, 18);
            g.drawRect(40, 40, 1320, 910);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 32)); g.drawString("PASHE  /  BLOOD NETWORK", 92, 112);
            g.setColor(new Color(15, 23, 42));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 62)); g.drawString("Donation Certificate", 90, 210);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 30));
            g.drawString("Recognizing a requester-confirmed blood donation by", 92, 278);
            fitted(g, record.donorName(), 92, 355, 1200, 48, Font.BOLD);
            g.setColor(new Color(71, 85, 105));
            fitted(g, "Hospital: " + record.hospitalName(), 92, 460, 1200, 33, Font.PLAIN);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 33));
            g.drawString("Confirmed donation date: " + record.donationDate(), 92, 525);
            g.drawString("Blood group: " + record.donorBloodGroup() + "     Units: 1", 92, 590);
            g.setColor(new Color(29, 78, 216)); g.drawLine(92, 680, 1308, 680);
            g.setColor(new Color(71, 85, 105)); g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 24));
            g.drawString("Certificate reference: " + record.id(), 92, 739);
            g.drawString("Donor account reference: " + record.donorUserId(), 92, 780);
            g.drawString("Issued by Pashe from a requester-confirmed record.", 92, 855);
            g.drawString("This is an acknowledgement, not a medical clearance or hospital-issued certificate.", 92, 893);
        } finally { g.dispose(); }
        try {
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "jpg", jpeg)) throw new IOException("JPEG encoder unavailable");
            return pdf(jpeg.toByteArray());
        } catch (IOException e) { throw new IllegalStateException("Certificate generation failed", e); }
    }
    private static void fitted(Graphics2D g, String text, int x, int y, int width, int size, int style) {
        // Fit long names and hospital labels without wrapping over other fields.
        g.setFont(new Font(Font.SANS_SERIF, style, size));
        while (size > 16 && g.getFontMetrics().stringWidth(text) > width) {
            g.setFont(new Font(Font.SANS_SERIF, style, --size));
        }
        if (g.getFontMetrics().stringWidth(text) > width) {
            int end = text.length();
            while (end > 0 && g.getFontMetrics().stringWidth(text.substring(0, end) + "...") > width) {
                end = text.offsetByCodePoints(end, -1);
            }
            text = text.substring(0, end) + "...";
        }
        g.drawString(text, x, y);
    }
    private static byte[] pdf(byte[] jpeg) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        ascii(out, "%PDF-1.4\n");
        object(out, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>");
        object(out, offsets, 2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>");
        object(out, offsets, 3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>");
        offsets.add(out.size());
        ascii(out, "4 0 obj\n<< /Type /XObject /Subtype /Image /Width 1400 /Height 990 /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + jpeg.length + " >>\nstream\n");
        out.write(jpeg); ascii(out, "\nendstream\nendobj\n");
        String content = "q\n842 0 0 595 0 0 cm\n/Im0 Do\nQ\n";
        offsets.add(out.size());
        ascii(out, "5 0 obj\n<< /Length " + content.length() + " >>\nstream\n" + content + "endstream\nendobj\n");
        int xref = out.size();
        ascii(out, "xref\n0 6\n0000000000 65535 f \n");
        for (int offset : offsets) ascii(out, String.format(java.util.Locale.ROOT, "%010d 00000 n \n", offset));
        ascii(out, "trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
        return out.toByteArray();
    }
    private static void object(ByteArrayOutputStream out, List<Integer> offsets, int id, String body) {
        offsets.add(out.size()); ascii(out, id + " 0 obj\n" + body + "\nendobj\n");
    }
    private static void ascii(ByteArrayOutputStream out, String value) {
        out.writeBytes(value.getBytes(StandardCharsets.US_ASCII));
    }
}
