package com.pacosotelo.coro.tools;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.pacosotelo.coro.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;

/**
 * Vista ligera para mostrar cantos en formato ChordPro con los acordes alineados
 * sobre la sílaba exacta, ajuste de línea sin partir palabras con acordes intermedios,
 * barra visual para bloques de coro ({@code {soc}}...{@code {eoc}}) y zoom fluido.
 */
public class ChordProView extends View {

    private static final float CHORD_SIZE_RATIO = 0.85f;
    private static final float CHORD_TO_LYRIC_GAP_RATIO = 0.08f;
    private static final float CHORD_MIN_GAP_RATIO = 0.45f;
    private static final float ROW_SPACING_RATIO = 0.20f;
    private static final float BLANK_LINE_RATIO = 0.65f;
    private static final float DIRECTIVE_TOP_SPACING_RATIO = 0.35f;

    private final TextPaint lyricPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint chordPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint directivePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint inlineDirectivePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chorusBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float density;
    private final float chorusIndentPx;
    private final float chorusBarWidthPx;

    private List<ChordProHelper.Linea> lineas = Collections.emptyList();
    private boolean mostrarAcordes = true;
    private float textSizeSp = 16f;

    private final List<VisualRow> visualRows = new ArrayList<>();
    private int lastLayoutWidth = -1;
    private boolean layoutDirty = true;
    private int measuredContentHeight = 0;

    private static final class PlacedSegment {
        final float x;
        final String chord;
        final String text;

        PlacedSegment(float x, String chord, String text) {
            this.x = x;
            this.chord = chord;
            this.text = text;
        }
    }

    private static final class Piece {
        final String chord;
        final String text;
        final float width;

        Piece(String chord, String text, float width) {
            this.chord = chord;
            this.text = text;
            this.width = width;
        }
    }

    private static final class WordGroup {
        final List<Piece> pieces = new ArrayList<>();
        float totalWidth = 0f;

        void add(Piece piece) {
            pieces.add(piece);
            totalWidth += piece.width;
        }

        boolean isEmpty() {
            return pieces.isEmpty();
        }
    }

    private static final class VisualRow {
        final ChordProHelper.TipoLinea tipo;
        final boolean enCoro;
        final float yTop;
        final float height;
        final float chordLineHeight;
        final float chordToLyricGap;
        final boolean hasChords;
        final List<PlacedSegment> placed;
        final StaticLayout directiveLayout;

        VisualRow(ChordProHelper.TipoLinea tipo, boolean enCoro, float yTop, float height,
                  float chordLineHeight, float chordToLyricGap, boolean hasChords,
                  List<PlacedSegment> placed, StaticLayout directiveLayout) {
            this.tipo = tipo;
            this.enCoro = enCoro;
            this.yTop = yTop;
            this.height = height;
            this.chordLineHeight = chordLineHeight;
            this.chordToLyricGap = chordToLyricGap;
            this.hasChords = hasChords;
            this.placed = placed;
            this.directiveLayout = directiveLayout;
        }
    }

    public ChordProView(@NonNull Context context) {
        this(context, null);
    }

    public ChordProView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ChordProView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = getResources().getDisplayMetrics().density;
        chorusIndentPx = 12f * density;
        chorusBarWidthPx = 3f * density;

        int lyricColor = ContextCompat.getColor(context, R.color.card_title_color);
        int chordColor = ContextCompat.getColor(context, R.color.chord_highlight_color);
        int directiveColor = ContextCompat.getColor(context, R.color.directive_highlight_color);

        lyricPaint.setColor(lyricColor);
        lyricPaint.setTypeface(Typeface.DEFAULT);

        chordPaint.setColor(chordColor);
        chordPaint.setTypeface(Typeface.DEFAULT_BOLD);

