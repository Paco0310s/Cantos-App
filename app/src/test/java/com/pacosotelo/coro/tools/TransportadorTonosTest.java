package com.pacosotelo.coro.tools;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class TransportadorTonosTest {

    @Test
    public void transponerTexto_subirYBajarMedioTono() {
        assertEquals("'DO#' Alabad 'SOL#' al Señor 'LAm'",
                TransportadorTonos.transponerTexto("'DO' Alabad 'SOL' al Señor 'SOL#m'", true));
        assertEquals("'SI' Alabad 'FA#' al Señor 'SOLm'",
                TransportadorTonos.transponerTexto("'DO' Alabad 'SOL' al Señor 'SOL#m'", false));
    }

    @Test
    public void transponerEntreTonos_incluyeEnarmonicos() {
        assertEquals("'RE' hola 'LA'", TransportadorTonos.transponerEntreTonos("'DO' hola 'SOL'", "DO", "RE"));
        assertEquals("'RE' hola", TransportadorTonos.transponerEntreTonos("'REb' hola", "REb", "RE"));
        assertEquals("'DO' hola", TransportadorTonos.transponerEntreTonos("'DO' hola", "DO", "DO"));
    }

    @Test
    public void extraerBaseYSufijo_soportaSufijosCompuestos() {
        assertEquals("DO", TransportadorTonos.extraerBaseTono("DOm7"));
        assertEquals("m7", TransportadorTonos.extraerSufijoTono("DOm7"));
        assertEquals("SOL#", TransportadorTonos.extraerBaseTono("SOL#m"));
        assertEquals("m", TransportadorTonos.extraerSufijoTono("SOL#m"));
        assertEquals("MIb", TransportadorTonos.extraerBaseTono("MIb"));
        assertEquals("", TransportadorTonos.extraerSufijoTono("MIb"));
    }

    @Test
    public void obtenerPrimerAcorde_encuentraYValida() {
        assertEquals("SOLm7", TransportadorTonos.obtenerPrimerAcorde("INTRO 'noacorde' 'SOLm7' 'DO'"));
        assertNull(TransportadorTonos.obtenerPrimerAcorde("Solo texto sin acordes"));
        assertNull(TransportadorTonos.obtenerPrimerAcorde(null));
    }

    @Test
    public void quitarTonos_eliminaAcordesYLineasVacias() {
        String entrada = "'DO'   'SOL'\nHola Señor\n'LAm'\nAmén";
        assertEquals("Hola Señor\nAmén", TransportadorTonos.quitarTonos(entrada));
    }

    @Test
    public void alternarComillas_quitaYAgrega() {
        assertEquals("DO SOL", TransportadorTonos.alternarComillas("'DO' 'SOL'"));
        assertEquals("'DO' 'SOLm'", TransportadorTonos.alternarComillas("DO SOLm"));
    }
}
