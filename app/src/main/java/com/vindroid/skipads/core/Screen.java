package com.vindroid.skipads.core;

public interface Screen<N> {
    N find(Matcher m);

    boolean click(N node);

    boolean back();
}
