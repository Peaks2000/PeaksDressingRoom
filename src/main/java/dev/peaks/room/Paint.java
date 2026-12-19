// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.util.*;

final class Paint {
    private final Deque<Map<Preview.Pixel, Integer>> history = new ArrayDeque<>();
    private int retained;
    void begin() {
        while (!history.isEmpty() && (history.size() >= 32 || retained > 100000))
            retained -= history.removeLast().size();
        history.addFirst(new HashMap<>());
    }
    void mark(Preview.Pixel pixel, int color) {
        if (pixel == null || pixel.color() == color || history.isEmpty())
            return;
        if (history.getFirst().putIfAbsent(pixel, pixel.color()) == null)
            retained++;
        pixel.set(color);
    }
    void swap(Preview.Pixel pixel, int color) {
        if (pixel == null || pixel.color() == color)
            return;
        var tex = pixel.image();
        int from = pixel.color();
        for (int y = 0; y < tex.getHeight(); y++)
            for (int x = 0; x < tex.getWidth(); x++)
                if (tex.getRGB(x, y) == from)
                    mark(new Preview.Pixel(tex, x, y), color);
    }
    void undo() {
        while (!history.isEmpty()) {
            var change = history.removeFirst();
            if (change.isEmpty())
                continue;
            retained -= change.size();
            change.forEach(Preview.Pixel::set);
            break;
        }
    }
}
