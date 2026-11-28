package org.aleixo.service;

import org.aleixo.model.Greeting;

/** Regra de negócio, independente do picocli (fácil de testar). */
public class GreetingService {

    public String greet(String name, boolean upper) {
        String text = new Greeting(name).message();
        return upper ? text.toUpperCase() : text;
    }
}
