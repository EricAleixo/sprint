package org.aleixo.cli;

import org.aleixo.cli.command.GreetCommand;
import org.aleixo.cli.command.GenerateCommand;
import org.aleixo.cli.command.InfoCommand;
import org.aleixo.cli.command.InitCommand;
import org.aleixo.cli.command.JpaInitCommand;
import org.aleixo.cli.command.NewCommand;
import picocli.CommandLine.Command;

/** Comando raiz: `Sprint`. Registra os subcomandos disponíveis. */
@Command(
        name = "sprint",
        mixinStandardHelpOptions = true,
        version = "sprint 1.0",
        description = "CLI sprint.",
        subcommands = {
                GreetCommand.class,
                InfoCommand.class,
                NewCommand.class,
                InitCommand.class,
                JpaInitCommand.class,
                GenerateCommand.class
        }
)
public class SprintCommand implements Runnable {

    @Override
    public void run() {
        // Sem subcomando: mostra a ajuda.
        new picocli.CommandLine(this).usage(System.out);
    }
}
