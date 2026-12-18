package com.pacosotelo.coro.tools;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChordProHelperTest {

    @Test
    public void esAcordeValido_soportaLatinoAmericanoYDescartaDirectivas() {
        assertTrue(ChordProHelper.esAcordeValido("DO"));
        assertTrue(ChordProHelper.esAcordeValido("SOL#m7"));
        assertTrue(ChordProHelper.esAcordeValido("MIb"));
        assertTrue(ChordProHelper.esAcordeValido("FAm/DO"));
        assertTrue(ChordProHelper.esAcordeValido("Sol"));
        assertTrue(ChordProHelper.esAcordeValido("Am7"));
        assertTrue(ChordProHelper.esAcordeValido("G/B"));
        assertTrue(ChordProHelper.esAcordeValido("F#m7b5"));
        assertTrue(ChordProHelper.esAcordeValido("Bbmaj7"));
        assertTrue(ChordProHelper.esAcordeValido("Csus4"));
        assertTrue(ChordProHelper.esAcordeValido("C(add9)"));
        assertTrue(ChordProHelper.esAcordeValido("C7(b9)"));
        assertTrue(ChordProHelper.esAcordeValido("F#m7(b5)"));
        assertTrue(ChordProHelper.esAcordeValido("N.C."));
        assertTrue(ChordProHelper.esAcordeValido("NC"));

        assertFalse(ChordProHelper.esAcordeValido("C()"));
        assertFalse(ChordProHelper.esAcordeValido("CORO"));
        assertFalse(ChordProHelper.esAcordeValido("INTRO"));
        assertFalse(ChordProHelper.esAcordeValido("Solo"));
        assertFalse(ChordProHelper.esAcordeValido("x2"));
        assertFalse(ChordProHelper.esAcordeValido("2 veces"));
        assertFalse(ChordProHelper.esAcordeValido(""));
        assertFalse(ChordProHelper.esAcordeValido(null));
    }

    @Test
    public void esChordPro_distingueDelFormatoClasico() {
        assertFalse(ChordProHelper.esChordPro("'DO' Alabad 'SOL' al Señor\n[CORO] (2 veces)"));
        assertFalse(ChordProHelper.esChordPro("INTRO: [x2] 'LAm' 'FA'"));
        assertTrue(ChordProHelper.esChordPro("[DO]Alabad al Se[SOL]ñor"));
        assertTrue(ChordProHelper.esChordPro("[G]Amazing [G/B]grace [C]how sweet"));
        assertTrue(ChordProHelper.esChordPro("{soc}\nAlabad al Señor\n{eoc}"));
    }

    @Test
    public void transponerTexto_conservaNotacionDirectivasYKey() {
        String latino = "{key: DO}\n[CORO]\n[DO]Alabad al Se[SOL#m]ñor [FA/LA]";
        String esperadoLatino = "{key: DO#}\n[CORO]\n[DO#]Alabad al Se[LAm]ñor [FA#/SIb]";
        assertEquals(esperadoLatino, TransportadorTonos.transponerTexto(latino, true));

        String americano = "{key: G}\n[G]Amazing [Em7]grace [C/G] [D]";
        String esperadoAmericano = "{key: A}\n[A]Amazing [F#m7]grace [D/A] [E]";
        assertEquals(esperadoAmericano, TransportadorTonos.transponerEntreTonos(americano, "G", "A"));

        // Bajar medio tono desde DO -> SI, y título latino
        assertEquals("[Si]Hola [Do]", TransportadorTonos.transponerTexto("[Do]Hola [Do#]", false));
    }

    @Test
    public void parse_manejaDirectivasCoroYSegmentos() {
        String texto = "{title: Demo}\n{c: Suave}\n[DO]Ala[SOL]bad\n\n{soc}\n[LAm]Gloria\n{eoc}";
        List<ChordProHelper.Linea> lineas = ChordProHelper.parse(texto);

        assertEquals(5, lineas.size());
        assertEquals(ChordProHelper.TipoLinea.DIRECTIVA, lineas.get(0).tipo);
        assertEquals("Suave", lineas.get(0).directiva);
        assertFalse(lineas.get(0).enCoro);

        assertEquals(ChordProHelper.TipoLinea.LETRA, lineas.get(1).tipo);
        assertEquals(2, lineas.get(1).segmentos.size());
        assertEquals("DO", lineas.get(1).segmentos.get(0).acorde);
        assertEquals("Ala", lineas.get(1).segmentos.get(0).texto);
        assertEquals("SOL", lineas.get(1).segmentos.get(1).acorde);
        assertEquals("bad", lineas.get(1).segmentos.get(1).texto);

        assertEquals(ChordProHelper.TipoLinea.VACIA, lineas.get(2).tipo);

        assertEquals(ChordProHelper.TipoLinea.DIRECTIVA, lineas.get(3).tipo);
        assertEquals("CORO", lineas.get(3).directiva);
        assertTrue(lineas.get(3).enCoro);

        assertEquals(ChordProHelper.TipoLinea.LETRA, lineas.get(4).tipo);
        assertTrue(lineas.get(4).enCoro);
    }

    @Test
    public void quitarTonos_limpiaChordProSinRomperClasico() {
        String cp = "{title: X}\n{c: Intro}\n[DO] [SOL]\n[DO]Alabad al Se[SOL]ñor\n\n{soc}\n[LAm]Amén\n{eoc}";
        assertEquals("Intro\nAlabad al Señor\n\nCORO\nAmén", TransportadorTonos.quitarTonos(cp));
    }

    @Test
    public void convertirAChordPro_fusionaDosLineasYRespetaDirectivas() {
        String clasico = "INTRO: 'DO' 'SOL'\n'DO'    'SOL'\nAlabad al Señor\n[CORO]\n'LAm' 'FA'";
        String esperado = "INTRO: [DO] [SOL]\n[DO]Alabad[SOL] al Señor\n[CORO]\n[LAm] [FA]";
        assertEquals(esperado, ChordProHelper.convertirAChordPro(clasico));

        // Ya convertido no se altera
        assertEquals("[DO]Hola [SOL]mundo", ChordProHelper.convertirAChordPro("[DO]Hola [SOL]mundo"));
    }

    @Test
    public void renderizarDosLineas_evitaColisionDeAcordes() {
        List<ChordProHelper.Linea> lineas = ChordProHelper.parse("[DO]a[SOL]mor");
        List<ChordProHelper.ParDosLineas> pares = ChordProHelper.renderizarDosLineas(lineas.get(0), 72);
        assertEquals(1, pares.size());
        assertEquals("DO SOL", pares.get(0).acordes);
        assertEquals("a  mor", pares.get(0).letra);
    }

    @Test
    public void obtenerPrimerAcorde_yTransponerTonoSimpleAmericano() {
        assertEquals("G/B", TransportadorTonos.obtenerPrimerAcorde("[CORO] [N.C.] [G/B]Hola [C]"));
        assertEquals("G#", TransportadorTonos.transponerTonoSimple("G", true));
        assertEquals("F#m7", TransportadorTonos.transponerTonoSimple("Gm7", false));
        assertEquals("N.C.", ChordProHelper.transponerAcorde("N.C.", 3));
        assertEquals("D(add9)", ChordProHelper.transponerAcorde("C(add9)", 2));
        assertEquals("A/C#", ChordProHelper.transponerAcorde("G/B", 2));
    }

    @Test
    public void extraerBaseYSufijo_soportaAcordesExtendidosYBajos() {
        assertEquals("G", TransportadorTonos.extraerBaseTono("G/B"));
        assertEquals("/B", TransportadorTonos.extraerSufijoTono("G/B"));
        assertEquals("C", TransportadorTonos.extraerBaseTono("Cmaj7"));
        assertEquals("maj7", TransportadorTonos.extraerSufijoTono("Cmaj7"));
        assertEquals("F#", TransportadorTonos.extraerBaseTono("F#m7b5"));
        assertEquals("m7b5", TransportadorTonos.extraerSufijoTono("F#m7b5"));
        assertEquals("D", TransportadorTonos.extraerBaseTono("D(add9)"));
        assertTrue(ChordProHelper.esNotacionAmericana("G/B"));
        assertFalse(ChordProHelper.esNotacionAmericana("SOL/SI"));
        assertEquals("[A/C#]Hola", TransportadorTonos.transponerEntreTonos("[G/B]Hola", "G/B", "A"));
    }
}
