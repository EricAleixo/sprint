package org.aleixo.spring;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Descompacta o zip do start.spring.io no diretório de destino. */
public final class ProjectExtractor {
    private ProjectExtractor() {}

    public static int extract(byte[] zip, Path target) throws IOException {
        Path root = target.toAbsolutePath().normalize();
        Files.createDirectories(root);
        int files = 0;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                Path out = root.resolve(entry.getName()).normalize();
                if (!out.startsWith(root)) {
                    throw new IOException("Entrada suspeita no zip: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                    continue;
                }
                Files.createDirectories(out.getParent());
                Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                files++;
                String file = out.getFileName().toString();
                if (file.equals("mvnw") || file.equals("gradlew")) {
                    out.toFile().setExecutable(true, false); // o zip não preserva o bit de execução
                }
            }
        }
        return files;
    }
}
