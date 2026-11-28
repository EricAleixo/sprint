package org.aleixo.model;

public record Greeting(String name) {
    public String message() {
        return "Olá, " + name + "!";
    }
}
