package org.aleixo.cli.command;

import org.aleixo.service.GreetingService;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.util.concurrent.Callable;

/** `sprint greet <nome> [--upper]` */
@Command(name = "greet", mixinStandardHelpOptions = true, description = "Exibe uma saudação.")
public class GreetCommand implements Callable<Integer> {

    @Parameters(index = "0", description = "Nome a ser saudado.")
    private String name;

    @Option(names = {"-u", "--upper"}, description = "Saída em maiúsculas.")
    private boolean upper;

    private final GreetingService service = new GreetingService();

    @Override
    public Integer call() {
        System.out.println(service.greet(name, upper));
        return 0;
    }
}
