package br.edu.tcc.atividades.security;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/**
 * Gera a senha provisória do aluno cadastrado pela coordenação: 12 caracteres alfanuméricos, com ao menos
 * uma letra e um número (mesma regra da troca de senha) e sem os caracteres ambíguos 0, O, o, 1, l e I.
 */
@Component
public class GeradorSenhaProvisoria {

    static final int TAMANHO = 12;
    static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz";
    static final String NUMEROS = "23456789";
    private static final String ALFABETO = LETRAS + NUMEROS;

    private final SecureRandom random = new SecureRandom();

    public String gerar() {
        char[] senha = new char[TAMANHO];
        senha[0] = sortear(LETRAS);
        senha[1] = sortear(NUMEROS);
        for (int i = 2; i < TAMANHO; i++) {
            senha[i] = sortear(ALFABETO);
        }
        embaralhar(senha);
        return new String(senha);
    }

    private char sortear(String caracteres) {
        return caracteres.charAt(random.nextInt(caracteres.length()));
    }

    private void embaralhar(char[] senha) {
        for (int i = senha.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char temporario = senha[i];
            senha[i] = senha[j];
            senha[j] = temporario;
        }
    }
}
