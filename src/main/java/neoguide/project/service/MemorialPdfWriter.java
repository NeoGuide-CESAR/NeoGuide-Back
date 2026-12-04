package neoguide.project.service;

import neoguide.project.service.pdf.CalculoMemorialPdfRenderer;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.MemorialDados;

/**
 * Ponto de entrada para geração do memorial técnico de cálculo de demanda em PDF (A4, OpenPDF).
 */
public final class MemorialPdfWriter {

    private MemorialPdfWriter() {
    }

    public static byte[] gerar(MemorialDados dados) {
        return CalculoMemorialPdfRenderer.render(dados);
    }
}
