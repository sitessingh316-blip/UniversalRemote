package com.sahil.sabremote;

/** Har remote button: IR database ke naam, Android TV keycode aur Bluetooth HID code. */
enum Key {
    POWER(26, 2, 0x30, "power", "onoff", "tvpower", "poweroff"),
    GUIDE(172, 2, 0x8D, "guide", "epg", "tvguide"),
    SOURCE(178, 2, 0x89, "source", "input", "av", "tvinput", "hdmi"),
    HOME(3, 2, 0x223, "home", "smarthub", "smart"),
    TOOLS(176, 0, 0, "tools", "settings", "option", "options", "qmenu", "setup"),
    INFO(165, 2, 0x60, "info", "display"),
    UP(19, 1, 0x52, "up", "cursorup"),
    DOWN(20, 1, 0x51, "down", "dn", "cursordown"),
    LEFT(21, 1, 0x50, "left", "cursorleft"),
    RIGHT(22, 1, 0x4F, "right", "cursorright"),
    OK(23, 1, 0x28, "ok", "enter", "select"),
    BACK(4, 2, 0x224, "back", "return"),
    EXIT(111, 1, 0x29, "exit"),
    MENU(82, 2, 0x40, "menu"),
    MUTE(164, 2, 0xE2, "mute"),
    VOL_UP(24, 2, 0xE9, "vol+", "volup", "volumeup"),
    VOL_DOWN(25, 2, 0xEA, "voldn", "vol-", "voldown", "volumedown", "voldwn"),
    CH_UP(166, 2, 0x9C, "chnext", "ch+", "chup", "channelup", "p+", "progup"),
    CH_DOWN(167, 2, 0x9D, "chprev", "ch-", "chdown", "chdn", "channeldown", "p-"),
    D1(8, 1, 0x1E, "1"), D2(9, 1, 0x1F, "2"), D3(10, 1, 0x20, "3"),
    D4(11, 1, 0x21, "4"), D5(12, 1, 0x22, "5"), D6(13, 1, 0x23, "6"),
    D7(14, 1, 0x24, "7"), D8(15, 1, 0x25, "8"), D9(16, 1, 0x26, "9"),
    D0(7, 1, 0x27, "0"),
    TTX(233, 0, 0, "ttx", "text", "teletext", "txt"),
    PRE_CH(229, 2, 0x83, "prech", "prevch", "recall", "last"),
    REWIND(89, 2, 0xB4, "rew", "rewind", "fastba", "fastbackward", "rwd"),
    STOP(86, 2, 0xB7, "stop"),
    PLAY(85, 2, 0xCD, "play", "playpause", "playpa"),
    FORWARD(90, 2, 0xB3, "ff", "fastfo", "fwd", "fastforward", "fastfwd", "forward"),
    RED(183, 0, 0, "red", "a"),
    YELLOW(185, 0, 0, "yellow", "b"),
    GREEN(184, 0, 0, "green", "c"),
    BLUE(186, 0, 0, "blue", "d");

    final int android;      // Android KeyEvent code (Wi-Fi)
    final int hidReport;    // 1 = keyboard, 2 = consumer, 0 = Bluetooth par nahi
    final int hid;
    final String[] names;

    Key(int android, int hidReport, int hid, String... names) {
        this.android = android;
        this.hidReport = hidReport;
        this.hid = hid;
        this.names = names;
    }
}
