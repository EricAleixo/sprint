package org.aleixo.generate;

import org.aleixo.ui.Ansi;
import org.aleixo.ui.Ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Escreve arquivos e narra o que fez, no estilo Rails (`create  caminho`). */
public final class Output {
    private final Ui ui;
    private final Path root;
    private final boolean force;
    private final boolean dryRun;
    private int created;
    private int skipped;

    public Output(Ui ui, Path root, boolean force, boolean dryRun) {
        this.ui = ui;
        this.root = root;
        this.force = force;
        this.dryRun = dryRun;
    }

    /** Escreve o arquivo. Retorna true se escreveu (ou escreveria, no dry-run). */
    public boolean write(Path file, String content) throws IOException {
        return write(file, content, false);
    }

    /** {@code shared}: arquivo compartilhado (ex.: handler global); se existir, fica quieto em vez de avisar "skip". */
    public boolean write(Path file, String content, boolean shared) throws IOException {
        String rel = root.relativize(file).toString();
        boolean exists = Files.exists(file);
        if (exists && !force) {
            if (shared) {
                ui.println("  " + Ansi.dim(String.format("%-10s", "existe")) + Ansi.dim(rel));
            } else {
                ui.println("  " + Ansi.yellow(String.format("%-10s", "skip")) + rel + Ansi.dim("  (já existe — use --force)"));
                skipped++;
            }
            return false;
        }
        String label = exists ? "overwrite" : "create";
        if (!dryRun) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content);
        }
        ui.println("  " + (exists ? Ansi.magenta(String.format("%-10s", label)) : Ansi.green(String.format("%-10s", label))) + rel);
        created++;
        return true;
    }

    public int created() {
        return created;
    }

    public int skipped() {
        return skipped;
    }

    public boolean dryRun() {
        return dryRun;
    }
}
