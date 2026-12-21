// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class DressingScreen extends Screen {
    private final Screen parent;
    private final String owner = Account.owner(Account.current());
    private final Wardrobe wardrobe = Account.wardrobe(owner);
    private static final String[] CAST = {
            "Steve", "Alex", "Ari", "Efe", "Kai", "Makena", "Noor", "Sunny", "Zuri"};
    private static final int[] PALETTE = {0xff252639, 0xff677189, 0xfff4f4f7, 0xff623d31, 0xffb67752, 0xffefbb8f,
            0xffffdfaf, 0xffdc4b49, 0xfff39137, 0xffffd24e, 0xff92cb4a, 0xff299665, 0xff38cdcf, 0xff4186df,
            0xff9955d2, 0xfff270a4};
    private int slot = Math.max(0, wardrobe.active()), cast = -1, mode, ticks;
    private int left, top, panel, px, py, pw, ph, footer, ink = PALETTE[12], active = wardrobe.active();
    private float yaw = -.30f, pitch = -.07f, zoom = 1;
    private String status = "", name = "", hex = "38CDCF";
    private Look look;
    private Preview preview;
    private Paint paint = new Paint();
    private EditBox color;
    private boolean dirty, busy, wearing, stroke, broken;
    private final String[] modes = {"Turn", "Paint", "Replace"};

    DressingScreen(Screen parent) {
        super(Room.TITLE);
        this.parent = parent;
    }
    private static Component label(String s) {
        return Component.literal(s);
    }
    private Button button(int x, int y, int w, String text, String hint, Runnable run) {
        return addRenderableWidget(
                Button.builder(label(text), b -> run.run()).bounds(x, y, w, 18).tooltip(label(hint)).build());
    }
    private void confirm(String title, String message, Runnable action) {
        minecraft.gui.setScreen(new ConfirmScreen(ok -> {
            minecraft.gui.setScreen(this);
            if (ok)
                action.run();
        }, label(title), label(message)));
    }
    private void leave(Runnable action) {
        if (dirty)
            confirm("Discard edits?", "Your saved characters will stay unchanged.", () -> {
                dirty = false;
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
            setLook(saved == null ? starter(0) : saved, false,
                    saved == null ? "Empty slot. Choose a base or drop a PNG." : "Loaded local save.");
        } catch (Exception e) {
            broken = true;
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
        status = message;
        rebuildWidgets();
    }
    private void refresh() {
        preview = preview(look);
        rebuildWidgets();
    }

    private Preview preview(Look current) {
        var view = new Preview(current, pw, ph);
        view.project(yaw, pitch, zoom);
        lastWidth = pw;
        lastHeight = ph;
        return view;
    }

    @Override
    protected void init() {
        int w = Math.min(width - 12, 430);
        left = (width - w) / 2;
        top = Math.max(3, (height - 230) / 2);
        panel = left + w - 152;
        px = left;
        py = top + 39;
        pw = panel - left - 6;
        footer = Math.min(top + 206, height - 21);
        ph = Math.clamp(footer - py - 14, 32, 146);
        if (look == null) {
            load();
            return;
        }
        if (preview == null || pw != lastWidth || ph != lastHeight) {
            preview = preview(look);
        }
        int row = top + 17;
        for (int i = 0; i < 5; i++) {
            int s = i;
            button(left + i * 30, row, 28, (active == s ? "*" : "") + (s + 1),
                    "Load local slot " + (s + 1) + (s == active ? " (equipped)" : ""), () -> leave(() -> {
                        slot = s;
                        load();
                    }))
                    .active = s != slot && !busy;
        }
        button(panel, row, 75, busy ? "Loading…" : "Account",
                "Find the matching imported character for your active Bedrock appearance.", this::cloud)
                .active = !busy;
        button(panel + 77, row, 75, "Import",
                "Import a PNG, skin pack, or character received from Bedrock.", this::openImport)
                .active = !busy;
        var titleBox =
                addRenderableWidget(new EditBox(font, panel + 1, py + 1, 150, 16, label("Character name")));
        titleBox.setMaxLength(24);
        titleBox.setValue(name);
        titleBox.setResponder(s -> {
            name = s;
            dirty = true;
        });
        button(panel, py + 21, 75, "Base skin", "Cycle through Minecraft's nine default skins.",
                () -> leave(() -> {
                    try {
                        cast = (cast + 1) % CAST.length;
                        setLook(starter(cast), true, "Edit the new base, then save.");
                    } catch (Exception e) {
                        status = "Base texture unavailable.";
                    }
                }));
        button(panel + 77, py + 21, 75,
                !preview.classic ? (preview.mesh ? "4D mesh" : "Creator")
                        : look.slim() ? "Slim"
                                      : "Wide",
                "Switch classic arm width.",
                () -> {
                    look = new Look(look.name(), look.skin(), !look.slim(), look.cape());
                    dirty = true;
                    refresh();
                })
                .active = preview.classic;
        button(panel, py + 42, 75, modes[mode], "Cycle turn, paint and replace. Right-click a pixel to sample.",
                () -> {
                    mode = (mode + 1) % 3;
                    rebuildWidgets();
                });
        button(panel + 77, py + 42, 75, "Undo", "Undo a stroke or colour replacement.", paint::undo);
        color = addRenderableWidget(new EditBox(font, panel + 21, py + 89, 66, 16, label("Hex colour")));
        color.setMaxLength(6);
        color.setValue(hex);
        color.setResponder(s -> {
            hex = s;
            if (s.matches("[0-9A-Fa-f]{6}"))
                ink = 0xff000000 | Integer.parseInt(s, 16);
        });
        button(panel + 90, py + 88, 62, look.cape() ? "Cape on" : "Cape off", "Toggle an imported cape.", () -> {
            look = new Look(look.name(), look.skin(), look.slim(), !look.cape());
            dirty = true;
            refresh();
        }).active = look.skin().capeData() != null;
        button(panel, py + 108, 61, "Save", "Keep edits in this slot without applying them to the server.",
                () -> save(false));
        button(panel + 63, py + 108, 89, "Save & wear", "Save and send this skin to the current Bedrock server.",
                () -> save(true)).active = !wearing;
        int y = footer;
        button(left, y, 23, "<", "Turn left.", () -> turn(-.45f));
        button(left + 25, y, 23, ">", "Turn right.", () -> turn(.45f));
        button(left + 50, y, 23, "−", "Zoom out.", () -> zoom(-.2f));
        button(left + 75, y, 23, "+", "Zoom in.", () -> zoom(.2f));
        button(left + 101, y, 47, "Copy", "Save a copy in the next empty slot.", () -> {
            try {
                for (int i = 1; i < Wardrobe.SLOTS; i++) {
                    int target = (slot + i) % Wardrobe.SLOTS;
                    if (!Files.exists(wardrobe.folder().resolve("look-" + (target + 1) + ".json"))) {
                        var copy = new Look(name.strip(), look.skin(), look.slim(), look.cape());
                        wardrobe.store(target, copy);
                        slot = target;
                        load();
                        status = "Copy saved in slot " + (target + 1) + ".";
                        return;
                    }
                }
                status = "No empty slots. All five are in use.";
            } catch (Exception e) {
                status = "Could not save a copy.";
            }
        });
        button(panel, y, 110, "Use My Java Skin", "Restore your Minecraft Java profile skin for Bedrock.",
                this::useJavaSkin).active = !wearing;
        button(panel + 112, y, 40, "Done", "Go back.", this::onClose);
    }
    private int lastWidth, lastHeight;

    private void useJavaSkin() {
        try {
            if (!owner.equals(Account.owner(Account.current()))) {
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
    private void openImport() {
        minecraft.gui.setScreen(new ImportScreen(this, owner));
    }

    void importLook(Look next) {
        if (!owner.equals(Account.owner(Account.current()))) {
            status = "Account changed. Reopen Dressing Room.";
            return;
        }
        leave(() -> {
            try {
                setLook(next, true, "Imported. Choose Save & wear to apply it.");
            } catch (RuntimeException e) {
                status = "This character could not be displayed.";
            }
        });
    }
    void cloud() {
        var account = Account.current();
        if (account == null || !owner.equals(Account.owner(account))) {
            status = "Sign in through Bedrock settings first.";
            return;
        }
        busy = true;
        status = "Checking active Bedrock appearance…";
        rebuildWidgets();
        CompletableFuture.runAsync(() -> {
            try {
                var pieces = Account.active(account);
                var local = new ArrayList<Look>();
                for (int i = 0; i < 5; i++) try {
                        local.add(wardrobe.read(i));
                    } catch (IOException ignored) {
                    }
                minecraft.execute(() -> {
                    busy = false;
                    if (minecraft.gui.screen() != this || Account.current() != account)
                        return;
                    try {
                        local.addAll(0, Room.imports(owner));
                        for (var found : local)
                            if (Account.matches(pieces, found)) {
                                leave(() -> setLook(found.copy(), true, "Matched your active Bedrock outfit."));
                                return;
                            }
                        String base = Account.cast(pieces);
                        if (base != null) {
                            int index = Arrays.asList(CAST).indexOf(base);
                            if (index >= 0) {
                                var starter = starter(index);
                                leave(() -> setLook(starter, true, "Loaded the matching Minecraft base skin."));
                                return;
                            }
                        }
                        status = "Cloud pieces need a matching import.";
                    } catch (Exception e) {
                        status = "Unsupported Bedrock appearance.";
                    }
                    rebuildWidgets();
                });
            } catch (Exception e) {
                minecraft.execute(() -> {
                    busy = false;
                    status =
                            e instanceof Account.Missing ? e.getMessage() : "Account unavailable. Check sign-in.";
                    if (minecraft.gui.screen() == this)
                        rebuildWidgets();
                });
            }
        });
    }
    private void save(boolean wear) {
        if (name.isBlank()) {
            status = "Give your character a name.";
            return;
        }
        Runnable write = () -> {
            try {
                if (!owner.equals(Account.owner(Account.current())))
                    throw new IOException();
                var updated = new Look(name.strip(), look.skin(), look.slim(), look.cape());
                wardrobe.store(slot, updated);
                if (wear) {
                    wardrobe.select(slot);
                    active = slot;
                }
                dirty = false;
                broken = false;
                if (wear) {
                    // The editor remains mutable while a packet is queued.
                    applySkin(updated.copy());
                } else {
                    status = "Saved in slot " + (slot + 1) + ". Choose Save & wear to apply it.";
                    rebuildWidgets();
                }
            } catch (Exception e) {
                status = "Save failed. Check disk space or skin size.";
            }
        };
        if ((dirty || broken) && Files.exists(wardrobe.folder().resolve("look-" + (slot + 1) + ".json")))
            confirm("Replace local slot " + (slot + 1) + "?", "This only changes your Peaks wardrobe.", write);
        else
            write.run();
    }
    @Override
    public void onFilesDrop(List<Path> files) {
        if (busy) return;
        var picker = new ImportScreen(this, owner);
        minecraft.gui.setScreen(picker);
        picker.onFilesDrop(files);
    }
    @Override
    public void tick() {
        super.tick();
        // Freeze the visible frame in the paint tools so picks and edits address the same texels.
        if (preview != null && mode == 0 && preview.animate(++ticks))
            preview.project(yaw, pitch, zoom);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, "Dressing Room  /  Slot " + (slot + 1) + (dirty ? "  • edited" : ""), width / 2,
                top + 2, 0xffffffff);
        if (preview == null)
            return;
        g.fill(px, py, px + pw, py + ph, 0xff152332);
        g.fill(px + 6, py + ph - 8, px + pw - 6, py + ph - 7, 0xff36535b);
        preview.draw(g, px, py);
        for (int i = 0; i < 16; i++) {
            int x = panel + i % 8 * 19, y = py + 61 + i / 8 * 13;
            if (ink == PALETTE[i])
                g.fill(x - 1, y - 1, x + 18, y + 12, 0xffffffff);
            g.fill(x, y, x + 17, y + 11, PALETTE[i]);
        }
        g.fill(panel, py + 89, panel + 16, py + 105, ink);
        if (footer - py >= 154) {
            g.centeredText(font,
                    mode == 0 ? "Drag to rotate" : mode == 1 ? "Paint • right-click to pick" : "Replace matching pixels",
                    panel + 76, py + 130, 0xffa6e8e3);
        }
        int statusWidth = footer - py >= 145 ? width - 8 : pw;
        int statusCenter = footer - py >= 145 ? width / 2 : px + pw / 2;
        g.centeredText(font, font.plainSubstrByWidth(status, statusWidth), statusCenter, footer - 13, 0xffbdf0c0);
    }
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        int x = (int) e.x(), y = (int) e.y();
        if (x >= panel && x < panel + 152 && y >= py + 61 && y < py + 87) {
            pick(PALETTE[(x - panel) / 19 + 8 * ((y - py - 61) / 13)]);
            return true;
        }
        stroke = preview != null && x >= px && x < px + pw && y >= py && y < py + ph;
        if (!stroke)
            return super.mouseClicked(e, twice);
        var p = preview.at(x - px, y - py);
        if (e.button() == 1) {
            if (p != null)
                pick(p.color());
            return true;
        }
        if (mode == 1 || mode == 2)
            paint.begin();
        if (mode != 0 && p != null) {
            if (mode == 1)
                paint.mark(p, ink);
            else
                paint.swap(p, ink);
            dirty = true;
        }
        return true;
    }
    private void pick(int c) {
        color.setValue(String.format("%06X", c & 0xffffff));
    }
    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!stroke || e.button() != 0)
            return super.mouseDragged(e, dx, dy);
        if (mode == 0) {
            pitch = Math.clamp(pitch + (float) dy * .025f, -1.55f, 1.55f);
            turn((float) dx * .025f);
        }
        if (mode == 1) {
            var p = preview.at((int) e.x() - px, (int) e.y() - py);
            if (p != null) {
                paint.mark(p, ink);
                dirty = true;
            }
        }
        return true;
    }
    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        stroke = false;
        return super.mouseReleased(e);
    }
}
