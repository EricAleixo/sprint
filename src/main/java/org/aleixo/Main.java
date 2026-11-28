package org.aleixo;

import org.aleixo.cli.SprintCommand;
import picocli.CommandLine;

/** Ponto de entrada da CLI. Apenas monta o picocli e repassa o código de saída. */
public class Main {
    public static void main(String[] args) {
        int exitCode = new CommandLine(new SprintCommand()).execute(args);
        System.exit(exitCode);
    }
}
