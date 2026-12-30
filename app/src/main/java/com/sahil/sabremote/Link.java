package com.sahil.sabremote;

/** IR, Bluetooth aur Wi-Fi teeno ke liye ek jaisa raasta. */
interface Link {
    String title();
    boolean has(Key k);
    void send(Key k);
}
