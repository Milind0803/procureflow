package com.procureflow.po;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

@Service
public class PoPdfService {
    public byte[] render(PoDtos.View po) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4);
        PdfWriter.getInstance(doc, out);
        doc.open();
        Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
        Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
        doc.add(new Paragraph("Purchase Order " + po.poNumber(), title));
        doc.add(new Paragraph("Supplier: " + po.supplierName()));
        doc.add(new Paragraph("Status: " + po.status()));
        doc.add(new Paragraph("Expected delivery: "
                + (po.expectedDeliveryDate() == null ? "-" : po.expectedDeliveryDate())));
        doc.add(new Paragraph(" "));
        PdfPTable table = new PdfPTable(new float[]{5, 2, 3, 3});
        table.setWidthPercentage(100);
        Stream.of("Item", "Qty", "Unit price (INR)", "Amount (INR)").forEach(h -> table.addCell(new Phrase(h, bold)));
        po.items().forEach(i -> {
            table.addCell(i.itemName());
            table.addCell(String.valueOf(i.quantity()));
            table.addCell(i.unitPrice().toPlainString());
            table.addCell(i.unitPrice().multiply(java.math.BigDecimal.valueOf(i.quantity())).toPlainString());
        });
        doc.add(table);
        doc.add(new Paragraph(" "));
        doc.add(new Paragraph("Subtotal: INR " + po.subtotal()));
        doc.add(new Paragraph("Tax: " + po.taxRate() + "%"));
        doc.add(new Paragraph("Total: INR " + po.totalAmount(), bold));
        doc.close();
        return out.toByteArray();
    }
}
