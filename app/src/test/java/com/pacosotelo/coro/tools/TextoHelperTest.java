package com.pacosotelo.coro.tools;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TextoHelperTest {

    @Test
    public void quitaDiacriticos_manejaNulosYAcentos() {
        assertEquals("", TextoHelper.quitaDiacriticos(null));
        assertEquals("", TextoHelper.quitaDiacriticos(""));
        assertEquals("Cancion Espiritu Santo", TextoHelper.quitaDiacriticos("Canción Espíritu Santo"));
    }

    @Test
    public void normalizarBusqueda_trimMinusculasYSinAcentos() {
        assertEquals("", TextoHelper.normalizarBusqueda(null));
        assertEquals("maria madre de dios", TextoHelper.normalizarBusqueda("  María Madre de Díos  "));
    }
}
