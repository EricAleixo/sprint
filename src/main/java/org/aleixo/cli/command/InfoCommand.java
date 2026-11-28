package org.aleixo.cli.command;

import org.aleixo.util.Console;
import picocli.CommandLine.Command;

import java.util.concurrent.Callable;

/** `sprint info` — mostra informações do ambiente. */
@Command(name = "info", mixinStandardHelpOptions = true, description = "Mostra informações do ambiente.")
public class InfoCommand implements Callable<Integer> {

    @Override
    public Integer call() {
        Console.line("java", System.getProperty("java.version"));
        Console.line("os", System.getProperty("os.name"));
        Console.line("dir", System.getProperty("user.dir"));
        return 0;
    }
}
