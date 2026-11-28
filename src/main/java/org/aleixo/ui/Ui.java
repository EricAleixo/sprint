package org.aleixo.ui;

import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.MaskingCallback;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Attributes;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.NonBlockingReader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Toda a interação com o terminal: perguntas, menus de seleção, multi-seleção com filtro e spinner.
 * Em terminal real usa modo "raw" (setas, espaço, digitação). Sem TTY (pipe, CI) cai para um modo
 * de texto simples, assim o Sprint continua utilizável em scripts.
 */
public final class Ui implements AutoCloseable {

    /** Usuário desistiu (Ctrl-C / fim da entrada). */
    public static final class Cancelled extends RuntimeException {
        public Cancelled() {
            super("cancelado", null, false, false);
        }
    }

    /** Uma opção de menu. {@code key} é o texto digitável no modo simples. */
    public record Option<T>(T value, String key, String label, String hint, String group) {
        public static <T> Option<T> of(T value, String key, String label, String hint) {
            return new Option<>(value, key, label, hint, "");
        }
    }

    private enum K { UP, DOWN, PGUP, PGDN, HOME, END, ENTER, SPACE, BACKSPACE, ESC, CTRL_C, EOF, CHAR, IGNORE }

    private record Key(K type, int ch) {}

    private static final String[] SPINNER = {"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};

    private final Terminal terminal;
    private final boolean tty;
    private final PrintWriter out;
    private final BufferedReader plainIn;
    private LineReader lineReader;

    public Ui() {
        Logger.getLogger("org.jline").setLevel(Level.OFF);
        try {
            this.terminal = TerminalBuilder.builder().system(true).dumb(true).build();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String type = terminal.getType();
        this.tty = type != null && !type.startsWith("dumb");
        Ansi.enable(tty && System.getenv("NO_COLOR") == null);
        if (tty) {
            this.out = terminal.writer();
            this.plainIn = null;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                out.print("\033[?25h");
                out.flush();
            }));
        } else {
            this.out = new PrintWriter(new OutputStreamWriter(System.out, System.out.charset()), true);
            this.plainIn = new BufferedReader(new InputStreamReader(System.in, java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    public boolean isInteractive() {
        return tty;
    }

    // ------------------------------------------------------------------ saída simples

    public void println(String s) {
        out.println(s);
        out.flush();
    }

    public void println() {
        println("");
    }

    /** Fala do Sprint. */
    public void say(String msg) {
        println(Ansi.magenta(Ansi.bold("🏃 sprint")) + Ansi.dim(" ›") + " " + msg);
    }

    public void error(String msg) {
        println(Ansi.red("✖ ") + msg);
    }

    // ------------------------------------------------------------------ perguntas de texto

    public String ask(String question, String def, Predicate<String> valid, String errorMsg) {
        while (true) {
            String answer;
            if (tty) {
                String prompt = Ansi.cyan("? ") + Ansi.bold(question) + Ansi.dim(" › ");
                try {
                    answer = lineReader().readLine(prompt, null, (MaskingCallback) null, def == null ? "" : def);
                } catch (UserInterruptException | EndOfFileException e) {
                    throw new Cancelled();
                }
            } else {
                out.print("? " + question + (def != null ? " [" + def + "]" : "") + ": ");
                out.flush();
                answer = plainLine();
                if (answer.isBlank() && def != null) answer = def;
            }
            answer = answer.strip();
            if (valid.test(answer)) {
                return answer;
            }
            println(Ansi.red("  ✖ " + errorMsg));
        }
    }

    private LineReader lineReader() {
        if (lineReader == null) {
            lineReader = LineReaderBuilder.builder().terminal(terminal).build();
        }
        return lineReader;
    }

    private String plainLine() {
        try {
            String line = plainIn.readLine();
            if (line == null) throw new Cancelled();
            return line;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ seleção única

    public <T> T select(String question, List<Option<T>> options, int defaultIndex) {
        if (!tty) return plainSelect(question, options, defaultIndex);

        int cur = defaultIndex;
        int n = options.size();
        Painter painter = new Painter();
        Attributes saved = rawMode();
        try {
            while (true) {
                List<String> lines = new ArrayList<>();
                lines.add(Ansi.cyan("? ") + Ansi.bold(question));
                int width = width();
                int labelW = options.stream().mapToInt(o -> o.label().length()).max().orElse(0);
                for (int i = 0; i < n; i++) {
                    Option<T> o = options.get(i);
                    boolean on = i == cur;
                    String label = pad(o.label(), labelW);
                    String hint = o.hint() == null ? "" : fit(o.hint(), Math.max(0, width - labelW - 8));
                    String line = (on ? Ansi.cyan("  ❯ " + label) : "    " + label) + (hint.isEmpty() ? "" : "  " + Ansi.dim(hint));
                    lines.add(on ? Ansi.bold(line) : line);
                }
                lines.add(Ansi.dim("  ↑↓ navegar · enter escolher"));
                painter.paint(lines);

                Key k = readKey();
                switch (k.type) {
                    case UP -> cur = (cur - 1 + n) % n;
                    case DOWN -> cur = (cur + 1) % n;
                    case HOME -> cur = 0;
                    case END -> cur = n - 1;
                    case ENTER -> {
                        painter.clear();
                        println(Ansi.green("✔ ") + Ansi.bold(question) + Ansi.dim(" › ") + Ansi.cyan(options.get(cur).label()));
                        return options.get(cur).value();
                    }
                    case CTRL_C, EOF -> {
                        painter.clear();
                        throw new Cancelled();
                    }
                    default -> { }
                }
            }
        } finally {
            restore(saved);
        }
    }

    public boolean confirm(String question, boolean def) {
        List<Option<Boolean>> opts = List.of(
                Option.of(true, "s", "Sim", null),
                Option.of(false, "n", "Não", null));
        return select(question, opts, def ? 0 : 1);
    }

    private <T> T plainSelect(String question, List<Option<T>> options, int def) {
        out.println("? " + question);
        for (int i = 0; i < options.size(); i++) {
            out.println("  " + (i + 1) + ") " + options.get(i).label());
        }
        while (true) {
            out.print("  escolha [" + (def + 1) + "]: ");
            out.flush();
            String s = plainLine().strip();
            if (s.isEmpty()) return options.get(def).value();
            try {
                int i = Integer.parseInt(s) - 1;
                if (i >= 0 && i < options.size()) return options.get(i).value();
            } catch (NumberFormatException ignored) {
                for (Option<T> o : options) {
                    if (o.key().equalsIgnoreCase(s) || o.label().equalsIgnoreCase(s)) return o.value();
                }
            }
            out.println("  ✖ opção inválida");
        }
    }

    // ------------------------------------------------------------------ multi-seleção com filtro

    public <T> List<T> multiSelect(String question, List<Option<T>> options, Set<T> preselected) {
        if (!tty) return plainMultiSelect(question, options, preselected);

        Set<T> chosen = new LinkedHashSet<>(preselected);
        StringBuilder filter = new StringBuilder();
        List<Option<T>> view = new ArrayList<>(options);
        int cur = 0, off = 0;
        int win = Math.max(5, Math.min(12, terminal.getHeight() - 8));
        Painter painter = new Painter();
        Attributes saved = rawMode();
        try {
            while (true) {
                if (cur < off) off = cur;
                if (cur >= off + win) off = cur - win + 1;
                painter.paint(multiLines(question, options, view, chosen, filter.toString(), cur, off, win));

                Key k = readKey();
                boolean refilter = false;
                switch (k.type) {
                    case UP -> cur = view.isEmpty() ? 0 : (cur - 1 + view.size()) % view.size();
                    case DOWN -> cur = view.isEmpty() ? 0 : (cur + 1) % view.size();
                    case PGUP -> cur = Math.max(0, cur - win);
                    case PGDN -> cur = Math.min(Math.max(0, view.size() - 1), cur + win);
                    case HOME -> cur = 0;
                    case END -> cur = Math.max(0, view.size() - 1);
                    case SPACE -> {
                        if (!view.isEmpty()) {
                            T v = view.get(cur).value();
                            if (!chosen.remove(v)) chosen.add(v);
                        }
                    }
                    case CHAR -> { filter.append((char) k.ch); refilter = true; }
                    case BACKSPACE -> {
                        if (!filter.isEmpty()) { filter.setLength(filter.length() - 1); refilter = true; }
                    }
                    case ESC -> {
                        if (!filter.isEmpty()) { filter.setLength(0); refilter = true; }
                    }
                    case ENTER -> {
                        painter.clear();
                        List<T> result = new ArrayList<>();
                        List<String> names = new ArrayList<>();
                        for (Option<T> o : options) {
                            if (chosen.contains(o.value())) { result.add(o.value()); names.add(o.label()); }
                        }
                        println(Ansi.green("✔ ") + Ansi.bold(question) + Ansi.dim(" › ")
                                + (names.isEmpty() ? Ansi.dim("nenhuma") : Ansi.cyan(fit(String.join(", ", names), Math.max(20, width() - question.length() - 8)))));
                        return result;
                    }
                    case CTRL_C, EOF -> {
                        painter.clear();
                        throw new Cancelled();
                    }
                    default -> { }
                }
                if (refilter) {
                    String f = filter.toString().toLowerCase(Locale.ROOT);
                    view = new ArrayList<>();
                    for (Option<T> o : options) {
                        String hay = (o.label() + " " + o.key() + " " + o.group()).toLowerCase(Locale.ROOT);
                        if (hay.contains(f)) view.add(o);
                    }
                    cur = 0;
                    off = 0;
                }
            }
        } finally {
            restore(saved);
        }
    }

    private <T> List<String> multiLines(String question, List<Option<T>> all, List<Option<T>> view, Set<T> chosen,
                                        String filter, int cur, int off, int win) {
        int width = width();
        List<String> lines = new ArrayList<>();
        lines.add(Ansi.cyan("? ") + Ansi.bold(question));
        lines.add("  " + Ansi.dim("filtro › ") + filter + Ansi.dim(filter.isEmpty() ? "digite para buscar…" : "▏"));

        int labelW = Math.min(30, view.stream().mapToInt(o -> o.label().length()).max().orElse(0));
        for (int row = 0; row < win; row++) {
            int i = off + row;
            if (i >= view.size()) {
                lines.add(view.isEmpty() && row == 0 ? Ansi.dim("  (nada por aqui… tente outro termo)") : "");
                continue;
            }
            Option<T> o = view.get(i);
            boolean on = i == cur;
            boolean sel = chosen.contains(o.value());
            String label = pad(fit(o.label(), labelW), labelW);
            String meta = o.group().isEmpty() ? "" : o.group() + " · ";
            String hint = fit(meta + (o.hint() == null ? "" : o.hint()), Math.max(0, width - labelW - 10));
            String pointer = on ? Ansi.cyan("❯") : " ";
            String box = sel ? Ansi.green("◉") : Ansi.dim("◯");
            String text = on ? Ansi.bold(Ansi.cyan(label)) : (sel ? Ansi.green(label) : label);
            lines.add("  " + pointer + " " + box + " " + text + "  " + Ansi.dim(hint));
        }

        lines.add(Ansi.dim("  " + (view.isEmpty() ? 0 : cur + 1) + "/" + view.size()
                + (view.size() < all.size() ? " (filtrado de " + all.size() + ")" : "")));
        List<String> names = new ArrayList<>();
        for (Option<T> o : all) if (chosen.contains(o.value())) names.add(o.label());
        lines.add("  " + (names.isEmpty()
                ? Ansi.dim("nenhuma selecionada ainda")
                : Ansi.green("✔ " + names.size() + " no time: ") + fit(String.join(", ", names), Math.max(10, width - 20))));
        lines.add(Ansi.dim("  ↑↓ navegar · espaço marca/desmarca · enter confirma · esc limpa filtro"));
        return lines;
    }

    private <T> List<T> plainMultiSelect(String question, List<Option<T>> options, Set<T> preselected) {
        out.println("? " + question);
        String lastGroup = null;
        for (Option<T> o : options) {
            if (!o.group().equals(lastGroup)) {
                out.println("  [" + o.group() + "]");
                lastGroup = o.group();
            }
            out.println("    " + o.key() + " - " + o.label());
        }
        out.print("  ids separados por vírgula (Enter = nenhuma): ");
        out.flush();
        String line = plainLine().strip();
        Set<T> chosen = new LinkedHashSet<>(preselected);
        if (!line.isEmpty()) {
            for (String token : line.split(",")) {
                String t = token.strip();
                for (Option<T> o : options) {
                    if (o.key().equalsIgnoreCase(t) || o.label().equalsIgnoreCase(t)) chosen.add(o.value());
                }
            }
        }
        List<T> result = new ArrayList<>();
        for (Option<T> o : options) if (chosen.contains(o.value())) result.add(o.value());
        return result;
    }

    // ------------------------------------------------------------------ spinner

    public <T> T spin(String message, Callable<T> task) throws Exception {
        if (!tty) {
            out.println("… " + message);
            return task.call();
        }
        Thread spinner = new Thread(() -> {
            int i = 0;
            while (!Thread.currentThread().isInterrupted()) {
                out.print("\r\033[2K" + Ansi.cyan(SPINNER[i++ % SPINNER.length]) + " " + message);
                out.flush();
                try {
                    Thread.sleep(80);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
        spinner.setDaemon(true);
        spinner.start();
        try {
            T result = task.call();
            stop(spinner);
            println("\r\033[2K" + Ansi.green("✔ ") + message);
            return result;
        } catch (Exception e) {
            stop(spinner);
            println("\r\033[2K" + Ansi.red("✖ ") + message);
            throw e;
        }
    }

    private static void stop(Thread t) {
        t.interrupt();
        try {
            t.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------ infraestrutura do terminal

    private Attributes rawMode() {
        Attributes saved = terminal.enterRawMode();
        Attributes cur = terminal.getAttributes();
        cur.setLocalFlag(Attributes.LocalFlag.ISIG, false); // Ctrl-C chega como tecla, para limpar a tela direito
        terminal.setAttributes(cur);
        out.print("\033[?25l");
        out.flush();
        return saved;
    }

    private void restore(Attributes saved) {
        out.print("\033[?25h");
        out.flush();
        terminal.setAttributes(saved);
    }

    private Key readKey() {
        try {
            NonBlockingReader r = terminal.reader();
            int c = r.read();
            if (c < 0) return new Key(K.EOF, 0);
            return switch (c) {
                case 3, 4 -> new Key(K.CTRL_C, c);
                case '\r', '\n' -> new Key(K.ENTER, c);
                case ' ' -> new Key(K.SPACE, c);
                case 127, 8 -> new Key(K.BACKSPACE, c);
                case 27 -> readEscape(r);
                default -> c >= 32 ? new Key(K.CHAR, c) : new Key(K.IGNORE, c);
            };
        } catch (IOException e) {
            return new Key(K.EOF, 0);
        }
    }

    private Key readEscape(NonBlockingReader r) throws IOException {
        int n = r.read(40);
        if (n < 0) return new Key(K.ESC, 27);
        if (n != '[' && n != 'O') return new Key(K.IGNORE, n);
        int m = r.read(40);
        return switch (m) {
            case 'A' -> new Key(K.UP, m);
            case 'B' -> new Key(K.DOWN, m);
            case 'H' -> new Key(K.HOME, m);
            case 'F' -> new Key(K.END, m);
            case '5' -> { r.read(40); yield new Key(K.PGUP, m); }
            case '6' -> { r.read(40); yield new Key(K.PGDN, m); }
            case '1', '7' -> { r.read(40); yield new Key(K.HOME, m); }
            case '4', '8' -> { r.read(40); yield new Key(K.END, m); }
            default -> new Key(K.IGNORE, m);
        };
    }

    private int width() {
        int w = terminal.getWidth();
        return w > 20 ? w - 1 : 79;
    }

    private static String fit(String s, int max) {
        if (max <= 0) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 1)) + "…";
    }

    private static String pad(String s, int w) {
        return s.length() >= w ? s : s + " ".repeat(w - s.length());
    }

    /** Redesenha um bloco de linhas de altura fixa no mesmo lugar. */
    private final class Painter {
        private int drawn;

        void paint(List<String> lines) {
            StringBuilder sb = new StringBuilder();
            if (drawn > 0) sb.append("\033[").append(drawn).append('A');
            for (String l : lines) sb.append("\r\033[2K").append(l).append('\n');
            out.print(sb);
            out.flush();
            drawn = lines.size();
        }

        void clear() {
            if (drawn == 0) return;
            StringBuilder sb = new StringBuilder("\033[").append(drawn).append('A');
            for (int i = 0; i < drawn; i++) sb.append("\r\033[2K\n");
            sb.append("\033[").append(drawn).append('A');
            out.print(sb);
            out.flush();
            drawn = 0;
        }
    }

    @Override
    public void close() {
        try {
            terminal.close();
        } catch (IOException ignored) {
            // nada a fazer
        }
    }
}
