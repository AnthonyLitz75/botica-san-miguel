package com.farmacia.estructuras;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Optional;

/** Pila LIFO acotada para acciones inversas de una preparación todavía no confirmada. */
public final class PilaDeshacer<T> {
    public static final int CAPACIDAD_MAXIMA_DEFECTO = 50;

    private final ArrayDeque<T> elementos = new ArrayDeque<>();
    private final int capacidadMaxima;

    public PilaDeshacer() {
        this(CAPACIDAD_MAXIMA_DEFECTO);
    }

    public PilaDeshacer(int capacidadMaxima) {
        if (capacidadMaxima < 1) {
            throw new IllegalArgumentException("La capacidad máxima de la pila debe ser mayor que cero");
        }
        this.capacidadMaxima = capacidadMaxima;
    }

    public void apilar(T elemento) {
        Objects.requireNonNull(elemento, "El elemento de historial es obligatorio");
        if (elementos.size() >= capacidadMaxima) {
            elementos.removeLast();
        }
        elementos.push(elemento);
    }

    public Optional<T> desapilar() {
        return elementos.isEmpty() ? Optional.empty() : Optional.of(elementos.pop());
    }

    public boolean estaVacia() {
        return elementos.isEmpty();
    }

    public int cantidad() {
        return elementos.size();
    }

    public void limpiar() {
        elementos.clear();
    }
}
