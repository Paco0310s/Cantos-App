package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.pdf.PdfWriter;
import com.itextpdf.text.pdf.draw.LineSeparator;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.ui.ViewPDFActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TemplatePDF {
    private static final Pattern PATTERN_CHORD = TransportadorTonos.PATTERN_CHORD;
    private static final Pattern PATTERN_DIRECTIVE = TransportadorTonos.PATTERN_DIRECTIVE;

    private static final BaseColor COLOR_TITLE = new BaseColor(17, 17, 17);
    private static final BaseColor COLOR_TEXT = new BaseColor(28, 28, 36);
    private static final BaseColor COLOR_SUBTITLE = new BaseColor(95, 99, 104);
    private static final BaseColor COLOR_CHORD = new BaseColor(216, 27, 96);
    private static final BaseColor COLOR_DIRECTIVE = new BaseColor(230, 74, 25);
    private static final BaseColor COLOR_DIVIDER = new BaseColor(218, 222, 232);

    private static final Font fDirective = new Font(Font.FontFamily.HELVETICA, 12f, Font.BOLDITALIC, COLOR_DIRECTIVE);

    private File folder;
    private Context contexto;
    private File pdfFile;
    private Document document;
    private PdfWriter pdfWriter;
    private Paragraph paragraph;
    private final Font fTitle = new Font(Font.FontFamily.HELVETICA, 24f, Font.BOLD, COLOR_TITLE);
    private final Font fSubtitle = new Font(Font.FontFamily.HELVETICA, 11.5f, Font.NORMAL, COLOR_SUBTITLE);
    private final Font fToneMeta = new Font(Font.FontFamily.HELVETICA, 11.5f, Font.BOLD, COLOR_CHORD);
    private final Font fText = new Font(Font.FontFamily.HELVETICA, 13f, Font.NORMAL, COLOR_TEXT);
    private final Font fChord = new Font(Font.FontFamily.HELVETICA, 13f, Font.BOLD, COLOR_CHORD);
    private final Font fTextMono = new Font(Font.FontFamily.COURIER, 10.5f, Font.NORMAL, COLOR_TEXT);
    private final Font fChordMono = new Font(Font.FontFamily.COURIER, 10.5f, Font.BOLD, COLOR_CHORD);

    public TemplatePDF(Context contexto) {
        this.contexto = contexto;
    }

    public boolean openDocument(String nombre) {
        createFile(nombre);

        try {
            document = new Document(PageSize.A4, 48, 48, 46, 46);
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
            Log.e("addTitles", e.toString());
        }
    }

    public void addTitles(String title, String subTitle, String tono) {
        if (document == null || !document.isOpen()) return;
        try {
            String safeTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : "Canto";
            String autor = subTitle != null ? subTitle.trim() : "";
            String tonoText = tono != null ? tono.trim() : "";

            Paragraph pTitle = new Paragraph(safeTitle, fTitle);
            pTitle.setAlignment(Element.ALIGN_LEFT);
            pTitle.setLeading(28f);

            if (!autor.isEmpty() || !tonoText.isEmpty()) {
                pTitle.setSpacingAfter(6f);
                document.add(pTitle);

                Paragraph pMeta = new Paragraph();
                pMeta.setAlignment(Element.ALIGN_LEFT);
                pMeta.setLeading(16f);
                pMeta.setSpacingAfter(10f);

                if (!autor.isEmpty()) {
                    pMeta.add(new Chunk("Autor: " + autor, fSubtitle));
                }
                if (!autor.isEmpty() && !tonoText.isEmpty()) {
                    pMeta.add(new Chunk("   \u2022   ", fSubtitle));
                }
                if (!tonoText.isEmpty()) {
                    int colonIdx = tonoText.indexOf(':');
                    if (colonIdx >= 0 && colonIdx + 1 < tonoText.length()) {
                        String label = tonoText.substring(0, colonIdx + 1) + " ";
                        String value = tonoText.substring(colonIdx + 1).trim();
                        pMeta.add(new Chunk(label, fSubtitle));
                        pMeta.add(new Chunk(value, fToneMeta));
                    } else {
                        pMeta.add(new Chunk("Tono: ", fSubtitle));
                        pMeta.add(new Chunk(tonoText, fToneMeta));
                    }
                }
                document.add(pMeta);
            } else {
                pTitle.setSpacingAfter(10f);
                document.add(pTitle);
            }

            LineSeparator divider = new LineSeparator(0.8f, 100f, COLOR_DIVIDER, Element.ALIGN_LEFT, -2f);
            Paragraph pDivider = new Paragraph();
            pDivider.add(new Chunk(divider));
            pDivider.setSpacingAfter(14f);
            document.add(pDivider);
        } catch (DocumentException e) {
            Log.e("addTitles", e.toString());
        }
    }

    private void addChildP(Paragraph childParagraph) {
        childParagraph.setAlignment(Element.ALIGN_LEFT);
        paragraph.add(childParagraph);
    }

    public void addParagraph(String text) {
        if (document == null || !document.isOpen() || text == null) return;
        if (ChordProHelper.esChordPro(text)) {
            addChordProParagraph(text);
            return;
        }
        try {
            String[] lines = text.split("\\r?\\n", -1);
            for (String line : lines) {
                if (line.trim().isEmpty()) {
                    Paragraph spacer = new Paragraph("\u00A0", fText);
                    spacer.setLeading(12f);
                    document.add(spacer);
                    continue;
                }

                Paragraph lineP = new Paragraph();
                lineP.setAlignment(Element.ALIGN_LEFT);
                lineP.setLeading(18.5f);

                Matcher chordMatcher = PATTERN_CHORD.matcher(line);
                int lastIndex = 0;
                while (chordMatcher.find()) {
                    if (chordMatcher.start() > lastIndex) {
                        String segment = line.substring(lastIndex, chordMatcher.start());
                        appendTextWithDirectives(lineP, segment, lastIndex == 0);
                    }
                    String chord = chordMatcher.group(1);
                    if (chord != null && !chord.isEmpty()) {
                        lineP.add(new Chunk(chord, fChord));
                    }
                    lastIndex = chordMatcher.end();
                }

                if (lastIndex < line.length()) {
                    appendTextWithDirectives(lineP, line.substring(lastIndex), lastIndex == 0);
                }

                document.add(lineP);
            }
        } catch (DocumentException e) {
            Log.e("addParagraph", e.toString());
        }
    }

    private void addChordProParagraph(String text) {
        try {
            List<ChordProHelper.Linea> lineas = ChordProHelper.parse(text);
            for (ChordProHelper.Linea linea : lineas) {
                float indent = linea.enCoro ? 14f : 0f;
                if (linea.tipo == ChordProHelper.TipoLinea.VACIA) {
                    Paragraph spacer = new Paragraph("\u00A0", fText);
                    spacer.setLeading(11f);
                    document.add(spacer);
                    continue;
                }
                if (linea.tipo == ChordProHelper.TipoLinea.DIRECTIVA) {
                    Paragraph pDir = new Paragraph(linea.directiva, fDirective);
                    pDir.setAlignment(Element.ALIGN_LEFT);
                    pDir.setLeading(16f);
                    pDir.setSpacingBefore(4f);
                    pDir.setSpacingAfter(2f);
                    pDir.setIndentationLeft(indent);
                    document.add(pDir);
                    continue;
                }

                if (!linea.tieneAcordes()) {
                    StringBuilder plain = new StringBuilder();
                    for (ChordProHelper.Segmento s : linea.segmentos) {
                        plain.append(s.texto);
                    }
                    Paragraph pText = new Paragraph(preserveSpacing(plain.toString(), true), fText);
                    pText.setAlignment(Element.ALIGN_LEFT);
                    pText.setLeading(18f);
                    pText.setIndentationLeft(indent);
                    document.add(pText);
                    continue;
                }

                List<ChordProHelper.ParDosLineas> pares = ChordProHelper.renderizarDosLineas(linea, 72);
                for (ChordProHelper.ParDosLineas par : pares) {
                    Paragraph pPair = new Paragraph();
                    pPair.setAlignment(Element.ALIGN_LEFT);
                    pPair.setLeading(13.5f);
                    pPair.setSpacingAfter(3f);
                    pPair.setIndentationLeft(indent);
                    pPair.setKeepTogether(true);
                    if (!par.acordes.isEmpty()) {
                        pPair.add(new Chunk(preserveSpacing(par.acordes, true), fChordMono));
                        if (!par.letra.isEmpty()) {
                            pPair.add(Chunk.NEWLINE);
                        }
                    }
                    if (!par.letra.isEmpty()) {
                        pPair.add(new Chunk(preserveSpacing(par.letra, true), fTextMono));
                    }
                    document.add(pPair);
                }
            }
        } catch (DocumentException e) {
            Log.e("addChordProParagraph", e.toString());
        }
    }

    private void appendTextWithDirectives(Paragraph target, String segment, boolean atLineStart) {
        if (segment == null || segment.isEmpty()) return;

        Matcher directiveMatcher = PATTERN_DIRECTIVE.matcher(segment);
        int lastIndex = 0;
        while (directiveMatcher.find()) {
            if (directiveMatcher.start() > lastIndex) {
                String plain = segment.substring(lastIndex, directiveMatcher.start());
                target.add(new Chunk(preserveSpacing(plain, atLineStart && lastIndex == 0), fText));
            }
            String directive = directiveMatcher.group();
            target.add(new Chunk(preserveSpacing(directive, atLineStart && directiveMatcher.start() == 0), fDirective));
            lastIndex = directiveMatcher.end();
        }

        if (lastIndex < segment.length()) {
            String tail = segment.substring(lastIndex);
            target.add(new Chunk(preserveSpacing(tail, atLineStart && lastIndex == 0), fText));
        }
    }

    private String preserveSpacing(String text, boolean atLineStart) {
        if (text == null || text.isEmpty()) return "";
        String result = text.replaceAll("(?<= ) ", "\u00A0");
        if (atLineStart && result.startsWith(" ")) {
            int i = 0;
            StringBuilder sb = new StringBuilder(result.length());
            while (i < result.length() && result.charAt(i) == ' ') {
                sb.append('\u00A0');
                i++;
            }
            sb.append(result.substring(i));
            return sb.toString();
        }
        return result;
    }

    public static void exportarCantoAsync(
            @NonNull Activity activity,
            @NonNull ExecutorService executor,
            @NonNull String nombre,
            @NonNull String autor,
            @NonNull String tono,
            @NonNull String texto
    ) {
        executor.execute(() -> {
            try {
                TemplatePDF templatePDF = new TemplatePDF(activity);
                if (!templatePDF.openDocument(nombre)) {
                    activity.runOnUiThread(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            Toast.makeText(activity, activity.getString(R.string.msg_error_crear_pdf, "No se pudo abrir el archivo"), Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                templatePDF.addMetaData(nombre, "Canto", "Coro");
                templatePDF.addTitles(nombre, autor, tono);
                templatePDF.addParagraph(texto);
                templatePDF.closeDocument();
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        templatePDF.viewPDF();
                        Toast.makeText(activity, activity.getString(R.string.msg_pdf_creado), Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        Toast.makeText(activity, activity.getString(R.string.msg_error_crear_pdf, e.getMessage()), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    public void viewPDF() {
        Intent i = new Intent(contexto, ViewPDFActivity.class);
        i.putExtra("path", pdfFile.getAbsolutePath());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        contexto.startActivity(i);
    }
}
