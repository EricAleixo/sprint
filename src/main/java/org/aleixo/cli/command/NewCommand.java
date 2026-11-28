package org.aleixo.cli.command;

import picocli.CommandLine;
import picocli.CommandLine.Command;

/** `sprint new` — cria projetos novos. */
@Command(
        name = "new",
        mixinStandardHelpOptions = true,
        description = "Cria um projeto novo.",
        subcommands = {SpringNewCommand.class}
)
public class NewCommand implements Runnable {

    @Override
    public void run() {
        new CommandLine(this).usage(System.out);
    }
}
