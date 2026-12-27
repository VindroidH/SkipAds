package com.vindroid.skipads.core;

public interface Screen<N> {
    N find(Matcher m);

    boolean click(N node);

    boolean back();

    /** Padre del nodo, o null si es la raiz o no se conoce. */
    default N parent(N node) {
        return null;
    }

    /** Busca m dentro del subarbol de root (incluida la raiz). null si no hay. */
    default N findWithin(N root, Matcher m) {
        return null;
    }

    /** Libera un nodo obtenido con parent() que ya no se usa. */
    default void release(N node) {
    }
}
