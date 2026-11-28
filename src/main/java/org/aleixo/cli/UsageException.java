package org.aleixo.cli;

/** Erro de uso (flag inválida, pré-requisito faltando...). Vira mensagem amigável + exit code 2. */
public class UsageException extends RuntimeException {
    public UsageException(String message) {
        super(message);
    }
}
