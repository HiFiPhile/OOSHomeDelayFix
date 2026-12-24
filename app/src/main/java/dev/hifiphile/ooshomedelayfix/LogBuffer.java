package dev.hifiphile.ooshomedelayfix;

import java.util.ArrayDeque;

/** Bounded in-memory diagnostics; no log files or app/message contents are collected. */
final class LogBuffer {
    private final ArrayDeque<String> lines = new ArrayDeque<>();
    private int size;
    synchronized void add(String line) {
        if (line.length() > 1500) line = line.substring(0, 1500);
        lines.addLast(line); size += line.length() + 1;
        while (lines.size() > 400 || size > 56000) size -= lines.removeFirst().length() + 1;
    }
    synchronized void clear() { lines.clear(); size = 0; }
    synchronized String text() {
        StringBuilder out = new StringBuilder(size);
        for (String line : lines) out.append(line).append('\n');
        return out.toString();
    }
}