        directivePaint.setColor(directiveColor);
        directivePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC));

        inlineDirectivePaint.setColor(directiveColor);
        inlineDirectivePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC));

        chorusBarPaint.setColor(chordColor);
        chorusBarPaint.setAlpha(115);

        aplicarTamanoPaints(textSizeSp);
        // Permite recibir eventos de toque completos (incluido pinch-to-zoom) dentro del ScrollView
        setClickable(true);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    public void setContenido(@Nullable String textoChordPro, boolean mostrarAcordes) {
        this.lineas = ChordProHelper.parse(textoChordPro);
        this.mostrarAcordes = mostrarAcordes;
        this.layoutDirty = true;
        requestLayout();
        invalidate();
    }

    public void setTextSizeSp(float sp) {
        if (Math.abs(this.textSizeSp - sp) < 0.05f) {
            return;
        }
        this.textSizeSp = sp;
        aplicarTamanoPaints(sp);
        this.layoutDirty = true;
        requestLayout();
        invalidate();
    }

    private void aplicarTamanoPaints(float sp) {
        float lyricPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics());
        lyricPaint.setTextSize(lyricPx);
        chordPaint.setTextSize(lyricPx * CHORD_SIZE_RATIO);
        directivePaint.setTextSize(lyricPx * 0.92f);
        inlineDirectivePaint.setTextSize(lyricPx);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int measuredWidth = (widthMode == MeasureSpec.UNSPECIFIED)
                ? getResources().getDisplayMetrics().widthPixels
                : widthSize;

        int contentWidth = Math.max(1, measuredWidth - getPaddingLeft() - getPaddingRight());
        if (layoutDirty || contentWidth != lastLayoutWidth) {
            recalcularLayout(contentWidth);
        }

        int desiredHeight = measuredContentHeight + getPaddingTop() + getPaddingBottom();
        int measuredHeight = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    private void recalcularLayout(int contentWidth) {
        visualRows.clear();
        lastLayoutWidth = contentWidth;
        layoutDirty = false;

        Paint.FontMetrics lyricFm = lyricPaint.getFontMetrics();
        Paint.FontMetrics chordFm = chordPaint.getFontMetrics();

        float lyricHeight = lyricFm.descent - lyricFm.ascent;
        float chordHeight = chordFm.descent - chordFm.ascent;
        float chordToLyricGap = lyricHeight * CHORD_TO_LYRIC_GAP_RATIO;
        float chordMinGap = chordPaint.getTextSize() * CHORD_MIN_GAP_RATIO;
        float rowSpacing = lyricHeight * ROW_SPACING_RATIO;

        float y = getPaddingTop();

        for (ChordProHelper.Linea linea : lineas) {
            float indent = linea.enCoro ? chorusIndentPx : 0f;
            float maxLineWidth = Math.max(1f, contentWidth - indent);

            if (linea.tipo == ChordProHelper.TipoLinea.VACIA) {
                float h = lyricHeight * BLANK_LINE_RATIO;
                visualRows.add(new VisualRow(ChordProHelper.TipoLinea.VACIA, linea.enCoro, y, h,
                        0f, 0f, false, Collections.emptyList(), null));
                y += h;
                continue;
            }

            if (linea.tipo == ChordProHelper.TipoLinea.DIRECTIVA) {
                if (y > getPaddingTop()) {
                    y += lyricHeight * DIRECTIVE_TOP_SPACING_RATIO;
                }
                StaticLayout sl = StaticLayout.Builder
                        .obtain(linea.directiva, 0, linea.directiva.length(), directivePaint, (int) Math.ceil(maxLineWidth))
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .build();
                float h = sl.getHeight();
                visualRows.add(new VisualRow(ChordProHelper.TipoLinea.DIRECTIVA, linea.enCoro, y, h,
                        0f, 0f, false, Collections.emptyList(), sl));
                y += h + rowSpacing;
                continue;
            }

            List<WordGroup> groups = construirGrupos(linea.segmentos, chordMinGap, maxLineWidth);
            List<Piece> rowPieces = new ArrayList<>();
            float rowWidth = 0f;
            boolean rowHasChords = false;

            for (WordGroup group : groups) {
                if (!rowPieces.isEmpty() && rowWidth + group.totalWidth > maxLineWidth) {
                    y = emitirFilaLetra(rowPieces, rowHasChords, linea.enCoro, indent, y,
                            lyricHeight, chordHeight, chordToLyricGap, rowSpacing);
                    rowPieces = new ArrayList<>();
                    rowWidth = 0f;
                    rowHasChords = false;
                }

                if (group.totalWidth <= maxLineWidth) {
                    for (Piece p : group.pieces) {
                        rowPieces.add(p);
                        if (!p.chord.isEmpty()) rowHasChords = true;
                    }
                    rowWidth += group.totalWidth;
                } else {
                    // Palabra/grupo más ancho que la pantalla: partir por pieza
                    for (Piece p : group.pieces) {
                        if (!rowPieces.isEmpty() && rowWidth + p.width > maxLineWidth) {
                            y = emitirFilaLetra(rowPieces, rowHasChords, linea.enCoro, indent, y,
                                    lyricHeight, chordHeight, chordToLyricGap, rowSpacing);
                            rowPieces = new ArrayList<>();
                            rowWidth = 0f;
                            rowHasChords = false;
                        }
                        rowPieces.add(p);
                        if (!p.chord.isEmpty()) rowHasChords = true;
                        rowWidth += p.width;
                    }
                }
            }

            if (!rowPieces.isEmpty()) {
                y = emitirFilaLetra(rowPieces, rowHasChords, linea.enCoro, indent, y,
                        lyricHeight, chordHeight, chordToLyricGap, rowSpacing);
            }
        }

        measuredContentHeight = Math.max(0, (int) Math.ceil(y - getPaddingTop()));
    }

    private float emitirFilaLetra(List<Piece> pieces, boolean hasChords, boolean enCoro,
                                  float indent, float y, float lyricHeight, float chordHeight,
                                  float chordToLyricGap, float rowSpacing) {
        List<PlacedSegment> placed = new ArrayList<>(pieces.size());
        float x = getPaddingLeft() + indent;
        for (Piece p : pieces) {
            placed.add(new PlacedSegment(x, p.chord, p.text));
            x += p.width;
        }
        float h = hasChords ? (chordHeight + chordToLyricGap + lyricHeight) : lyricHeight;
        visualRows.add(new VisualRow(ChordProHelper.TipoLinea.LETRA, enCoro, y, h,
                chordHeight, chordToLyricGap, hasChords, placed, null));
        return y + h + rowSpacing;
    }

    private List<WordGroup> construirGrupos(List<ChordProHelper.Segmento> segmentos,
                                            float chordMinGap, float maxLineWidth) {
        List<WordGroup> groups = new ArrayList<>();
        WordGroup current = new WordGroup();

        for (ChordProHelper.Segmento seg : segmentos) {
            String chord = mostrarAcordes ? seg.acorde : "";
            String text = seg.texto;

            if (text.isEmpty()) {
                if (!chord.isEmpty()) {
                    float w = chordPaint.measureText(chord) + chordMinGap;
                    current.add(new Piece(chord, "", w));
                    // Permitir salto entre acordes consecutivos sin letra
                    groups.add(current);
                    current = new WordGroup();
                }
                continue;
            }

            int start = 0;
            boolean firstChunk = true;
            while (start < text.length()) {
                int end = start;
                if (Character.isWhitespace(text.charAt(start))) {
                    while (end < text.length() && Character.isWhitespace(text.charAt(end))) {
                        end++;
                    }
                } else {
                    while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
                        end++;
                    }
                    // Pegar los espacios finales a la palabra para no iniciar la línea siguiente con espacio
                    while (end < text.length() && Character.isWhitespace(text.charAt(end))) {
                        end++;
                    }
                }

                String chunk = text.substring(start, end);
                String chunkChord = firstChunk ? chord : "";
                firstChunk = false;

                boolean endsWithSpace = Character.isWhitespace(chunk.charAt(chunk.length() - 1));
                float textW = medirTextoConDirectivas(chunk);
                float chordW = chunkChord.isEmpty() ? 0f : chordPaint.measureText(chunkChord) + chordMinGap;

                if (chunkChord.isEmpty() && textW > maxLineWidth) {
                    // Cortar una palabra larguísima sin acordes para no salirse de pantalla
                    if (!current.isEmpty()) {
                        groups.add(current);
                        current = new WordGroup();
                    }
                    int s = 0;
                    while (s < chunk.length()) {
                        int count = lyricPaint.breakText(chunk, s, chunk.length(), true, maxLineWidth, null);
                        if (count <= 0) count = 1;
                        String sub = chunk.substring(s, s + count);
                        WordGroup wg = new WordGroup();
                        wg.add(new Piece("", sub, lyricPaint.measureText(sub)));
                        groups.add(wg);
                        s += count;
                    }
                } else {
                    current.add(new Piece(chunkChord, chunk, Math.max(textW, chordW)));
                    if (endsWithSpace) {
                        groups.add(current);
                        current = new WordGroup();
                    }
                }

                start = end;
            }
        }

        if (!current.isEmpty()) {
            groups.add(current);
        }
        return groups;
    }

    private float medirTextoConDirectivas(@NonNull String text) {
        if (text.isEmpty()) return 0f;
        Matcher m = TransportadorTonos.PATTERN_DIRECTIVE.matcher(text);
        if (!m.find()) {
            return lyricPaint.measureText(text);
        }
        float width = 0f;
        int cursor = 0;
        do {
            String grp = m.group();
            boolean esAcorde = grp.startsWith("[") && grp.endsWith("]")
                    && ChordProHelper.esAcordeValido(grp.substring(1, grp.length() - 1));
            if (esAcorde) continue;
            if (m.start() > cursor) {
                width += lyricPaint.measureText(text, cursor, m.start());
            }
            width += inlineDirectivePaint.measureText(text, m.start(), m.end());
            cursor = m.end();
        } while (m.find());
        if (cursor < text.length()) {
            width += lyricPaint.measureText(text, cursor, text.length());
        }
        return width;
    }

    private void dibujarTextoConDirectivas(@NonNull Canvas canvas, @NonNull String text, float startX, float baseline) {
        Matcher m = TransportadorTonos.PATTERN_DIRECTIVE.matcher(text);
        if (!m.find()) {
            canvas.drawText(text, startX, baseline, lyricPaint);
            return;
        }
        float x = startX;
        int cursor = 0;
        do {
            String grp = m.group();
            boolean esAcorde = grp.startsWith("[") && grp.endsWith("]")
                    && ChordProHelper.esAcordeValido(grp.substring(1, grp.length() - 1));
            if (esAcorde) continue;
            if (m.start() > cursor) {
                canvas.drawText(text, cursor, m.start(), x, baseline, lyricPaint);
                x += lyricPaint.measureText(text, cursor, m.start());
            }
            canvas.drawText(text, m.start(), m.end(), x, baseline, inlineDirectivePaint);
            x += inlineDirectivePaint.measureText(text, m.start(), m.end());
            cursor = m.end();
        } while (m.find());
        if (cursor < text.length()) {
            canvas.drawText(text, cursor, text.length(), x, baseline, lyricPaint);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (visualRows.isEmpty()) return;

        Paint.FontMetrics lyricFm = lyricPaint.getFontMetrics();
        Paint.FontMetrics chordFm = chordPaint.getFontMetrics();
        float padLeft = getPaddingLeft();

        // Dibujar barra lateral continua por cada bloque de coro ({soc}...{eoc})
        float chorusTop = -1f;
        float chorusBottom = -1f;
        for (VisualRow row : visualRows) {
            if (row.enCoro) {
                if (row.tipo != ChordProHelper.TipoLinea.VACIA) {
                    if (chorusTop < 0f) chorusTop = row.yTop;
                    chorusBottom = row.yTop + row.height;
                }
            } else if (chorusTop >= 0f) {
                canvas.drawRect(padLeft, chorusTop, padLeft + chorusBarWidthPx, chorusBottom, chorusBarPaint);
                chorusTop = -1f;
                chorusBottom = -1f;
            }
        }
        if (chorusTop >= 0f) {
            canvas.drawRect(padLeft, chorusTop, padLeft + chorusBarWidthPx, chorusBottom, chorusBarPaint);
        }

        for (VisualRow row : visualRows) {
            if (row.tipo == ChordProHelper.TipoLinea.DIRECTIVA && row.directiveLayout != null) {
                canvas.save();
                canvas.translate(padLeft + (row.enCoro ? chorusIndentPx : 0f), row.yTop);
                row.directiveLayout.draw(canvas);
                canvas.restore();
            } else if (row.tipo == ChordProHelper.TipoLinea.LETRA) {
                float chordBaseline = row.yTop - chordFm.ascent;
                float lyricBaseline = row.hasChords
                        ? (row.yTop + row.chordLineHeight + row.chordToLyricGap - lyricFm.ascent)
                        : (row.yTop - lyricFm.ascent);

                for (PlacedSegment seg : row.placed) {
                    if (row.hasChords && !seg.chord.isEmpty()) {
                        canvas.drawText(seg.chord, seg.x, chordBaseline, chordPaint);
                    }
                    if (!seg.text.isEmpty()) {
                        dibujarTextoConDirectivas(canvas, seg.text, seg.x, lyricBaseline);
                    }
                }
            }
        }
    }
}
