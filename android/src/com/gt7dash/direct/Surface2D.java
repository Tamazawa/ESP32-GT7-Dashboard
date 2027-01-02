package com.gt7dash.direct;

/** The few drawing operations the dashboard needs. */
interface Surface2D {
    int LEFT = 0, CENTER = 1, RIGHT = 2;
    void rect(float x, float y, float w, float h, float radius, int color);
    void frame(float x, float y, float w, float h, float radius, float stroke, int color);
    void poly(float[] points, int color);
    void disc(float x, float y, float radius, int color);
    void ring(float x, float y, float radius, float stroke, int color);
    /** Moves and scales everything drawn until pop(). */
    void push(float x, float y, float scale);
    void pop();
    /** Draws capitals/digits of the given height, vertically centred on y. */
    void text(String text, float x, float y, float capHeight, int align, int color);
}
