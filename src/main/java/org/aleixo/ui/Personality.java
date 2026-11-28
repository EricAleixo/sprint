package org.aleixo.ui;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** A voz do Sprint: animado, direto e um pouco convencido. */
public final class Personality {
    private Personality() {}

    private static final String[] BANNER = {
            " ____             _       _   ",
            "/ ___| _ __  _ __(_)_ __ | |_ ",
            "\\___ \\| '_ \\| '__| | '_ \\| __|",
            " ___) | |_) | |  | | | | | |_ ",
            "|____/| .__/|_|  |_|_| |_|\\__|",
            "      |_|                     "
    };
    private static final int[] GRADIENT = {45, 44, 43, 78, 114, 120};

    public static void banner(Ui ui) {
        ui.println();
        for (int i = 0; i < BANNER.length; i++) {
            ui.println("  " + Ansi.color256(GRADIENT[i], BANNER[i]));
        }
        ui.println(Ansi.dim("  do zero ao Spring Boot na velocidade de um sprint ⚡"));
        ui.println();
    }

    public static String pick(List<String> options) {
        return options.get(ThreadLocalRandom.current().nextInt(options.size()));
    }

    public static String greeting() {
        return pick(List.of(
                "E aí! Eu sou o Sprint. Bora montar um projeto Spring antes do café esfriar? ☕",
                "Largada liberada! Eu cuido do projeto, você cuida das ideias. 🏁",
                "Opa, mais um projeto Spring! Calça o tênis que eu já tô aquecido. 👟"));
    }

    public static String depsComment(int count) {
        if (count == 0) {
            return "Sem dependências? Minimalista! Gosto do estilo. Dá pra adicionar depois no build.";
        }
        if (count <= 3) {
            return pick(List.of(
                    "Time enxuto, corrida leve. Boa escolha!",
                    "Pouca bagagem, muita velocidade. Aprovado! ✅"));
        }
        if (count <= 8) {
            return pick(List.of(
                    "Esse time tá bonito! Já dá pra ganhar campeonato.",
                    "Boa seleção! Só não vale esquecer de configurar tudo depois. 😉"));
        }
        return "Eita, quanta bagagem! Eu levo tudo, mas o startup vai sentir o peso. 🎒";
    }

    public static String downloading() {
        return pick(List.of(
                "Buscando seu projeto fresquinho no start.spring.io",
                "Pedindo pro start.spring.io montar tudo pra você",
                "Aquecendo os motores e baixando o projeto"));
    }

    public static String finish(String name, long millis) {
        return "🏁 Linha de chegada! '" + name + "' ficou pronto em "
                + String.format("%.1fs", millis / 1000.0) + ".";
    }

    public static String working(String kind, String name) {
        return switch (kind) {
            case "scaffold" -> pick(List.of("Hora do scaffold de " + name + "! Segura que lá vem CRUD completo. 🚀",
                    "Montando o " + name + " inteirinho, do banco ao endpoint. 🏗️"));
            case "migration" -> "Preparando a migration '" + name + "'. Banco de dados, aí vamos nós. 🗄️";
            case "exception" -> "Criando uma exception pra " + name + ". Que os bugs sejam raros! 🐛";
            default -> pick(List.of("Mãos à obra: " + kind + " " + name + "! 🛠️", "Gerando " + kind + " " + name + " num piscar de olhos. ⚡"));
        };
    }

    public static String generated(String kind, String name, int files) {
        String plural = files == 1 ? "arquivo novo" : "arquivos novos";
        return switch (kind) {
            case "scaffold" -> "Pronto! " + files + " " + plural + ". Suba a aplicação e teste o CRUD de " + name + " 🏁";
            default -> pick(List.of("Feito! " + files + " " + plural + " na pista. 🏁", "Pronto, chefe! " + files + " " + plural + ". ✅"));
        };
    }

    public static String cancelled() {
        return pick(List.of(
                "Tudo bem, desisti da corrida por hoje. Quando quiser, é só me chamar! 👋",
                "Corrida cancelada. Nada foi criado, pode ficar tranquilo. 🛑"));
    }
}
