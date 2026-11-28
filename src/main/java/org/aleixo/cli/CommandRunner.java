package org.aleixo.cli;

import org.aleixo.ui.Personality;
import org.aleixo.ui.Ui;

import java.io.IOException;

/** Casca comum dos comandos: abre o terminal e traduz erros em mensagens amigáveis + exit codes. */
public final class CommandRunner {
    private CommandRunner() {}

    @FunctionalInterface
    public interface Task {
        int run(Ui ui) throws Exception;
    }

    public static int run(Task task) {
        try (Ui ui = new Ui()) {
            try {
                return task.run(ui);
            } catch (Ui.Cancelled e) {
                ui.println();
                ui.say(Personality.cancelled());
                return 130;
            } catch (UsageException e) {
                ui.error(e.getMessage());
                return 2;
            } catch (IOException e) {
                ui.error("Tropecei num erro de I/O: " + e.getMessage());
                return 1;
            } catch (Exception e) {
                ui.error("Algo deu errado: " + e);
                return 1;
            }
        }
    }
}
