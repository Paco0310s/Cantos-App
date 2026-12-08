package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.pacosotelo.coro.ui.ViewPDFActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.regex.Pattern;

public class TemplatePDF {
    private static final Pattern PATTERN_DIRECTIVE = Pattern.compile("(?i).*(INTRO|CORO|ESTROFA|PUENTE|FINAL).*");
    private static final Font fDirective = new Font(Font.FontFamily.TIMES_ROMAN, 12, Font.BOLDITALIC, BaseColor.BLUE);

    private File folder;
    private Context contexto;
    private File pdfFile;
    private Document document;
    private PdfWriter pdfWriter;
    private Paragraph paragraph;
    private Font fTitle = new Font(Font.FontFamily.TIMES_ROMAN, 20, Font.BOLD, BaseColor.RED);
    private Font fSubtitle = new Font(Font.FontFamily.TIMES_ROMAN, 18, Font.BOLD);
    private Font fText = new Font(Font.FontFamily.TIMES_ROMAN, 12, Font.BOLD);
    private Font fHighText = new Font(Font.FontFamily.TIMES_ROMAN, 12, Font.BOLD, BaseColor.RED);

    public TemplatePDF(Context contexto) {
        this.contexto = contexto;
    }

    public boolean openDocument(String nombre) {
        createFile(nombre);

        try {
            document = new Document(PageSize.A4);
            pdfWriter = PdfWriter.getInstance(document, new FileOutputStream(pdfFile));
            document.open();
            return true;
        } catch(Exception e) {
            Log.e("openDocument", e.toString());
            return false;
        }
    }

    private void createFile(String nombre) {
        // Usar getExternalFilesDir() para app-scoped storage (mejor en Android 11+)
        // Esto no requiere WRITE_EXTERNAL_STORAGE y evita problemas de permisos
        folder = new File(contexto.getExternalFilesDir(null), "Cantos");

        if (!folder.exists()) {
            folder.mkdirs();
        }

        String safeName = (nombre != null && !nombre.trim().isEmpty())
                ? nombre.trim().replaceAll("[\\\\/:*?\"<>|]", "_")
                : "Canto";
        pdfFile = new File(folder, safeName + ".pdf");
    }

    public void closeDocument() {
        if (document != null && document.isOpen()) {
            document.close();
        }
    }

    public void addMetaData(String title, String subject, String author) {
        if (document == null || !document.isOpen()) return;
        document.addTitle(title != null ? title : "");
        document.addSubject(subject != null ? subject : "");
        document.addAuthor(author != null ? author : "");
    }

    public void addTitle(String title) {
        if (document == null || !document.isOpen()) return;
        try {
            paragraph = new Paragraph();
            addChildP(new Paragraph(title != null ? title : "", fTitle));
            paragraph.setSpacingAfter(20);
            document.add(paragraph);
        } catch (DocumentException e) {
            Log.e("addTitles",e.toString());
        }
    }

    public void addTitles(String title, String subTitle, String date) {
        if (document == null || !document.isOpen()) return;
        try {
            paragraph = new Paragraph();
            addChildP(new Paragraph(title != null ? title : "", fTitle));
            addChildP(new Paragraph(subTitle != null ? subTitle : "", fSubtitle));
            addChildP(new Paragraph("Generado: " + (date != null ? date : ""), fHighText));
            paragraph.setSpacingAfter(30);
            document.add(paragraph);
        } catch (DocumentException e) {
            Log.e("addTitles",e.toString());
        }
    }

    private void addChildP(Paragraph childParagraph) {
        childParagraph.setAlignment(Element.ALIGN_CENTER);
        paragraph.add(childParagraph);
    }

    public void addParagraph(String text) {
        if (document == null || !document.isOpen() || text == null) return;
        try {
            paragraph = new Paragraph();
            paragraph.setSpacingAfter(5);
            paragraph.setSpacingBefore(5);

            String[] lines = text.split("\n");
            for (String line : lines) {
                Paragraph lineP = new Paragraph();
                lineP.setAlignment(Element.ALIGN_LEFT);

                String[] words = line.split("(?<= )|(?= )");
                for (String word : words) {
                    if (word.startsWith("'") && word.endsWith("'")) {
                        lineP.add(new Phrase(word, fHighText));
                    } else if (PATTERN_DIRECTIVE.matcher(word).matches()) {
                        lineP.add(new Phrase(word, fDirective));
                    } else {
                        lineP.add(new Phrase(word, fText));
                    }
                }
                paragraph.add(lineP);
            }
            document.add(paragraph);
        } catch (DocumentException e) {
            Log.e("addParagraph", e.toString());
        }
    }

    public void createTable(String[] header, ArrayList<String[]> clients) {
        try {
            paragraph = new Paragraph();
            paragraph.setFont(fText);
            PdfPTable pdfPTable = new PdfPTable(header.length);
            pdfPTable.setWidthPercentage(100);
            pdfPTable.setSpacingBefore(20);
            PdfPCell pdfPCell;

            int iColumn = 0;

            while (iColumn < header.length) {
                pdfPCell = new PdfPCell(new Phrase(header[iColumn++], fSubtitle));
                pdfPCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                pdfPCell.setBackgroundColor(BaseColor.GREEN);
                pdfPTable.addCell(pdfPCell);
            }

            for (int iRow = 0; iRow < clients.size(); iRow++) {
                String[] row = clients.get(iRow);
                for (iColumn = 0; iColumn < header.length; iColumn++) {
                    pdfPCell = new PdfPCell(new Phrase(row[iColumn]));
                    pdfPCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                    pdfPCell.setFixedHeight(40);
                    pdfPTable.addCell(pdfPCell);
                }
            }

            paragraph.add(pdfPTable);
            document.add(paragraph);

        } catch (DocumentException e) {
            Log.e("createTable",e.toString());
        }
    }

    public void addImgName (String imageName) {
        try{
            Image image = Image.getInstance(folder.getAbsolutePath() + File.separator + imageName + ".jpg");
            image.setSpacingBefore(5);
            image.setSpacingAfter(5);
            image.scaleToFit(400,400);
            image.setAlignment(Element.ALIGN_CENTER);
            document.add(image);
        }catch (Exception e){
            Log.e("addImgName ", e.toString());
        }
    }

    public void viewPDF() {
        Intent i = new Intent(contexto, ViewPDFActivity.class);
        i.putExtra("path", pdfFile.getAbsolutePath());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        contexto.startActivity(i);
    }

    public void appViewPDF(Activity activity) {
        if(pdfFile.exists()) {
            Uri uri = Uri.fromFile(pdfFile);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/pdf");

            try {
                activity.startActivity(i);
            } catch(ActivityNotFoundException e) {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.adobe.reader")));
                Toast.makeText(activity.getApplicationContext(), "Instala un visualizador de PDF", Toast.LENGTH_SHORT).show();
            }

        } else {
            Toast.makeText(activity.getApplicationContext(), "No se encontró el archivo", Toast.LENGTH_SHORT).show();
        }
    }
}
