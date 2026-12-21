package br.com.alysson.fitlauncher;

import java.util.HashMap;
import java.util.Map;

/**
 * Descrições curtas em pt-BR de códigos de falha OBD2 comuns (P0xxx
 * genéricos). Código fora da lista NÃO ganha diagnóstico inventado:
 * a UI mostra o código e pede para anotar e verificar. Descrição é
 * pista de onde olhar, não laudo — quem confirma é o mecânico.
 */
public final class DtcDescriptions {

    private static final Map<String, String> MAP = new HashMap<>();

    static {
        // Mistura / combustível
        put("P0171", "Mistura pobre (banco 1) — ar demais ou combustível de menos");
        put("P0172", "Mistura rica (banco 1) — combustível demais");
        put("P0174", "Mistura pobre (banco 2)");
        put("P0175", "Mistura rica (banco 2)");
        put("P0190", "Sensor de pressão do combustível — circuito");
        put("P0200", "Circuito dos injetores");
        put("P0201", "Injetor do cilindro 1 — circuito");
        put("P0202", "Injetor do cilindro 2 — circuito");
        put("P0203", "Injetor do cilindro 3 — circuito");
        put("P0204", "Injetor do cilindro 4 — circuito");
        // Falha de ignição / combustão
        put("P0300", "Falha de combustão aleatória em vários cilindros");
        put("P0301", "Falha de combustão no cilindro 1");
        put("P0302", "Falha de combustão no cilindro 2");
        put("P0303", "Falha de combustão no cilindro 3");
        put("P0304", "Falha de combustão no cilindro 4");
        put("P0325", "Sensor de detonação (knock) — circuito");
        put("P0335", "Sensor de rotação do virabrequim — circuito");
        put("P0340", "Sensor de fase do comando de válvulas — circuito");
        put("P0351", "Bobina de ignição A — circuito");
        put("P0352", "Bobina de ignição B — circuito");
        put("P0353", "Bobina de ignição C — circuito");
        put("P0354", "Bobina de ignição D — circuito");
        // Sensores de ar / temperatura / pressão
        put("P0100", "Sensor de fluxo de ar (MAF) — circuito");
        put("P0101", "Sensor MAF — leitura fora do esperado");
        put("P0102", "Sensor MAF — sinal baixo");
        put("P0103", "Sensor MAF — sinal alto");
        put("P0105", "Sensor de pressão do coletor (MAP) — circuito");
        put("P0106", "Sensor MAP — leitura fora do esperado");
        put("P0107", "Sensor MAP — sinal baixo");
        put("P0108", "Sensor MAP — sinal alto");
        put("P0110", "Sensor de temperatura do ar de admissão — circuito");
        put("P0112", "Temperatura de admissão — sinal baixo");
        put("P0113", "Temperatura de admissão — sinal alto");
        put("P0115", "Sensor de temperatura do motor — circuito");
        put("P0116", "Temperatura do motor — leitura fora do esperado");
        put("P0117", "Temperatura do motor — sinal baixo");
        put("P0118", "Temperatura do motor — sinal alto");
        put("P0125", "Motor demorando para atingir temperatura de trabalho");
        put("P0128", "Temperatura do motor abaixo do esperado (termostato?)");
        // Acelerador / borboleta
        put("P0120", "Sensor da borboleta (TPS) — circuito");
        put("P0121", "Sensor da borboleta — leitura fora do esperado");
        put("P0122", "Sensor da borboleta — sinal baixo");
        put("P0123", "Sensor da borboleta — sinal alto");
        put("P0220", "Sensor da borboleta B — circuito");
        put("P2135", "Sensores da borboleta divergindo entre si");
        // Sonda lambda / catalisador
        put("P0130", "Sonda lambda banco 1 sensor 1 — circuito");
        put("P0131", "Sonda lambda banco 1 sensor 1 — tensão baixa");
        put("P0132", "Sonda lambda banco 1 sensor 1 — tensão alta");
        put("P0133", "Sonda lambda banco 1 sensor 1 — resposta lenta");
        put("P0135", "Aquecedor da sonda lambda banco 1 sensor 1");
        put("P0136", "Sonda lambda banco 1 sensor 2 — circuito");
        put("P0141", "Aquecedor da sonda lambda banco 1 sensor 2");
        put("P0420", "Eficiência do catalisador abaixo do esperado (banco 1)");
        put("P0430", "Eficiência do catalisador abaixo do esperado (banco 2)");
        // Evaporativo (tanque)
        put("P0440", "Sistema evaporativo (EVAP) — falha geral");
        put("P0442", "Vazamento pequeno no sistema evaporativo (tampa do tanque?)");
        put("P0446", "Controle de ventilação do sistema evaporativo");
        put("P0455", "Vazamento grande no sistema evaporativo");
        put("P0456", "Vazamento bem pequeno no sistema evaporativo");
        // EGR / marcha lenta
        put("P0400", "Recirculação de gases (EGR) — fluxo");
        put("P0401", "EGR — fluxo insuficiente");
        put("P0402", "EGR — fluxo excessivo");
        put("P0505", "Controle da marcha lenta");
        put("P0506", "Marcha lenta abaixo do esperado");
        put("P0507", "Marcha lenta acima do esperado");
        // Velocidade / elétrica
        put("P0500", "Sensor de velocidade do veículo — circuito");
        put("P0560", "Tensão do sistema — leitura fora do esperado");
        put("P0562", "Tensão do sistema baixa");
        put("P0563", "Tensão do sistema alta");
        put("P0600", "Falha de comunicação interna da ECU");
        put("P0606", "Processador da ECU — falha interna");
        put("P0700", "Falha registrada no módulo do câmbio");
        put("P0715", "Sensor de rotação da turbina/entrada do câmbio");
        put("P0720", "Sensor de velocidade de saída do câmbio");
        put("P0730", "Relação de marcha incorreta no câmbio");
        // Ar-condicionado / ventoinha
        put("P0480", "Ventoinha do radiador 1 — circuito de controle");
        put("P0481", "Ventoinha do radiador 2 — circuito de controle");
        put("P0530", "Sensor de pressão do ar-condicionado — circuito");
    }

    private static void put(String code, String description) {
        MAP.put(code, description);
    }

    private DtcDescriptions() {}

    /** Descrição curta ou null se o código não está no dicionário local. */
    public static String describe(String code) {
        if (code == null) return null;
        return MAP.get(code.trim().toUpperCase(java.util.Locale.US));
    }
}
