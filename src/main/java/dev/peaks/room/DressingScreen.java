// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class DressingScreen extends Screen {
    private enum Tool { ROTATE, BRUSH, REPLACE }
    private enum Tab { CHARACTERS, SKIN, PAINT }
    private record Card(int x, int y, int w, int h) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final Screen parent;
    private final Account.Link account;
    private final Wardrobe wardrobe;
    private static final String[] CAST = {
            "Steve", "Alex", "Ari", "Efe", "Kai", "Makena", "Noor", "Sunny", "Zuri"};
    private static final int[] PALETTE = {0xff252639, 0xff677189, 0xfff4f4f7, 0xff623d31, 0xffb67752, 0xffefbb8f,
            0xffffdfaf, 0xffdc4b49, 0xfff39137, 0xffffd24e, 0xff92cb4a, 0xff299665, 0xff38cdcf, 0xff4186df,
            0xff9955d2, 0xfff270a4};
    private int slot, cast = -1, ticks, active;
    private int panel, panelWidth, px, py, pw, ph, paletteY, content, modelY, modelHeight;
    private int ink = PALETTE[12];
    private float yaw = -.30f, pitch = -.07f, zoom = 1;
    private String status = "", name = "", hex = "38CDCF", origin = "";
    private Look look;
    private Preview preview;
    private Paint paint = new Paint();
    private Tool tool = Tool.ROTATE;
    private EditBox colorField;
    private boolean dirty, replacement, wearing, stroke, broken, empty;
    // Only painting, renaming and imports are worth a warning. Browsing base skins is not.
    private boolean handmade;
    private int page, rowsShown = 1, pageLabelY;
    private boolean turning;
    private Tab tab = Tab.CHARACTERS;
    private final List<Card> cards = new ArrayList<>();
    private final List<Preview> thumbs = new ArrayList<>();
    private final List<String> captions = new ArrayList<>();

    DressingScreen(Screen parent, Account.Link account) {
        super(Room.TITLE);
        this.parent = parent;
        this.account = account;
        this.wardrobe = Account.wardrobe(account.owner());
        this.active = wardrobe.active();
        this.slot = Math.max(0, active);
    }

    Screen parentScreen() {
        return parent;
    }

    boolean accountCurrent() {
        return account.current();
    }

    private static Component label(String s) {
        return Component.literal(s);
    }
    private Button button(int x, int y, int w, String text, String hint, Runnable run) {
        return addRenderableWidget(
                Button.builder(label(fit(text, w - 10)), b -> run.run()).bounds(x, y, w, 18).tooltip(label(hint)).build());
    }
    private void confirm(String title, String message, Runnable action) {
        minecraft.gui.setScreen(new ConfirmScreen(ok -> {
            minecraft.gui.setScreen(this);
            if (ok)
                action.run();
        }, label(title), label(message)));
    }
    private void leave(Runnable action) {
        if (dirty && handmade)
            confirm("Discard edits?", "Your saved characters will stay unchanged.", () -> {
                dirty = false;
                handmade = false;
                action.run();
            });
        else
            action.run();
    }
    @Override
    public void onClose() {
        leave(() -> minecraft.gui.setScreen(parent));
    }

    private Look starter(int index) throws IOException {
        String n = CAST[index];
        boolean slim = index == 1 || index == 3 || index == 4 || index == 7;
        var path = Identifier.withDefaultNamespace(
                "textures/entity/player/" + (slim ? "slim/" : "wide/") + n.toLowerCase(Locale.ROOT) + ".png");
        try (var in = minecraft.getResourceManager().open(path)) {
            return Look.png(n, in, slim);
        }
    }
    private void load() {
        try {
            var saved = wardrobe.read(slot);
            broken = false;
            empty = saved == null;
            origin = empty ? "Minecraft base" : "Local wardrobe";
            setLook(empty ? starter(0) : saved, false,
                    empty ? "Open Skin to make your character." : "Saved outfit loaded.");
        } catch (Exception e) {
            broken = true;
            empty = false;
            origin = "Minecraft base";
            try {
                setLook(starter(0), false, "Unreadable slot. Choose another or replace it.");
            } catch (Exception missing) {
                status = "Unable to load player textures.";
            }
        }
    }
    private void setLook(Look next, boolean edited, String message) {
        var view = preview(next);
        look = next;
        name = look.name();
        preview = view;
        paint = new Paint();
        dirty = edited;
        replacement = edited;
        handmade = false;
        status = message;
        rebuildWidgets();
    }
    private void refresh() {
        preview = preview(look);
        rebuildWidgets();
    }

    private Preview preview(Look current) {
        var view = new Preview(current, pw, modelHeight);
        view.project(yaw, pitch, zoom);
        lastWidth = pw;
        lastHeight = modelHeight;
        return view;
    }

    @Override
    protected void init() {
        if (!accountCurrent()) return;
        panelWidth = Math.clamp(width * 2 / 5, 150, 230);
        panel = 6;
        content = 46;
        px = panel + panelWidth + 6;
        py = 22;
        pw = width - px - 6;
        ph = Math.max(60, height - py - 46);
        paletteY = content + 24;
        // Leave room for the name above the model and the hint below it.
        modelY = py + 14;
        modelHeight = ph - 28;
        if (look == null) {
            page = slot / Math.max(1, (height - content - 46) / 28);
            load();
            return;
        }
        if (preview == null || pw != lastWidth || modelHeight != lastHeight) preview = preview(look);

        button(panel, 2, 44, "‹ Done", "Close the Dressing Room.", this::onClose);
        int third = panelWidth / 3;
        String[] tabs = {"Looks", "Skin", "Paint"};
        for (int i = 0; i < tabs.length; i++) {
            Tab next = Tab.values()[i];
            button(panel + i * third, 24, third - 2, tabs[i], switch (next) {
                case CHARACTERS -> "Pick which of your five characters to edit.";
                case SKIN -> "Choose what your character looks like.";
                case PAINT -> "Paint directly on your character.";
            }, () -> openTab(next)).active = tab != next;
        }

        cards.clear();
        thumbs.clear();
        captions.clear();
        switch (tab) {
            case CHARACTERS -> characterControls();
            case SKIN -> skinControls();
            case PAINT -> paintControls(panelWidth / 2);
        }

        int bottom = height - 22;
        int quarter = pw / 4;
        button(px, bottom, quarter - 2, "Save", "Keep your changes without changing what you wear.", () -> save(false));
        button(px + quarter, bottom, pw - 2 * quarter - 2, "Equip", "Save and wear this character on Bedrock.",
                () -> save(true)).active = !wearing;
        button(px + pw - quarter, bottom, quarter, "Java skin", "Take off the Bedrock character and wear your Java skin.",
                this::useJavaSkin).active = !wearing;
    }

    private void openTab(Tab next) {
        tab = next;
        setTool(next == Tab.PAINT ? Tool.BRUSH : Tool.ROTATE);
    }

    private Preview thumbnail(Look current, int w, int h) {
        var view = new Preview(current, w, h);
        view.project(-.35f, -.07f, 1.05f);
        return view;
    }

    private void characterControls() {
        rowsShown = Math.max(1, (height - content - 46) / 28);
        int rowHeight = Math.clamp((height - content - 46) / rowsShown, 24, 40);
        int pages = Math.ceilDiv(Wardrobe.SLOTS, rowsShown);
        page = Math.clamp(page, 0, pages - 1);
        for (int i = page * rowsShown; i < Math.min(Wardrobe.SLOTS, (page + 1) * rowsShown); i++) {
            var card = new Card(panel, content + (i - page * rowsShown) * rowHeight, panelWidth, rowHeight - 2);
            cards.add(card);
            Preview thumb = null;
            String caption = "+ New character";
            try {
                var saved = wardrobe.read(i);
                if (saved != null) {
                    thumb = thumbnail(saved, rowHeight - 6, rowHeight - 4);
                    caption = saved.name();
                }
            } catch (Exception unreadable) {
                caption = "Unreadable character";
            }
            thumbs.add(thumb);
            captions.add(caption);
        }
        int arrows = height - 42;
        button(panel, arrows, 20, "‹", "Previous page", () -> turnPage(-1)).active = page > 0;
        button(panel + panelWidth - 20, arrows, 20, "›", "Next page", () -> turnPage(1)).active = page + 1 < pages;
        pageLabelY = arrows + 5;
        int half = panelWidth / 2;
        button(panel, height - 22, half - 2, "Duplicate", "Copy this character into the next empty slot.",
                this::copySlot).active = !empty;
        button(panel + half, height - 22, panelWidth - half, "Delete", "Remove this character from your wardrobe.",
                this::deleteSlot).active = wardrobe.exists(slot);
    }

    private void turnPage(int by) {
        int next = Math.clamp(page + by, 0, Math.ceilDiv(Wardrobe.SLOTS, Math.max(1, rowsShown)) - 1);
        if (next == page) return;
        page = next;
        rebuildWidgets();
    }

    private void deleteSlot() {
        confirm("Delete character " + (slot + 1) + "?", "This removes it from your Peaks wardrobe.", () -> {
            try {
                wardrobe.delete(slot);
                active = wardrobe.active();
                dirty = false;
                handmade = false;
                load();
                status = "Character deleted.";
            } catch (IOException e) {
                status = "Could not delete this character.";
            }
            rebuildWidgets();
        });
    }

    /** A look arrived from Bedrock and was saved while this screen is open. */
    void captured(int saved) {
        if (saved == slot && !dirty) load();
        rebuildWidgets();
    }

    private void skinControls() {
        var titleBox = addRenderableWidget(new EditBox(font, panel + 1, content, panelWidth - 2, 16, label("Character name")));
        titleBox.setMaxLength(24);
        titleBox.setValue(name);
        titleBox.setResponder(text -> {
            if (text.equals(name)) return;
            name = text;
            dirty = true;
            handmade = true;
        });
        int columns = 5;
        int cell = panelWidth / columns;
        int bottom = height - 64;
        int cellHeight = Math.clamp((bottom - content - 20) / 2, 34, 64);
        for (int i = 0; i < CAST.length; i++) {
            cards.add(new Card(panel + i % columns * cell, content + 20 + i / columns * cellHeight, cell - 2, cellHeight - 2));
            captions.add(CAST[i]);
            try {
                thumbs.add(thumbnail(starter(i), cell - 4, cellHeight - 4));
            } catch (Exception missing) {
                thumbs.add(null);
            }
        }
        int half = panelWidth / 2;
        button(panel, height - 62, half - 2, preview.classic ? "Arms: " + (look.slim() ? "Slim" : "Wide")
                        : preview.mesh ? "Model: 4D mesh" : "Model: Creator",
                preview.classic ? "Switch between slim and wide arms." : "This character brings its own arms.",
                () -> restyle(new Look(look.name(), look.skin(), !look.slim(), look.cape()))).active = preview.classic;
        button(panel + half, height - 62, panelWidth - half, look.cape() ? "Cape: On" : "Cape: Off",
                "Show or hide the cape that came with this character.",
                () -> restyle(new Look(look.name(), look.skin(), look.slim(), !look.cape())))
                .active = look.skin().capeData() != null;
        button(panel, height - 42, panelWidth, "Character creator items", "Everything your Bedrock account owns, by category.",
                () -> minecraft.gui.setScreen(new LibraryScreen(this, account)));
        button(panel, height - 22, panelWidth, "Import a skin file…", "A PNG, a skin pack, or a look received over LAN.",
                this::openImport);
    }

    private void restyle(Look next) {
        look = next;
        dirty = true;
        refresh();
    }

    private void chooseBase(int index) {
        leave(() -> {
            try {
                origin = "Minecraft base";
                var base = starter(index);
                setLook(new Look(name.isBlank() ? base.name() : name, base.skin(), base.slim(), base.cape()), true,
                        "Press Equip to wear it.");
            } catch (Exception exception) {
                status = "Could not load this Minecraft base skin.";
            }
        });
    }

    private void paintControls(int half) {
        button(panel, content, half - 2, "Brush", "Paint single pixels.", () -> setTool(Tool.BRUSH))
                .active = tool != Tool.BRUSH;
        button(panel + half, content, panelWidth - half, "Fill colour",
                "Change every pixel of the colour you click.", () -> setTool(Tool.REPLACE))
                .active = tool != Tool.REPLACE;
        int below = paletteY + 2 * (panelWidth / 8) + 4;
        colorField = addRenderableWidget(new EditBox(font, panel + 23, below + 1, 60, 16, label("Hex brush colour")));
        colorField.setMaxLength(6);
        colorField.setValue(hex);
        colorField.setResponder(text -> {
            hex = text;
            if (text.matches("[0-9A-Fa-f]{6}")) ink = 0xff000000 | Integer.parseInt(text, 16);
        });
        button(panel + 88, below, panelWidth - 88, "Undo", "Undo the last stroke or fill.",
                () -> { paint.undo(); dirty = true; preview.project(yaw, pitch, zoom); });
    }

    private void setTool(Tool next) {
        tool = next;
        colorField = null;
        stroke = false;
        rebuildWidgets();
    }

    private void copySlot() {
        try {
            for (int i = 1; i < Wardrobe.SLOTS; i++) {
                int target = (slot + i) % Wardrobe.SLOTS;
                if (!Files.exists(wardrobe.folder().resolve("look-" + (target + 1) + ".json"))) {
                    wardrobe.store(target, new Look(name.strip(), look.skin(), look.slim(), look.cape()));
                    slot = target;
                    page = slot / Math.max(1, rowsShown);
                    load();
                    status = "Copy saved in slot " + (target + 1) + ".";
                    return;
                }
            }
            status = "All " + Wardrobe.SLOTS + " slots are in use.";
        } catch (Exception exception) {
            status = "Could not save a copy.";
        }
    }

    private int lastWidth, lastHeight;

    private void useJavaSkin() {
        try {
            if (!accountCurrent()) {
                status = "Account changed. Reopen Dressing Room.";
                return;
            }
            wardrobe.select(-1);
            active = -1;
            applySkin(null);
        } catch (IOException e) {
            status = "Could not save the selection.";
        }
    }

    private void applySkin(Look selection) {
        wearing = true;
        status = "Applying skin…";
        rebuildWidgets();
        Room.wear(selection, result -> {
            wearing = false;
            status = result;
            if (minecraft.gui.screen() == this) rebuildWidgets();
        });
    }
    private void zoom(float by) {
        zoom = Math.clamp(zoom + by, .5f, 2.5f);
        preview.project(yaw, pitch, zoom);
    }
    private void turn(float by) {
        yaw += by;
        preview.project(yaw, pitch, zoom);
    }
    void openImport() {
        if (accountCurrent()) minecraft.gui.setScreen(new ImportScreen(this, account.owner()));
        else Room.open(parent);
    }

    void importLook(Look next) {
        importLook(next, "Imported appearance");
    }

    void importLook(Look next, String source) {
        if (!accountCurrent()) {
            Room.open(parent);
            return;
        }
        leave(() -> {
            try {
                origin = source;
                setLook(next, true, "Outfit loaded. Press Equip to wear it.");
                handmade = true;
            } catch (RuntimeException exception) {
                status = "This character could not be displayed.";
            }
        });
    }

    void importBase(String base) {
        int index = Arrays.asList(CAST).indexOf(base);
        if (index < 0) return;
        try {
            importLook(starter(index), "Bedrock active outfit");
        } catch (IOException exception) {
            status = "Could not load the matching Minecraft base skin.";
        }
    }

    private void save(boolean wear) {
        if (name.isBlank()) {
            status = "Give your character a name.";
            return;
        }
        Runnable write = () -> {
            try {
                if (!accountCurrent())
                    throw new IOException();
                var updated = new Look(name.strip(), look.skin(), look.slim(), look.cape());
                wardrobe.store(slot, updated);
                if (wear) {
                    wardrobe.select(slot);
                    active = slot;
                }
                dirty = false;
                handmade = false;
                replacement = false;
                broken = false;
                empty = false;
                if (wear) {
                    // The editor remains mutable while a packet is queued.
                    applySkin(updated.copy());
                } else {
                    status = "Saved. Press Equip to wear it.";
                    rebuildWidgets();
                }
            } catch (Exception e) {
                status = "Save failed. Check disk space or skin size.";
            }
        };
        if ((replacement || broken || empty) && Files.exists(wardrobe.folder().resolve("look-" + (slot + 1) + ".json")))
            confirm("Replace local slot " + (slot + 1) + "?", "This only changes your Peaks wardrobe.", write);
        else
            write.run();
    }
    @Override
    public void onFilesDrop(List<Path> files) {
        if (!accountCurrent() || wearing) return;
        var picker = new ImportScreen(this, account.owner());
        minecraft.gui.setScreen(picker);
        picker.onFilesDrop(files);
    }
    @Override
    public void tick() {
        super.tick();
        // Freeze the visible frame in the paint tools so picks and edits address the same texels.
        if (!accountCurrent()) {
            Room.open(parent);
            return;
        }
        if (preview != null && tool == Tool.ROTATE && preview.animate(++ticks))
            preview.project(yaw, pitch, zoom);
    }

    private String fit(String text, int maxWidth) {
        return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, Math.max(0, maxWidth - 8)) + "…";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        if (!accountCurrent() || preview == null) {
            super.extractRenderState(g);
            return;
        }
        g.fill(panel - 4, 22, panel + panelWidth + 3, height, 0xb0101b26);
        g.fill(px, py, px + pw, py + ph, 0x90132331);
        super.extractRenderState(g);
        g.text(font, "Dressing Room", panel + 50, 7, 0xffffffff);
        var worn = active < 0 ? "Wearing: Java skin" : "Wearing: character " + (active + 1);
        g.text(font, worn, width - 6 - font.width(worn), 7, 0xffa6c3d7);

        preview.draw(g, px, modelY);
        var title = name + (dirty ? "  *" : "");
        g.centeredText(font, fit(title, pw - 10), px + pw / 2, py + 4, 0xffffffff);
        for (int i = 0; i < cards.size(); i++) drawCard(g, i);
        if (tab == Tab.CHARACTERS)
            g.centeredText(font, "Page " + (page + 1) + " of " + Math.ceilDiv(Wardrobe.SLOTS, rowsShown),
                    panel + panelWidth / 2, pageLabelY, 0xffa6c3d7);

        var surface = preview.surfaceAt(hoverX - px, hoverY - modelY);
        var pixel = preview.at(hoverX - px, hoverY - modelY);
        String hint = "Drag to turn  ·  Scroll to zoom";
        if (tool != Tool.ROTATE) {
            hint = surface == null ? "Click to paint  ·  Drag beside to turn"
                    : surface.region() + "  ·  " + surface.source() + "  (" + pixel.x() + ", " + pixel.y() + ")";
            drawPalette(g);
            if (surface != null) {
                g.outline(hoverX - 3, hoverY - 3, 7, 7, 0xfff0ef9c);
                g.setTooltipForNextFrame(label(surface.region() + " · Right-click to pick this colour"), hoverX, hoverY);
            }
        }
        g.centeredText(font, fit(hint, pw - 10), px + pw / 2, py + ph - 11, 0xffaee2e1);
        g.centeredText(font, fit(status, pw), px + pw / 2, height - 34, 0xffc2e8c3);
    }

    private void drawCard(GuiGraphicsExtractor g, int i) {
        var card = cards.get(i);
        boolean characters = tab == Tab.CHARACTERS;
        boolean selected = characters && page * rowsShown + i == slot;
        boolean hover = card.has(hoverX, hoverY);
        g.fill(card.x(), card.y(), card.x() + card.w(), card.y() + card.h(), hover ? 0xff2b4256 : 0xff1b2c3b);
        if (selected) g.outline(card.x(), card.y(), card.w(), card.h(), 0xff78e1d2);
        var thumb = thumbs.get(i);
        if (thumb != null) thumb.draw(g, card.x() + 2, card.y() + 1);
        if (characters) {
            int x = card.x() + card.h() + 4;
            int y = card.y() + (card.h() - 8) / 2;
            var caption = (page * rowsShown + i == active ? "★ " : "") + captions.get(i);
            g.text(font, fit(caption, card.x() + card.w() - x - 3), x, y, thumb == null ? 0xff8ba3b5 : 0xffffffff);
        } else if (hover) {
            g.setTooltipForNextFrame(label(captions.get(i)), hoverX, hoverY);
        }
    }

    private void drawPalette(GuiGraphicsExtractor g) {
        int cell = panelWidth / 8;
        for (int i = 0; i < PALETTE.length; ++i) {
            int x = panel + i % 8 * cell, y = paletteY + i / 8 * cell;
            if (ink == PALETTE[i]) g.outline(x - 1, y - 1, cell, cell, 0xffffffff);
            g.fill(x, y, x + cell - 2, y + cell - 2, PALETTE[i]);
        }
        int below = paletteY + 2 * cell + 4;
        g.fill(panel, below, panel + 18, below + 18, ink);
    }

    private int hoverX, hoverY;

    @Override
    public void mouseMoved(double x, double y) {
        hoverX = (int) x;
        hoverY = (int) y;
        super.mouseMoved(x, y);
    }

    private boolean overModel(double x, double y) {
        return x >= px && x < px + pw && y >= py && y < py + ph;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (!accountCurrent() || preview == null) return false;
        int x = (int) e.x(), y = (int) e.y();
        turning = false;
        stroke = false;
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (int i = 0; i < cards.size(); i++) {
                if (!cards.get(i).has(x, y)) continue;
                if (tab == Tab.SKIN) {
                    chooseBase(i);
                } else if (page * rowsShown + i != slot) {
                    int target = page * rowsShown + i;
                    leave(() -> {
                        slot = target;
                        load();
                    });
                }
                return true;
            }
        }
        int cell = panelWidth / 8;
        if (tab == Tab.PAINT && x >= panel && x < panel + 8 * cell && y >= paletteY && y < paletteY + 2 * cell) {
            pick(PALETTE[(x - panel) / cell + 8 * ((y - paletteY) / cell)]);
            return true;
        }
        if (!overModel(x, y)) return super.mouseClicked(e, twice);
        var p = preview.at(x - px, y - modelY);
        if (tool == Tool.ROTATE || p == null) {
            turning = true;
        } else if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            pick(p.color());
        } else if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            stroke = true;
            paint.begin();
            if (tool == Tool.BRUSH)
                paint.mark(p, ink);
            else
                paint.swap(p, ink);
            edited();
        }
        return true;
    }

    private void edited() {
        dirty = true;
        handmade = true;
        preview.project(yaw, pitch, zoom);
    }

    private void pick(int c) {
        ink = c;
        hex = String.format("%06X", c & 0xffffff);
        if (colorField != null) colorField.setValue(hex);
    }
    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!accountCurrent() || !(turning || stroke))
            return super.mouseDragged(e, dx, dy);
        if (turning) {
            pitch = Math.clamp(pitch + (float) dy * .025f, -1.55f, 1.55f);
            turn((float) dx * .025f);
        }
        if (stroke && tool == Tool.BRUSH) {
            var p = preview.at((int) e.x() - px, (int) e.y() - modelY);
            if (p != null) {
                paint.mark(p, ink);
                edited();
            }
        }
        return true;
    }
    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        stroke = false;
        turning = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (tab == Tab.CHARACTERS && x < px && scrollY != 0) {
            turnPage(scrollY > 0 ? -1 : 1);
            return true;
        }
        if (preview == null || !overModel(x, y)) return super.mouseScrolled(x, y, scrollX, scrollY);
        zoom((float) scrollY * .15f);
        return true;
    }
}
